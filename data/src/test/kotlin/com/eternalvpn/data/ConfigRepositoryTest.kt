package com.eternalvpn.data

import com.eternalvpn.parser.IdCredential
import com.eternalvpn.parser.Protocol
import com.eternalvpn.parser.Security
import com.eternalvpn.parser.StreamSettings
import com.eternalvpn.parser.Transport
import com.eternalvpn.parser.VpnConfig
import java.util.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigRepositoryTest {

    @Test
    fun `save stores ciphertext and detail keeps credential masked`() = runTest {
        val fixture = Fixture()
        fixture.repository.save(config())

        val entity = fixture.dao.findByFingerprint("fp")!!
        assertFalse(entity.credentialPayload.contains("secret-id"))

        val detail = fixture.repository.getDetail("fp")!!
        assertEquals("id:••••", detail.credentialMasked)
        assertFalse(detail.credentialMasked.contains("secret-id"))
        assertEquals(1, fixture.repository.observeSummaries().first().size)
    }

    @Test
    fun `refresh preserves pin and test history`() = runTest {
        val fixture = Fixture()
        fixture.repository.save(config())
        fixture.repository.setPinned("fp", true)
        val entity = fixture.dao.findByFingerprint("fp")!!
        fixture.dao.update(entity.copy(lastPingMs = 42, score = 88, alive = true))

        fixture.repository.save(config(name = "Renamed"))

        val refreshed = fixture.dao.findByFingerprint("fp")!!
        assertEquals("Renamed", refreshed.name)
        assertTrue(refreshed.pinned)
        assertEquals(42L, refreshed.lastPingMs)
        assertEquals(88, refreshed.score)
        assertEquals(true, refreshed.alive)
    }

    @Test
    fun `delete removes only the requested fingerprint`() = runTest {
        val fixture = Fixture()
        fixture.repository.save(config())
        fixture.repository.save(config().copy(fingerprint = "other", name = "Other"))

        fixture.repository.delete("fp")

        assertEquals(null, fixture.repository.getDetail("fp"))
        assertEquals(1, fixture.repository.count())
        assertEquals("other", fixture.dao.findByFingerprint("other")?.fingerprint)
    }

    private fun config(name: String = "Node") = VpnConfig(
        fingerprint = "fp",
        name = name,
        protocol = Protocol.VLESS,
        serverHost = "example.com",
        serverPort = 443,
        credential = IdCredential("secret-id"),
        stream = StreamSettings(transport = Transport.TCP, security = Security.TLS, sni = "example.com"),
        countryCode = "DE",
    )

    private class Fixture {
        val dao = FakeDao()
        val repository = ConfigRepository(dao, FakeCipher())
    }

    /** Test-only reversible cipher; production uses KeystoreCredentialCipher. */
    private class FakeCipher : CredentialCipher {
        override fun encrypt(plaintext: String): String =
            Base64.getEncoder().encodeToString(plaintext.toByteArray().reversedArray())

        override fun decrypt(payload: String): String =
            String(Base64.getDecoder().decode(payload).reversedArray(), Charsets.UTF_8)
    }

    private class FakeDao : VpnConfigDao {
        private val store = LinkedHashMap<String, VpnConfigEntity>()
        private val updates = MutableStateFlow<List<VpnConfigEntity>>(emptyList())

        override fun observeAll(): Flow<List<VpnConfigEntity>> = updates

        override suspend fun findByFingerprint(fingerprint: String): VpnConfigEntity? = store[fingerprint]

        override suspend fun insert(entity: VpnConfigEntity): Long {
            store[entity.fingerprint] = entity
            publish()
            return 1L
        }

        override suspend fun update(entity: VpnConfigEntity): Int {
            if (entity.fingerprint !in store) return 0
            store[entity.fingerprint] = entity
            publish()
            return 1
        }

        override suspend fun deleteByFingerprint(fingerprint: String) {
            store.remove(fingerprint)
            publish()
        }

        override suspend fun setPinned(fingerprint: String, pinned: Boolean, updatedAt: Long) {
            store[fingerprint]?.let { store[fingerprint] = it.copy(pinned = pinned, updatedAtEpochMs = updatedAt) }
            publish()
        }

        override suspend fun setBlacklisted(fingerprint: String, blacklisted: Boolean, updatedAt: Long) {
            store[fingerprint]?.let { store[fingerprint] = it.copy(blacklisted = blacklisted, updatedAtEpochMs = updatedAt) }
            publish()
        }

        override suspend fun count(): Int = store.size

        private fun publish() {
            updates.value = store.values.toList()
        }
    }
}
