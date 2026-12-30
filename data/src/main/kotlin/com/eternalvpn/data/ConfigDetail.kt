package com.eternalvpn.data

/** Credential-free detail projection suitable for Compose state. */
data class ConfigDetail(
    val summary: ConfigSummary,
    val path: String?,
    val hostHeader: String?,
    val serviceName: String?,
    val sni: String?,
    val alpn: String?,
    val streamFingerprint: String?,
    val publicKey: String?,
    val shortId: String?,
    val alterId: Int,
    val headerType: String?,
    val flow: String?,
    val credentialMasked: String,
)
