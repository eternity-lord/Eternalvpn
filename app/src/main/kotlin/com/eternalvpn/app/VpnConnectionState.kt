package com.eternalvpn.app

import com.eternalvpn.engine.ProbeResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VpnConnectionStatus {
    IDLE,
    CONNECTING,
    CONNECTED,
    FAILED,
    PERMISSION_DENIED,
}

enum class VpnConnectionError {
    CONFIG_NOT_FOUND,
    PERMISSION_REQUIRED,
    VPN_UNAVAILABLE,
    ENGINE_START_FAILED,
    VERIFICATION_FAILED,
    STORAGE_FAILED,
}

data class VpnConnectionState(
    val status: VpnConnectionStatus = VpnConnectionStatus.IDLE,
    val fingerprint: String? = null,
    val error: VpnConnectionError? = null,
    val probe: ProbeResult? = null,
)

/** Shared by the foreground service and the single-activity UI. */
@Singleton
class VpnConnectionStateStore @Inject constructor() {
    private val mutableState = MutableStateFlow(VpnConnectionState())
    val state: StateFlow<VpnConnectionState> = mutableState.asStateFlow()

    fun connecting(fingerprint: String) {
        mutableState.value = VpnConnectionState(VpnConnectionStatus.CONNECTING, fingerprint)
    }

    fun connected(fingerprint: String, probe: ProbeResult) {
        require(probe.isVerified) { "A real HTTP 204 probe is required" }
        mutableState.value = VpnConnectionState(
            status = VpnConnectionStatus.CONNECTED,
            fingerprint = fingerprint,
            probe = probe,
        )
    }

    fun failed(fingerprint: String, error: VpnConnectionError, probe: ProbeResult? = null) {
        mutableState.value = VpnConnectionState(
            status = VpnConnectionStatus.FAILED,
            fingerprint = fingerprint,
            error = error,
            probe = probe,
        )
    }

    fun permissionDenied(fingerprint: String) {
        mutableState.value = VpnConnectionState(
            status = VpnConnectionStatus.PERMISSION_DENIED,
            fingerprint = fingerprint,
            error = VpnConnectionError.PERMISSION_REQUIRED,
        )
    }

    fun idle() {
        mutableState.value = VpnConnectionState()
    }
}
