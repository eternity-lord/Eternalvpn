package com.eternalvpn.engine

import com.eternalvpn.parser.IdCredential
import com.eternalvpn.parser.Protocol
import com.eternalvpn.parser.Security
import com.eternalvpn.parser.StreamSettings
import com.eternalvpn.parser.Transport
import com.eternalvpn.parser.VpnConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineSessionTest {

    @Test
    fun `connected requires a real 204 probe`() = runTest {
        val fixture = Fixture(ProbeResult(200, 12))
        fixture.session.start(config(), 42)
        val result = fixture.session.connect()

        assertEquals(200, result.statusCode)
        assertEquals(EngineState.FAILED, fixture.session.state.value)
        assertEquals(1, fixture.xray.stopCalls)
        assertEquals(1, fixture.tunnel.stopCalls)
    }

    @Test
    fun `204 moves the session to connected and stop is idempotent`() = runTest {
        val fixture = Fixture(ProbeResult.verified(18))
        fixture.session.start(config(), 42)
        assertEquals(EngineState.CONNECTING, fixture.session.state.value)

        val result = fixture.session.connect()
        assertEquals(true, result.isVerified)
        assertEquals(EngineState.CONNECTED, fixture.session.state.value)

        fixture.session.stop()
        fixture.session.stop()
        assertEquals(EngineState.IDLE, fixture.session.state.value)
        assertEquals(1, fixture.xray.stopCalls)
        assertEquals(1, fixture.tunnel.stopCalls)
    }

    @Test
    fun `failed tunnel startup rolls back xray`() = runTest {
        val fixture = Fixture(ProbeResult.verified(1), failTunnelStart = true)
        var failure: Throwable? = null
        try {
            fixture.session.start(config(), 42)
        } catch (error: Throwable) {
            failure = error
        }
        assertTrue(failure is EngineException)
        assertEquals(EngineState.FAILED, fixture.session.state.value)
        assertEquals(1, fixture.xray.startCalls)
        assertEquals(1, fixture.xray.stopCalls)
        assertEquals(1, fixture.tunnel.startCalls)
        assertEquals(1, fixture.tunnel.stopCalls)
    }

    @Test
    fun `invalid config does not call native code`() = runTest {
        val fixture = Fixture(ProbeResult.verified(1))
        val invalid = config().copy(
            vpn = config().vpn.copy(
                protocol = Protocol.VMESS,
                credential = IdCredential("id"),
                stream = StreamSettings(Transport.TCP, Security.TLS, alterId = 1),
            ),
        )
        var failure: Throwable? = null
        try {
            fixture.session.start(invalid, 42)
        } catch (error: Throwable) {
            failure = error
        }
        assertTrue(failure is IllegalArgumentException)
        assertEquals(0, fixture.xray.startCalls)
        assertEquals(0, fixture.tunnel.startCalls)
    }

    @Test
    fun `late probe result cannot reconnect a stopped session`() = runTest {
        val started = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<ProbeResult>()
        val verifier = object : ConnectionVerifier {
            override suspend fun verify(endpoint: LocalProxyConfig): ProbeResult {
                started.complete(Unit)
                return answer.await()
            }
        }
        val fixture = Fixture(verifier = verifier)
        fixture.session.start(config(), 42)
        val job = launch { fixture.session.connect() }
        started.await()
        fixture.session.stop()
        answer.complete(ProbeResult.verified(1))
        job.join()

        assertEquals(EngineState.IDLE, fixture.session.state.value)
    }

    private fun config() = EngineConfig(
        vpn = VpnConfig(
            fingerprint = "fp",
            name = "Node",
            protocol = Protocol.VLESS,
            serverHost = "server.example",
            serverPort = 443,
            credential = IdCredential("secret-id"),
            stream = StreamSettings(Transport.TCP, Security.TLS, sni = "server.example"),
        ),
        local = LocalProxyConfig(port = 10808, username = "user", password = "password"),
    )

    private class Fixture(
        private val probe: ProbeResult = ProbeResult.verified(1),
        failTunnelStart: Boolean = false,
        verifier: ConnectionVerifier? = null,
    ) {
        val xray = FakeXray()
        val tunnel = FakeTunnel(failTunnelStart)
        val session = EngineSession(
            xray,
            tunnel,
            verifier ?: object : ConnectionVerifier {
                override suspend fun verify(endpoint: LocalProxyConfig): ProbeResult = probe
            },
        )
    }

    private class FakeXray : XrayCore {
        var startCalls = 0
        var stopCalls = 0
        override fun start(configJson: String) {
            startCalls++
            // Native configuration contains credentials; tests must never print it.
        }
        override fun stop() {
            stopCalls++
        }
    }

    private class FakeTunnel(private val failStart: Boolean) : Tun2Socks {
        var startCalls = 0
        var stopCalls = 0
        override fun start(configYaml: String, tunFd: Int) {
            startCalls++
            if (failStart) throw IllegalStateException("native start failed")
        }
        override fun stop() {
            stopCalls++
        }
    }
}
