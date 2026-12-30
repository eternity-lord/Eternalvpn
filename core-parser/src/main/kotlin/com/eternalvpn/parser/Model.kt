package com.eternalvpn.parser

/**
 * Immutable description of one proxy server, independent of any client library.
 *
 * A [VpnConfig] never contains the raw share link: credentials live only in
 * [credential] and the link can always be rebuilt with [ShareLinkBuilder].
 */
data class VpnConfig(
    val fingerprint: String,
    val name: String,
    val protocol: Protocol,
    val serverHost: String,
    val serverPort: Int,
    val credential: Credential,
    val stream: StreamSettings,
    val countryCode: String? = null,
    val subscriptionId: String? = null,
) {
    val id: String get() = fingerprint

    /** True when the server can carry UDP (relevant for gaming / QUIC). */
    val supportsUdp: Boolean
        get() = when (protocol) {
            Protocol.TROJAN, Protocol.VMESS, Protocol.VLESS -> true
            Protocol.SHADOWSOCKS -> true
        }
}

enum class Protocol(val label: String) {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks");
}

enum class Transport(val label: String) {
    TCP("TCP"),
    WS("WebSocket"),
    GRPC("gRPC"),
    XHTTP("HTTPUpgrade");
}

enum class Security(val label: String) {
    NONE("None"),
    TLS("TLS"),
    REALITY("REALITY");
}

data class StreamSettings(
    val transport: Transport,
    val security: Security,
    /** WS / XHTTP request path. */
    val path: String? = null,
    /** WS / XHTTP header Host. */
    val host: String? = null,
    /** gRPC service name. */
    val serviceName: String? = null,
    /** TLS SNI / REALITY server name. */
    val sni: String? = null,
    val alpn: String? = null,
    /** uTLS fingerprint (chrome, firefox, ...). */
    val fingerprint: String? = null,
    /** REALITY public key. */
    val publicKey: String? = null,
    /** REALITY short id. */
    val shortId: String? = null,
    /** VMess alterId. */
    val alterId: Int = 0,
    /** TCP header type (none / http). */
    val headerType: String? = null,
    /** VLESS flow, for example xtls-rprx-vision. */
    val flow: String? = null,
)

/** Credentials are kept in memory only and never written to logs. */
sealed interface Credential {
    /** Stable canonical form used for de-duplication. */
    val canonical: String

    /** Human readable, credential-free representation. */
    fun masked(): String
}

data class IdCredential(val id: String) : Credential {
    override val canonical: String get() = "id:$id"
    override fun masked(): String = "id:••••"
    override fun toString(): String = masked()
}

data class PasswordCredential(val password: String) : Credential {
    override val canonical: String get() = "pw:$password"
    override fun masked(): String = "password:••••••"
    override fun toString(): String = masked()
}

data class ShadowsocksCredential(val method: String, val password: String) : Credential {
    override val canonical: String get() = "ss:$method:$password"
    override fun masked(): String = "$method / ••••••"
    override fun toString(): String = masked()
}
