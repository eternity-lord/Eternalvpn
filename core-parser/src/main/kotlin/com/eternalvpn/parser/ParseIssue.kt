package com.eternalvpn.parser

/**
 * Reason an input line was rejected. [extra] carries a single non-sensitive
 * detail (for example the offending port) and is safe to show to the user.
 */
enum class ParseReason(val english: String, val persian: String) {
    EMPTY("Empty line", "خط خالی"),
    UNSUPPORTED_SCHEME("Unsupported link scheme", "پیوند با طرح پشتیبانی‌شده نیست"),
    MALFORMED_URL("Link is not a valid URL", "پیوند معتبر نیست"),
    MISSING_HOST("Server address is missing", "آدرس سرور خالی است"),
    INVALID_PORT("Server port is invalid", "پورت سرور معتبر نیست"),
    MISSING_ID("User id is missing", "شناسه کاربر خالی است"),
    MISSING_PASSWORD("Password is missing", "رمز عبور خالی است"),
    BAD_BASE64("Base64 payload is invalid", "محتوای Base64 معتبر نیست"),
    BAD_JSON("Payload is not valid JSON", "محتوا JSON معتبر نیست"),
    UNKNOWN_PROTOCOL("Protocol is not recognised", "پروتکل شناخته‌شده نیست"),
    REALITY_PUBLIC_KEY_REQUIRED("REALITY needs a public key", "برای REALITY کلید عمومی لازم است"),
    DUPLICATE("Duplicate of another entry", "تکراری است"),
}

data class ParseIssue(
    val lineIndex: Int,
    /** The offending input, truncated. Never contains credentials after masking. */
    val preview: String,
    val reason: ParseReason,
    val extra: String? = null,
)

sealed interface ImportResult {
    /** Links dropped because an identical config was already seen. */
    val duplicates: Int

    data class Parsed(val configs: List<VpnConfig>, override val duplicates: Int = 0) : ImportResult
    data class Partial(
        val configs: List<VpnConfig>,
        val issues: List<ParseIssue>,
        override val duplicates: Int = 0,
    ) : ImportResult

    data class Failed(val issues: List<ParseIssue>) : ImportResult {
        override val duplicates: Int get() = 0
    }
}

/**
 * Truncates and masks a raw link for display.
 *
 * Opaque VMess/Shadowsocks payloads and all non-link input are masked rather
 * than echoed: an invalid line can itself contain a credential.
 */
fun String.asSafePreview(maxLength: Int = 48): String {
    val cleaned = trim()
    val schemeEnd = cleaned.indexOf("://")
    val preview = if (schemeEnd > 0) {
        val scheme = cleaned.substring(0, schemeEnd)
        val authority = cleaned.substring(schemeEnd + 3)
            .substringBefore('#')
            .substringBefore('?')
        val at = authority.lastIndexOf('@')
        val safeAuthority = when {
            at >= 0 -> "••••@" + authority.substring(at + 1)
            // Without `@`, the authority may be a credential rather than a host.
            // Never echo it in an error preview.
            scheme.equals("vless", ignoreCase = true) || scheme.equals("trojan", ignoreCase = true) -> "••••"
            else -> "••••"
        }
        "$scheme://$safeAuthority"
    } else {
        "••••"
    }
    return if (preview.length > maxLength) preview.take(maxLength) + "…" else preview
}
