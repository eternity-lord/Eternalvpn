package com.eternalvpn.data

import com.eternalvpn.parser.VpnConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

data class SaveResult(val inserted: Int, val updated: Int) {
    val total: Int get() = inserted + updated
}

class ConfigRepository @Inject constructor(
    private val dao: VpnConfigDao,
    private val cipher: CredentialCipher,
) {

    /** Lists never decrypt credentials. */
    fun observeSummaries(): Flow<List<ConfigSummary>> = dao.observeAll().map { entities ->
        entities.map(ConfigEntityMapper::toSummary)
    }

    suspend fun save(config: VpnConfig): SaveResult = saveAll(listOf(config))

    suspend fun saveAll(configs: List<VpnConfig>): SaveResult {
        var inserted = 0
        var updated = 0
        for (config in configs) {
            val existing = dao.findByFingerprint(config.fingerprint)
            val entity = ConfigEntityMapper.toEntity(config, cipher, existing)
            if (existing == null) {
                dao.insert(entity)
                inserted++
            } else {
                dao.update(entity)
                updated++
            }
        }
        return SaveResult(inserted, updated)
    }

    /** Decrypts only when a detail/export operation explicitly requests the full config. */
    suspend fun getConfig(fingerprint: String): VpnConfig? =
        dao.findByFingerprint(fingerprint)?.let { ConfigEntityMapper.toConfig(it, cipher) }

    /** Returns only a masked detail projection; plaintext never enters UI state. */
    suspend fun getDetail(fingerprint: String): ConfigDetail? {
        val entity = dao.findByFingerprint(fingerprint) ?: return null
        val config = ConfigEntityMapper.toConfig(entity, cipher)
        return ConfigDetail(
            summary = ConfigEntityMapper.toSummary(entity),
            path = config.stream.path,
            hostHeader = config.stream.host,
            serviceName = config.stream.serviceName,
            sni = config.stream.sni,
            alpn = config.stream.alpn,
            streamFingerprint = config.stream.fingerprint,
            publicKey = config.stream.publicKey,
            shortId = config.stream.shortId,
            alterId = config.stream.alterId,
            headerType = config.stream.headerType,
            flow = config.stream.flow,
            credentialMasked = config.credential.masked(),
        )
    }

    suspend fun delete(fingerprint: String) = dao.deleteByFingerprint(fingerprint)

    suspend fun setPinned(fingerprint: String, pinned: Boolean) =
        dao.setPinned(fingerprint, pinned, System.currentTimeMillis())

    suspend fun setBlacklisted(fingerprint: String, blacklisted: Boolean) =
        dao.setBlacklisted(fingerprint, blacklisted, System.currentTimeMillis())

    suspend fun count(): Int = dao.count()
}
