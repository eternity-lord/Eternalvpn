package com.eternalvpn.parser

/**
 * Shadowsocks share links, all three common shapes:
 *  - `ss://base64(method:password@host:port)#name`
 *  - `ss://base64(method:password)@host:port#name`
 *  - `ss://method:password@host:port#name`
 */
object ShadowsocksParser : ConfigParser {

    override val scheme: String = "ss"

    override fun parse(link: String): ParsedLine {
        val parts = LinkSyntax.parse(link) ?: return ParsedLine.Bad(ParseReason.MALFORMED_URL)
        val query = LinkSyntax.queryOf(parts)
        if (query.containsKey("v2ray-plugin") || query.containsKey("obfs")) {
            // Plugins are not modelled; the server itself is still usable.
        }

        var methodPassword = parts.userInfo
        var hostPort = parts.host to parts.port

        if (hostPort.first.isEmpty() || hostPort.second == null) {
            // Whole-body base64 form: ss://base64(method:password@host:port)
            val decodedAll = Base64Url.decode(parts.authority)
            if (decodedAll != null) {
                val at = decodedAll.lastIndexOf('@')
                if (at > 0) {
                    methodPassword = decodedAll.substring(0, at)
                    hostPort = LinkSyntax.splitHostPort(decodedAll.substring(at + 1))
                        ?: return ParsedLine.Bad(ParseReason.MALFORMED_URL)
                }
            }
        } else {
            val decodedUser = Base64Url.decode(parts.userInfo)
            if (decodedUser != null && decodedUser.contains(':') && !decodedUser.contains('@')) {
                methodPassword = decodedUser
            }
        }

        val colon = methodPassword.indexOf(':')
        if (colon <= 0) return ParsedLine.Bad(ParseReason.MISSING_PASSWORD)
        val method = methodPassword.substring(0, colon)
        val password = methodPassword.substring(colon + 1)
        if (method.isEmpty()) return ParsedLine.Bad(ParseReason.MISSING_PASSWORD)
        if (password.isEmpty()) return ParsedLine.Bad(ParseReason.MISSING_PASSWORD)

        val host = hostPort.first.trim()
        if (host.isEmpty()) return ParsedLine.Bad(ParseReason.MISSING_HOST)
        val port = hostPort.second ?: return ParsedLine.Bad(ParseReason.INVALID_PORT, hostPort.first)
        if (port !in 1..65535) return ParsedLine.Bad(ParseReason.INVALID_PORT, port.toString())

        val name = (if (parts.fragment.isNotEmpty()) LinkSyntax.percentDecode(parts.fragment) else "")
            .ifBlank { "$host:$port" }

        val credential = ShadowsocksCredential(method, password)
        return ParsedLine.Ok(
            VpnConfig(
                fingerprint = Fingerprint.of(Protocol.SHADOWSOCKS, host, port, Transport.TCP, credential),
                name = name,
                protocol = Protocol.SHADOWSOCKS,
                serverHost = host,
                serverPort = port,
                credential = credential,
                stream = StreamSettings(transport = Transport.TCP, security = Security.NONE),
                countryCode = CountryFromRemark.parse(name),
            )
        )
    }
}
