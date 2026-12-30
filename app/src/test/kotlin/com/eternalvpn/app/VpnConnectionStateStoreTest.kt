package com.eternalvpn.app

import com.eternalvpn.engine.ProbeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VpnConnectionStateStoreTest {
    @Test
    fun `connection starts idle and exposes only safe state`() {
        val store = VpnConnectionStateStore()
        assertEquals(VpnConnectionStatus.IDLE, store.state.value.status)
        assertNull(store.state.value.fingerprint)
        assertNull(store.state.value.probe)
    }

    @Test
    fun `verified probe is required before connected state is emitted`() {
        val store = VpnConnectionStateStore()
        store.connecting("fingerprint")
        assertEquals(VpnConnectionStatus.CONNECTING, store.state.value.status)

        store.connected("fingerprint", ProbeResult.verified(23))
        assertEquals(VpnConnectionStatus.CONNECTED, store.state.value.status)
        assertEquals(204, store.state.value.probe?.statusCode)
        assertEquals(23, store.state.value.probe?.latencyMs)

        val rejected = runCatching {
            store.connected("fingerprint", ProbeResult(statusCode = 200, latencyMs = 1))
        }
        assertEquals(true, rejected.isFailure)
        assertEquals(VpnConnectionStatus.CONNECTED, store.state.value.status)
    }

    @Test
    fun `permission and verification failures remain distinct`() {
        val store = VpnConnectionStateStore()
        store.permissionDenied("fingerprint")
        assertEquals(VpnConnectionStatus.PERMISSION_DENIED, store.state.value.status)
        assertEquals(VpnConnectionError.PERMISSION_REQUIRED, store.state.value.error)

        val failedProbe = ProbeResult.failed(com.eternalvpn.engine.ProbeFailure.TIMEOUT)
        store.failed("fingerprint", VpnConnectionError.VERIFICATION_FAILED, failedProbe)
        assertEquals(VpnConnectionStatus.FAILED, store.state.value.status)
        assertEquals(VpnConnectionError.VERIFICATION_FAILED, store.state.value.error)
        assertEquals(failedProbe, store.state.value.probe)

        store.idle()
        assertEquals(VpnConnectionStatus.IDLE, store.state.value.status)
        assertNull(store.state.value.error)
    }
}
