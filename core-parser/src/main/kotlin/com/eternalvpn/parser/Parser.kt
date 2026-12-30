package com.eternalvpn.parser

import java.security.MessageDigest

/** Result of parsing one share link. */
sealed interface ParsedLine {
    data class Ok(val config: VpnConfig) : ParsedLine
    data class Bad(val reason: ParseReason, val extra: String? = null) : ParsedLine
}

interface ConfigParser {
    val scheme: String
    fun parse(link: String): ParsedLine
}

/** Computes the de-duplication fingerprint: server + port + credential + transport. */
object Fingerprint {
    fun of(protocol: Protocol, host: String, port: Int, transport: Transport, credential: Credential): String {
        val material = buildString {
            append(protocol.name).append('|')
            append(host.trim().lowercase()).append('|')
            append(port).append('|')
            append(transport.name).append('|')
            append(credential.canonical)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/** Base64 that accepts standard, URL-safe and unpadded alphabets. */
internal object Base64Url {
    fun decode(text: String): String? {
        val cleaned = text.trim().replace("\n", "").replace("\r", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        val padded = cleaned + "=".repeat((4 - cleaned.length % 4) % 4)
        val bytes = try {
            java.util.Base64.getDecoder().decode(padded)
        } catch (_: IllegalArgumentException) {
            try {
                java.util.Base64.getUrlDecoder().decode(padded)
            } catch (_: IllegalArgumentException) {
                return null
            }
        }
        return try {
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}

internal object Transports {
    fun from(name: String?): Transport = when (name?.trim()?.lowercase()) {
        null, "", "tcp", "raw", "h2", "http" -> Transport.TCP
        "ws", "websocket" -> Transport.WS
        "grpc", "gun" -> Transport.GRPC
        "xhttp", "httpupgrade", "h2upgrade", "splithttp" -> Transport.XHTTP
        else -> Transport.TCP
    }

    fun security(
        name: String?,
        hasRealityKey: Boolean,
        default: Security = Security.NONE,
    ): Security = when (name?.trim()?.lowercase()) {
        "reality" -> Security.REALITY
        "tls", "xtls" -> Security.TLS
        "none" -> if (hasRealityKey) Security.REALITY else Security.NONE
        null, "" -> if (hasRealityKey) Security.REALITY else default
        else -> default
    }
}

/** Builds a share link back from a parsed config (used by export). */
object ShareLinkBuilder {

    fun build(config: VpnConfig): String {
        val name = config.name.substringAfterLast('·').ifBlank { config.name }
        return when (config.protocol) {
            Protocol.VLESS -> vless(config, name)
            Protocol.TROJAN -> trojan(config, name)
            Protocol.VMESS -> vmess(config, name)
            Protocol.SHADOWSOCKS -> shadowsocks(config, name)
        }
    }

    private fun vless(c: VpnConfig, name: String): String = buildString {
        append("vless://").append(encode(id(c))).append('@').append(c.serverHost).append(':').append(c.serverPort)
        append('?').append("type=").append(c.stream.transport.name.lowercase())
        append("&security=").append(securityName(c.stream))
        c.stream.sni?.let { append("&sni=").append(encode(it)) }
        c.stream.path?.let { append("&path=").append(encode(it)) }
        c.stream.host?.let { append("&host=").append(encode(it)) }
        c.stream.serviceName?.let { append("&serviceName=").append(encode(it)) }
        c.stream.publicKey?.let { append("&pbk=").append(encode(it)) }
        c.stream.shortId?.let { append("&sid=").append(encode(it)) }
        c.stream.fingerprint?.let { append("&fp=").append(encode(it)) }
        c.stream.flow?.let { append("&flow=").append(encode(it)) }
        append('#').append(encode(name))
    }

    private fun trojan(c: VpnConfig, name: String): String = buildString {
        append("trojan://").append(encode(password(c))).append('@').append(c.serverHost).append(':').append(c.serverPort)
        append('?').append("type=").append(c.stream.transport.name.lowercase())
        append("&security=").append(securityName(c.stream))
        c.stream.sni?.let { append("&sni=").append(encode(it)) }
        c.stream.path?.let { append("&path=").append(encode(it)) }
        c.stream.host?.let { append("&host=").append(encode(it)) }
        c.stream.flow?.let { append("&flow=").append(encode(it)) }
        append('#').append(encode(name))
    }

    private fun vmess(c: VpnConfig, name: String): String {
        val json = buildString {
            append("{")
            append("\"v\":\"2\",")
            append("\"ps\":").append(jsonString(name)).append(',')
            append("\"add\":").append(jsonString(c.serverHost)).append(',')
            append("\"port\":").append(c.serverPort).append(',')
            append("\"id\":").append(jsonString(id(c))).append(',')
            append("\"aid\":").append(c.stream.alterId).append(',')
            append("\"scy\":\"auto\",")
            append("\"net\":\"").append(net(c.stream.transport)).append("\",")
            append("\"type\":\"none\",")
            append("\"host\":").append(jsonString(c.stream.host ?: "")).append(',')
            append("\"path\":").append(jsonString(c.stream.path ?: "")).append(',')
            append("\"tls\":\"").append(securityName(c.stream)).append("\",")
            append("\"sni\":").append(jsonString(c.stream.sni ?: ""))
            append("}")
        }
        return "vmess://" + java.util.Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
    }

    private fun shadowsocks(c: VpnConfig, name: String): String {
        val credential = c.credential as? ShadowsocksCredential ?: return ""
        val body = "${credential.method}:${credential.password}"
        val encoded = java.util.Base64.getEncoder().encodeToString(body.toByteArray(Charsets.UTF_8))
        return "ss://$encoded@${c.serverHost}:${c.serverPort}#" + encode(name)
    }

    private fun net(transport: Transport) = when (transport) {
        Transport.TCP -> "tcp"
        Transport.WS -> "ws"
        Transport.GRPC -> "grpc"
        Transport.XHTTP -> "xhttp"
    }

    private fun securityName(stream: StreamSettings) = when (stream.security) {
        Security.NONE -> "none"
        Security.TLS -> "tls"
        Security.REALITY -> "reality"
    }

    private fun id(c: VpnConfig) = (c.credential as? IdCredential)?.id ?: ""
    private fun password(c: VpnConfig) = (c.credential as? PasswordCredential)?.password ?: ""

    private fun jsonString(value: String) = "\"" + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n") + "\""

    private fun encode(value: String) = java.net.URLEncoder.encode(value, "UTF-8")
}
