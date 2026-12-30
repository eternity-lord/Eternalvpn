package com.eternalvpn.parser

/** `trojan://password@host:port?security=tls&type=ws&...#name` */
object TrojanParser : ConfigParser {

    override val scheme: String = "trojan"

    override fun parse(link: String): ParsedLine {
        val parts = LinkSyntax.parse(link) ?: return ParsedLine.Bad(ParseReason.MALFORMED_URL)
        if (!parts.hasUserInfo) return ParsedLine.Bad(ParseReason.MALFORMED_URL)
        val host = parts.host.trim()
        if (host.isEmpty()) return ParsedLine.Bad(ParseReason.MISSING_HOST)
        val port = parts.port ?: return ParsedLine.Bad(ParseReason.INVALID_PORT, parts.host)
        if (port !in 1..65535) return ParsedLine.Bad(ParseReason.INVALID_PORT, port.toString())

        val password = LinkSyntax.percentDecode(parts.userInfo)
        if (password.isEmpty()) return ParsedLine.Bad(ParseReason.MISSING_PASSWORD)

        val query = LinkSyntax.queryOf(parts)
        val transport = Transports.from(query["type"])
        val publicKey = query["pbk"]?.takeIf { it.isNotBlank() }
        // Trojan is TLS by default when a link omits the security parameter.
        val security = Transports.security(query["security"], publicKey != null, default = Security.TLS)
        if (security == Security.REALITY && publicKey == null) {
            return ParsedLine.Bad(ParseReason.REALITY_PUBLIC_KEY_REQUIRED)
        }

        val stream = StreamSettings(
            transport = transport,
            security = security,
            path = query["path"]?.takeIf { it.isNotBlank() },
            host = query["host"]?.takeIf { it.isNotBlank() },
            serviceName = query["servicename"]?.takeIf { it.isNotBlank() },
            sni = query["sni"]?.takeIf { it.isNotBlank() } ?: if (security != Security.NONE) host else null,
            alpn = query["alpn"]?.takeIf { it.isNotBlank() },
            fingerprint = query["fp"]?.takeIf { it.isNotBlank() },
            publicKey = publicKey,
            shortId = query["sid"]?.takeIf { it.isNotBlank() },
            flow = query["flow"]?.takeIf { it.isNotBlank() },
        )
        val name = (if (parts.fragment.isNotEmpty()) LinkSyntax.percentDecode(parts.fragment) else "")
            .ifBlank { "$host:$port" }

        return ParsedLine.Ok(
            VpnConfig(
                fingerprint = Fingerprint.of(Protocol.TROJAN, host, port, transport, PasswordCredential(password)),
                name = name,
                protocol = Protocol.TROJAN,
                serverHost = host,
                serverPort = port,
                credential = PasswordCredential(password),
                stream = stream,
                countryCode = CountryFromRemark.parse(name),
            )
        )
    }
}
