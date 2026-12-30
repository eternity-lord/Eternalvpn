package com.eternalvpn.engine

import com.eternalvpn.parser.IdCredential
import com.eternalvpn.parser.PasswordCredential
import com.eternalvpn.parser.Protocol
import com.eternalvpn.parser.Security
import com.eternalvpn.parser.ShadowsocksCredential
import com.eternalvpn.parser.VpnConfig
import java.security.SecureRandom
import java.util.Base64

/** Android VpnService and hev use the same private tunnel addresses. */
object EngineDefaults {
    const val TUN_IPV4 = "10.0.0.2"
    const val TUN_IPV6 = "fd00::2"
    const val MTU = 1500
    const val LOOPBACK_IPV4 = "127.0.0.1"
    const val LOOPBACK_IPV6 = "::1"
    const val DEFAULT_SOCKS_PORT = 10808
}

/**
 * The only proxy endpoint exposed to another process must be loopback and
 * authenticated. The password is deliberately excluded from [toString].
 */
data class LocalProxyConfig(
    val host: String = EngineDefaults.LOOPBACK_IPV4,
    val port: Int = EngineDefaults.DEFAULT_SOCKS_PORT,
    val username: String = "eternalvpn",
    val password: String,
) {
    init {
        require(host == EngineDefaults.LOOPBACK_IPV4 || host == EngineDefaults.LOOPBACK_IPV6) {
            "The local proxy must bind to a loopback address"
        }
        require(port in 1..65535) { "The local proxy port is invalid" }
        require(username.isNotBlank() && !username.hasConfigControlCharacters()) {
            "The local proxy username is invalid"
        }
        require(password.isNotBlank() && !password.hasConfigControlCharacters()) {
            "The local proxy password is invalid"
        }
        require(username.length <= 255 && password.length <= 255) {
            "The local proxy credentials are too long"
        }
    }

    override fun toString(): String =
        "LocalProxyConfig(host=$host, port=$port, username=••••, password=••••)"

    companion object {
        /** Creates a fresh credential for one engine session; never reuse a hard-coded password. */
        fun create(
            host: String = EngineDefaults.LOOPBACK_IPV4,
            port: Int = EngineDefaults.DEFAULT_SOCKS_PORT,
        ): LocalProxyConfig {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            val password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            return LocalProxyConfig(host = host, port = port, password = password)
        }
    }
}

/** Inputs needed to start one Xray + hev session. */
data class EngineConfig(
    val vpn: VpnConfig,
    val local: LocalProxyConfig = LocalProxyConfig.create(),
    val mtu: Int = EngineDefaults.MTU,
    val dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8"),
    val tunIpv4: String = EngineDefaults.TUN_IPV4,
    val tunIpv6: String = EngineDefaults.TUN_IPV6,
) {
    /** Safe diagnostics only: never include the VPN credential or local password. */
    override fun toString(): String =
        "EngineConfig(fingerprint=${vpn.fingerprint}, local=${local.host}:${local.port}, mtu=$mtu)"

    fun validate() {
        require(mtu in 576..65535) { "The tunnel MTU is invalid" }
        require(tunIpv4.isNotBlank() && !tunIpv4.hasConfigControlCharacters()) {
            "The tunnel IPv4 address is invalid"
        }
        require(tunIpv6.isNotBlank() && !tunIpv6.hasConfigControlCharacters()) {
            "The tunnel IPv6 address is invalid"
        }
        require(dnsServers.all { it.isIpLiteral() }) { "DNS servers must be IP literals" }
        require(vpn.serverHost.isNotBlank() && !vpn.serverHost.hasConfigControlCharacters()) {
            "The server address is invalid"
        }
        require(vpn.serverPort in 1..65535) { "The server port is invalid" }
        when (vpn.protocol) {
            Protocol.VLESS, Protocol.VMESS -> require(vpn.credential is IdCredential) {
                "The protocol credential is invalid"
            }
            Protocol.TROJAN -> require(vpn.credential is PasswordCredential) {
                "The protocol credential is invalid"
            }
            Protocol.SHADOWSOCKS -> require(vpn.credential is ShadowsocksCredential) {
                "The protocol credential is invalid"
            }
        }
        if (vpn.stream.security == Security.REALITY) {
            require(!vpn.stream.publicKey.isNullOrBlank() && !vpn.stream.shortId.isNullOrBlank()) {
                "REALITY requires a public key and short id"
            }
        }
        require(vpn.stream.headerType.isNullOrBlank() || vpn.stream.headerType == "none") {
            "This Xray version does not support the requested TCP header"
        }
        require(vpn.stream.flow.isNullOrBlank() || vpn.protocol == Protocol.VLESS) {
            "Flow is only supported for VLESS"
        }
        val flow = vpn.stream.flow?.takeIf { it.isNotBlank() }
        if (flow != null) {
            require(flow in setOf("xtls-rprx-vision", "xtls-rprx-vision-udp443")) {
                "The VLESS flow is not supported by this Xray version"
            }
        }
        if (vpn.protocol == Protocol.VMESS) {
            require(vpn.stream.alterId == 0) {
                "VMess alterId is not supported by this Xray version"
            }
        }
    }
}

private fun String.hasConfigControlCharacters(): Boolean = any { it == '\n' || it == '\r' || it == '\u0000' }

private fun String.isIpLiteral(): Boolean {
    if (hasConfigControlCharacters() || isBlank()) return false
    if (contains(':')) return matches(Regex("[0-9A-Fa-f:.]+"))
    val parts = split('.')
    return matches(Regex("[0-9.]+")) && parts.size == 4 && parts.all { part ->
        part.toIntOrNull()?.let { it in 0..255 } == true
    }
}

enum class EngineState {
    IDLE,
    STARTING,
    CONNECTING,
    CONNECTED,
    FAILED,
    STOPPING,
}

enum class ProbeFailure {
    NETWORK_UNAVAILABLE,
    TIMEOUT,
    CONNECTION_REFUSED,
    INVALID_RESPONSE,
    VERIFY_ERROR,
}

/** A real probe result. Only status 204 with no failure counts as verified. */
data class ProbeResult(
    val statusCode: Int? = null,
    val latencyMs: Long? = null,
    val failure: ProbeFailure? = null,
) {
    val isVerified: Boolean
        get() = failure == null && statusCode == 204 && latencyMs != null && latencyMs >= 0

    companion object {
        fun verified(latencyMs: Long): ProbeResult = ProbeResult(204, latencyMs)
        fun failed(failure: ProbeFailure, statusCode: Int? = null): ProbeResult =
            ProbeResult(statusCode = statusCode, failure = failure)
    }
}

class EngineException(message: String, cause: Throwable? = null) : Exception(message, cause)
