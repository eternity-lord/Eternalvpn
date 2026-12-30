package com.eternalvpn.parser

import java.net.URLDecoder

/**
 * Minimal, dependency-free parser for the `scheme://userinfo@host:port?query#name`
 * shape used by every V2Ray share link.
 */
internal object LinkSyntax {

    data class Parts(
        val scheme: String,
        val userInfo: String,
        val host: String,
        val port: Int?,
        val query: String,
        val fragment: String,
        /** Everything before `?`/`#`, kept for protocols such as `ss://` where userinfo may be base64. */
        val authority: String,
        /** True only when the authority actually contains a user-info separator. */
        val hasUserInfo: Boolean,
    )

    fun parse(link: String): Parts? {
        val raw = link.trim()
        if (raw.isEmpty()) return null
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = raw.substring(0, schemeEnd).lowercase()
        var rest = raw.substring(schemeEnd + 3)

        val fragment = substringAfterFirst(rest, '#')
        if (fragment != null) rest = rest.substring(0, rest.length - fragment.length - 1)

        val query = substringAfterFirst(rest, '?')
        if (query != null) rest = rest.substring(0, rest.length - query.length - 1)

        val authority = rest
        if (authority.isEmpty()) return null

        val at = authority.lastIndexOf('@')
        val userInfo = if (at >= 0) authority.substring(0, at) else ""
        val hostPort = if (at >= 0) authority.substring(at + 1) else authority

        val (host, port) = splitHostPort(hostPort) ?: return null
        return Parts(
            scheme = scheme,
            userInfo = userInfo,
            host = host,
            port = port,
            query = query ?: "",
            fragment = fragment ?: "",
            authority = authority,
            hasUserInfo = at >= 0,
        )
    }

    fun splitHostPort(hostPort: String): Pair<String, Int?>? {
        if (hostPort.isEmpty()) return null
        if (hostPort.startsWith("[")) {
            val close = hostPort.indexOf(']')
            if (close < 0) return null
            val host = hostPort.substring(1, close)
            val rest = hostPort.substring(close + 1)
            val port = if (rest.startsWith(":")) rest.substring(1).toIntOrNull() else null
            return host to port
        }
        val colon = hostPort.lastIndexOf(':')
        if (colon < 0) return hostPort to null
        val host = hostPort.substring(0, colon)
        val portText = hostPort.substring(colon + 1)
        val port = portText.toIntOrNull() ?: return null
        if (host.isEmpty()) return null
        return host to port
    }

    fun queryOf(parts: Parts): Map<String, String> {
        if (parts.query.isEmpty()) return emptyMap()
        return parts.query.split('&')
            .filter { it.isNotEmpty() }
            .associate { pair ->
                val idx = pair.indexOf('=')
                val key = if (idx >= 0) pair.substring(0, idx) else pair
                val value = if (idx >= 0) percentDecode(pair.substring(idx + 1)) else ""
                key.lowercase() to value
            }
    }

    fun percentDecode(value: String): String = try {
        URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun substringAfterFirst(text: String, marker: Char): String? {
        val index = text.indexOf(marker)
        return if (index >= 0) text.substring(index + 1) else null
    }
}

/** Country code guessed from the human readable remark, e.g. "[IR] · تهران". */
object CountryFromRemark {

    fun parse(name: String?): String? {
        if (name.isNullOrBlank()) return null
        // Flag emoji are two regional indicator code points.
        val codePoints = name.codePoints().toArray()
        if (codePoints.size >= 2) {
            val first = codePoints[0]
            val second = codePoints[1]
            if (first in 0x1F1E6..0x1F1FF && second in 0x1F1E6..0x1F1FF) {
                return "${regionalIndicator(first)}${regionalIndicator(second)}"
            }
        }
        Regex("(?:^|\\[|\\s|•|-)([A-Z]{2})(?:\\]|\\s|•|-|$)").find(name)?.let { return it.groupValues[1] }
        return null
    }

    private fun regionalIndicator(codePoint: Int): Char =
        'A' + (codePoint - 0x1F1E6)
}
