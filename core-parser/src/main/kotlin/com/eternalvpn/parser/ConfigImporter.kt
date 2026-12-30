package com.eternalvpn.parser

/**
 * Turns raw clipboard / subscription / file text into configs.
 *
 * De-duplication is by fingerprint (server + port + credential + transport);
 * duplicates are counted, not repeated.
 */
class ConfigImporter(
    private val parsers: List<ConfigParser> = defaultParsers(),
) {

    constructor() : this(defaultParsers())

    private val byScheme: Map<String, ConfigParser> = parsers.associateBy { it.scheme }

    fun import(text: String, subscriptionId: String? = null): ImportResult =
        importLinks(decodeSubscriptionBody(text), subscriptionId)

    fun importLinks(lines: List<String>, subscriptionId: String? = null): ImportResult {
        if (lines.all { it.isBlank() || it.trim().startsWith("#") }) {
            return ImportResult.Failed(listOf(ParseIssue(0, "".asSafePreview(), ParseReason.EMPTY)))
        }
        val configs = ArrayList<VpnConfig>()
        val issues = ArrayList<ParseIssue>()
        val seen = HashSet<String>()
        var duplicates = 0

        lines.forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            if (!line.contains("://")) {
                issues += ParseIssue(index, line.asSafePreview(), ParseReason.UNSUPPORTED_SCHEME)
                return@forEachIndexed
            }
            val scheme = line.substringBefore("://").lowercase()
            val parser = byScheme[scheme]
            if (parser == null) {
                issues += ParseIssue(index, line.asSafePreview(), ParseReason.UNSUPPORTED_SCHEME, scheme)
                return@forEachIndexed
            }
            when (val result = parser.parse(line)) {
                is ParsedLine.Bad -> issues += ParseIssue(
                    index,
                    line.asSafePreview(),
                    result.reason,
                    result.extra,
                )
                is ParsedLine.Ok -> {
                    val config = result.config
                    if (!seen.add(config.fingerprint)) {
                        duplicates++
                        issues += ParseIssue(index, line.asSafePreview(), ParseReason.DUPLICATE, config.serverHost)
                    } else {
                        configs += if (subscriptionId == null) {
                            config
                        } else {
                            config.copy(subscriptionId = subscriptionId)
                        }
                    }
                }
            }
        }

        return when {
            configs.isEmpty() && issues.isNotEmpty() -> ImportResult.Failed(issues)
            issues.isNotEmpty() -> ImportResult.Partial(configs, issues, duplicates)
            else -> ImportResult.Parsed(configs, duplicates)
        }
    }

    /**
     * Subscriptions are either plain link lists or a single base64 blob.
     */
    fun decodeSubscriptionBody(body: String): List<String> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.any { it.contains("://") }) return lines
        val decoded = Base64Url.decode(trimmed) ?: return lines
        return decoded.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    companion object {
        fun defaultParsers(): List<ConfigParser> = listOf(
            VlessParser,
            VmessParser,
            TrojanParser,
            ShadowsocksParser,
        )
    }
}
