package com.eternalvpn.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Native Xray boundary. Implementations must not log [configJson]. */
interface XrayCore {
    fun start(configJson: String)
    fun stop()
}

/** Native hev boundary. The fd belongs to the caller's VpnService. */
interface Tun2Socks {
    fun start(configYaml: String, tunFd: Int)
    fun stop()
}

/** Performs a real request through the authenticated local SOCKS endpoint. */
interface ConnectionVerifier {
    suspend fun verify(endpoint: LocalProxyConfig): ProbeResult
}

/**
 * Serializes native lifecycle operations and keeps partial starts from leaking
 * either core. [connect] is the only operation that can enter CONNECTED.
 */
class EngineSession(
    private val xray: XrayCore,
    private val tunnel: Tun2Socks,
    private val verifier: ConnectionVerifier,
) {
    private val lock = Mutex()
    private val _state = MutableStateFlow(EngineState.IDLE)
    private val _lastProbe = MutableStateFlow<ProbeResult?>(null)
    private var active: ActiveSession? = null
    private var generation = 0L

    val state: StateFlow<EngineState> = _state.asStateFlow()
    val lastProbe: StateFlow<ProbeResult?> = _lastProbe.asStateFlow()
    val isActive: Boolean
        get() = _state.value == EngineState.CONNECTING || _state.value == EngineState.CONNECTED

    private data class ActiveSession(
        val generation: Long,
        val config: EngineConfig,
        val tunFd: Int,
    )

    suspend fun start(config: EngineConfig, tunFd: Int) {
        config.validate()
        val xrayJson = XrayConfigBuilder.build(config)
        val hevYaml = HevConfigBuilder.build(config)
        lock.withLock {
            if (_state.value != EngineState.IDLE && _state.value != EngineState.FAILED) {
                throw EngineException("Stop the current VPN session before starting another")
            }
            val token = ++generation
            _state.value = EngineState.STARTING
            _lastProbe.value = null
            var xrayAttempted = false
            var tunnelAttempted = false
            try {
                xrayAttempted = true
                xray.start(xrayJson)
                tunnelAttempted = true
                tunnel.start(hevYaml, tunFd)
                active = ActiveSession(token, config, tunFd)
                _state.value = EngineState.CONNECTING
            } catch (error: Throwable) {
                // stop is safe even when a native start failed halfway through.
                if (tunnelAttempted) runCatching { tunnel.stop() }
                if (xrayAttempted) runCatching { xray.stop() }
                active = null
                _state.value = EngineState.FAILED
                if (error is CancellationException) throw error
                throw EngineException("The VPN engine could not be started", error)
            }
        }
    }

    /** Verifies a real HTTP 204 through local SOCKS; startup alone is never success. */
    suspend fun connect(): ProbeResult {
        val ticket = lock.withLock {
            if (_state.value != EngineState.CONNECTING) {
                throw EngineException("The VPN engine is not ready to connect")
            }
            val current = active ?: throw EngineException("The VPN session is missing")
            current.generation to current.config.local
        }
        val result = try {
            verifier.verify(ticket.second)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            ProbeResult.failed(ProbeFailure.VERIFY_ERROR)
        }
        lock.withLock {
            // A stop/start during the network request must win over this result.
            if (active?.generation == ticket.first) {
                _lastProbe.value = result
                if (result.isVerified) {
                    _state.value = EngineState.CONNECTED
                } else {
                    runCatching { tunnel.stop() }
                    runCatching { xray.stop() }
                    active = null
                    _state.value = EngineState.FAILED
                }
            }
        }
        return result
    }

    suspend fun stop() {
        lock.withLock {
            if (active == null && _state.value == EngineState.IDLE) {
                generation++
                return@withLock
            }
            _state.value = EngineState.STOPPING
            generation++
            var failure: Throwable? = null
            try {
                tunnel.stop()
            } catch (error: Throwable) {
                failure = error
            }
            try {
                xray.stop()
            } catch (error: Throwable) {
                if (failure == null) failure = error
            }
            active = null
            _lastProbe.value = null
            _state.value = if (failure == null) EngineState.IDLE else EngineState.FAILED
            if (failure != null) {
                throw EngineException("The VPN engine could not be stopped", failure)
            }
        }
    }
}
