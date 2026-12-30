package com.eternalvpn.parser

/**
 * `vmess://<base64 of a JSON object>` — the VMess v2 share-link format.
 */
object VmessParser : ConfigParser {

    override val scheme: String = "vmess"

    override fun parse(link: String): ParsedLine {
        val body = link.trim().removePrefix("vmess://").trim()
        if (body.isEmpty()) return ParsedLine.Bad(ParseReason.BAD_BASE64)

        val jsonText = Base64Url.decode(body) ?: return ParsedLine.Bad(ParseReason.BAD_BASE64)
        val json = MiniJson.parseObject(jsonText) ?: return ParsedLine.Bad(ParseReason.BAD_JSON)

        val host = json.string("add")?.trim().orEmpty()
        if (host.isEmpty()) return ParsedLine.Bad(ParseReason.MISSING_HOST)
        val port = json.intOf("port") ?: return ParsedLine.Bad(ParseReason.INVALID_PORT, json.string("port") ?: "")
        if (port !in 1..65535) return ParsedLine.Bad(ParseReason.INVALID_PORT, port.toString())

        val id = json.string("id")?.trim().orEmpty()
        if (id.isEmpty()) return ParsedLine.Bad(ParseReason.MISSING_ID)

        val transport = Transports.from(json.string("net"))
        val publicKey = json.string("pbk")?.takeIf { it.isNotBlank() }
        val security = Transports.security(json.string("tls"), publicKey != null)
        if (security == Security.REALITY && publicKey == null) {
            return ParsedLine.Bad(ParseReason.REALITY_PUBLIC_KEY_REQUIRED)
        }

        val stream = StreamSettings(
            transport = transport,
            security = security,
            path = json.string("path")?.takeIf { it.isNotBlank() },
            host = json.string("host")?.takeIf { it.isNotBlank() },
            serviceName = json.string("servicename")?.takeIf { it.isNotBlank() },
            sni = json.string("sni")?.takeIf { it.isNotBlank() } ?: if (security != Security.NONE) host else null,
            alpn = json.string("alpn")?.takeIf { it.isNotBlank() },
            fingerprint = json.string("fp")?.takeIf { it.isNotBlank() },
            publicKey = publicKey,
            shortId = json.string("sid")?.takeIf { it.isNotBlank() },
            alterId = json.intOf("aid") ?: 0,
            headerType = json.string("type")?.takeIf { it.isNotBlank() && it != "none" },
            flow = json.string("flow")?.takeIf { it.isNotBlank() },
        )
        val name = json.string("ps")?.takeIf { it.isNotBlank() } ?: "$host:$port"

        return ParsedLine.Ok(
            VpnConfig(
                fingerprint = Fingerprint.of(Protocol.VMESS, host, port, transport, IdCredential(id)),
                name = name,
                protocol = Protocol.VMESS,
                serverHost = host,
                serverPort = port,
                credential = IdCredential(id),
                stream = stream,
                countryCode = CountryFromRemark.parse(name),
            )
        )
    }

    private fun Map<String, Any?>.string(key: String): String? = when (val value = this[key]) {
        null -> null
        is String -> value
        is Number -> value.toString()
        is Boolean -> value.toString()
        else -> null
    }

    private fun Map<String, Any?>.intOf(key: String): Int? = when (val value = this[key]) {
        is Number -> value.toInt()
        is String -> value.trim().toIntOrNull()
        else -> null
    }
}
