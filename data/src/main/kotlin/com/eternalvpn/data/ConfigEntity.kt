package com.eternalvpn.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.eternalvpn.parser.Protocol
import com.eternalvpn.parser.Security
import com.eternalvpn.parser.StreamSettings
import com.eternalvpn.parser.Transport
import com.eternalvpn.parser.VpnConfig

/** Room representation. credentialPayload is ciphertext, never a share link or plaintext credential. */
@Entity(
    tableName = "vpn_configs",
    indices = [Index(value = ["fingerprint"], unique = true)],
)
data class VpnConfigEntity(
    @PrimaryKey val fingerprint: String,
    val name: String,
    val protocol: String,
    val serverHost: String,
    val serverPort: Int,
    val credentialPayload: String,
    val transport: String,
    val security: String,
    val path: String? = null,
    val hostHeader: String? = null,
    val serviceName: String? = null,
    val sni: String? = null,
    val alpn: String? = null,
    val streamFingerprint: String? = null,
    val publicKey: String? = null,
    val shortId: String? = null,
    val alterId: Int = 0,
    val headerType: String? = null,
    val flow: String? = null,
    val countryCode: String? = null,
    val subscriptionId: String? = null,
    val pinned: Boolean = false,
    val blacklisted: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val lastPingMs: Long? = null,
    val lastDownloadBytesPerSecond: Double? = null,
    val lastUploadBytesPerSecond: Double? = null,
    val score: Int? = null,
    val alive: Boolean? = null,
    val lastTestedAtEpochMs: Long? = null,
)

/** Credential-free projection used by lists and other non-detail UI. */
data class ConfigSummary(
    val fingerprint: String,
    val name: String,
    val protocol: Protocol,
    val serverHost: String,
    val serverPort: Int,
    val transport: Transport,
    val security: Security,
    val countryCode: String?,
    val subscriptionId: String?,
    val pinned: Boolean,
    val blacklisted: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val lastPingMs: Long? = null,
    val lastDownloadBytesPerSecond: Double? = null,
    val lastUploadBytesPerSecond: Double? = null,
    val score: Int? = null,
    val alive: Boolean? = null,
    val lastTestedAtEpochMs: Long? = null,
)

object ConfigEntityMapper {

    fun toEntity(
        config: VpnConfig,
        cipher: CredentialCipher,
        existing: VpnConfigEntity? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): VpnConfigEntity = VpnConfigEntity(
        fingerprint = config.fingerprint,
        name = config.name,
        protocol = config.protocol.name,
        serverHost = config.serverHost,
        serverPort = config.serverPort,
        credentialPayload = cipher.encrypt(CredentialPayloadCodec.serialize(config.credential)),
        transport = config.stream.transport.name,
        security = config.stream.security.name,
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
        countryCode = config.countryCode,
        subscriptionId = config.subscriptionId,
        pinned = existing?.pinned ?: false,
        blacklisted = existing?.blacklisted ?: false,
        createdAtEpochMs = existing?.createdAtEpochMs ?: nowEpochMs,
        updatedAtEpochMs = nowEpochMs,
        lastPingMs = existing?.lastPingMs,
        lastDownloadBytesPerSecond = existing?.lastDownloadBytesPerSecond,
        lastUploadBytesPerSecond = existing?.lastUploadBytesPerSecond,
        score = existing?.score,
        alive = existing?.alive,
        lastTestedAtEpochMs = existing?.lastTestedAtEpochMs,
    )

    fun toConfig(entity: VpnConfigEntity, cipher: CredentialCipher): VpnConfig = VpnConfig(
        fingerprint = entity.fingerprint,
        name = entity.name,
        protocol = Protocol.valueOf(entity.protocol),
        serverHost = entity.serverHost,
        serverPort = entity.serverPort,
        credential = CredentialPayloadCodec.deserialize(cipher.decrypt(entity.credentialPayload)),
        stream = StreamSettings(
            transport = Transport.valueOf(entity.transport),
            security = Security.valueOf(entity.security),
            path = entity.path,
            host = entity.hostHeader,
            serviceName = entity.serviceName,
            sni = entity.sni,
            alpn = entity.alpn,
            fingerprint = entity.streamFingerprint,
            publicKey = entity.publicKey,
            shortId = entity.shortId,
            alterId = entity.alterId,
            headerType = entity.headerType,
            flow = entity.flow,
        ),
        countryCode = entity.countryCode,
        subscriptionId = entity.subscriptionId,
    )

    fun toSummary(entity: VpnConfigEntity): ConfigSummary = ConfigSummary(
        fingerprint = entity.fingerprint,
        name = entity.name,
        protocol = Protocol.valueOf(entity.protocol),
        serverHost = entity.serverHost,
        serverPort = entity.serverPort,
        transport = Transport.valueOf(entity.transport),
        security = Security.valueOf(entity.security),
        countryCode = entity.countryCode,
        subscriptionId = entity.subscriptionId,
        pinned = entity.pinned,
        blacklisted = entity.blacklisted,
        createdAtEpochMs = entity.createdAtEpochMs,
        updatedAtEpochMs = entity.updatedAtEpochMs,
        lastPingMs = entity.lastPingMs,
        lastDownloadBytesPerSecond = entity.lastDownloadBytesPerSecond,
        lastUploadBytesPerSecond = entity.lastUploadBytesPerSecond,
        score = entity.score,
        alive = entity.alive,
        lastTestedAtEpochMs = entity.lastTestedAtEpochMs,
    )
}
