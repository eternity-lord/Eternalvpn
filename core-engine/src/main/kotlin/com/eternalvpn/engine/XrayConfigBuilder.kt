package com.eternalvpn.engine

import com.eternalvpn.parser.IdCredential
import com.eternalvpn.parser.PasswordCredential
import com.eternalvpn.parser.Protocol
import com.eternalvpn.parser.Security
import com.eternalvpn.parser.ShadowsocksCredential
import com.eternalvpn.parser.Transport
import com.eternalvpn.parser.VpnConfig

/** Builds the flat outbound schema used by current Xray-core. */
object XrayConfigBuilder {
    fun build(config: EngineConfig): String {
        config.validate()
        return JsonCodec.encode(document(config))
    }

    /** Exposed internally so JVM tests can inspect the document without a JSON dependency. */
    internal fun document(config: EngineConfig): Map<String, Any?> {
        config.validate()
        val vpn = config.vpn
        val local = config.local
        val inbound = linkedMapOf<String, Any?>(
            "tag" to "socks",
            "listen" to local.host,
            "port" to local.port,
            "protocol" to "socks",
            "settings" to linkedMapOf<String, Any?>(
                "auth" to "password",
                "udp" to true,
                "ip" to local.host,
                "users" to listOf(
                    linkedMapOf<String, Any?>(
                        "user" to local.username,
                        "pass" to local.password,
                    ),
                ),
            ),
        )
        val outbound = linkedMapOf<String, Any?>(
            "tag" to "proxy",
            "protocol" to vpn.protocol.wireName,
            "settings" to outboundSettings(vpn),
            "streamSettings" to streamSettings(vpn),
        )
        return linkedMapOf(
            // Do not enable access/error logs: native errors can contain configuration values.
            "log" to linkedMapOf<String, Any?>("loglevel" to "none", "access" to "none"),
            "stats" to emptyMap<String, Any?>(),
            "policy" to linkedMapOf<String, Any?>(
                "system" to linkedMapOf<String, Any?>(
                    "statsOutboundUplink" to true,
                    "statsOutboundDownlink" to true,
                ),
            ),
            "inbounds" to listOf(inbound),
            "outbounds" to listOf(outbound),
        )
    }

    private fun outboundSettings(vpn: VpnConfig): Map<String, Any?> {
        val common = linkedMapOf<String, Any?>(
            "address" to vpn.serverHost,
            "port" to vpn.serverPort,
        )
        return when (vpn.protocol) {
            Protocol.VLESS -> {
                val id = (vpn.credential as IdCredential).id
                common.apply {
                    put("id", id)
                    put("encryption", "none")
                    vpn.stream.flow?.takeIf { it.isNotBlank() }?.let { put("flow", it) }
                }
            }
            Protocol.VMESS -> common.apply {
                put("id", (vpn.credential as IdCredential).id)
                put("security", "auto")
            }
            Protocol.TROJAN -> common.apply {
                put("password", (vpn.credential as PasswordCredential).password)
            }
            Protocol.SHADOWSOCKS -> {
                val credential = vpn.credential as ShadowsocksCredential
                common.apply {
                    put("method", credential.method)
                    put("password", credential.password)
                }
            }
        }
    }

    private fun streamSettings(vpn: VpnConfig): Map<String, Any?> {
        val stream = vpn.stream
        val result = linkedMapOf<String, Any?>(
            "network" to when (stream.transport) {
                Transport.TCP -> "tcp"
                Transport.WS -> "ws"
                Transport.GRPC -> "grpc"
                Transport.XHTTP -> "xhttp"
            },
            "security" to when (stream.security) {
                Security.NONE -> "none"
                Security.TLS -> "tls"
                Security.REALITY -> "reality"
            },
        )
        when (stream.security) {
            Security.NONE -> Unit
            Security.TLS -> result["tlsSettings"] = tlsSettings(vpn)
            Security.REALITY -> result["realitySettings"] = realitySettings(vpn)
        }
        when (stream.transport) {
            Transport.TCP -> Unit
            Transport.WS -> result["wsSettings"] = linkedMapOf<String, Any?>(
                "host" to (stream.host ?: stream.sni ?: vpn.serverHost),
                "path" to (stream.path ?: "/"),
            )
            Transport.GRPC -> result["grpcSettings"] = linkedMapOf<String, Any?>(
                "authority" to (stream.host ?: stream.sni ?: vpn.serverHost),
            ).apply {
                stream.serviceName?.takeIf { it.isNotBlank() }?.let { put("serviceName", it) }
            }
            Transport.XHTTP -> result["xhttpSettings"] = linkedMapOf<String, Any?>(
                "host" to (stream.host ?: stream.sni ?: vpn.serverHost),
                "path" to (stream.path ?: "/"),
            )
        }
        return result
    }

    private fun tlsSettings(vpn: VpnConfig): Map<String, Any?> {
        val stream = vpn.stream
        return linkedMapOf<String, Any?>(
            "serverName" to (stream.sni ?: vpn.serverHost),
            // Explicitly secure: imported links can never enable insecure TLS.
            "allowInsecure" to false,
        ).apply {
            stream.fingerprint?.takeIf { it.isNotBlank() }?.let { put("fingerprint", it) }
            stream.alpn?.takeIf { it.isNotBlank() }?.let { value ->
                put("alpn", value.split(',').map { it.trim() }.filter { it.isNotEmpty() })
            }
        }
    }

    private fun realitySettings(vpn: VpnConfig): Map<String, Any?> {
        val stream = vpn.stream
        return linkedMapOf<String, Any?>(
            "serverName" to (stream.sni ?: vpn.serverHost),
            "publicKey" to requireNotNull(stream.publicKey),
            "shortId" to requireNotNull(stream.shortId),
        ).apply {
            stream.fingerprint?.takeIf { it.isNotBlank() }?.let { put("fingerprint", it) }
        }
    }

    private val Protocol.wireName: String
        get() = when (this) {
            Protocol.VLESS -> "vless"
            Protocol.VMESS -> "vmess"
            Protocol.TROJAN -> "trojan"
            Protocol.SHADOWSOCKS -> "shadowsocks"
        }
}
