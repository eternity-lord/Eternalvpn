package com.eternalvpn.parser

import com.eternalvpn.parser.support.case
import com.eternalvpn.parser.support.check
import com.eternalvpn.parser.support.checkEquals
import com.eternalvpn.parser.support.suite

private val LINKS = listOf(
    "vless://11111111-2222-3333-4444-555555555555@a.example:443?security=tls#A",
    "trojan://pw@b.example:443?security=tls#B",
    "ss://" + java.util.Base64.getEncoder().encodeToString("aes-256-gcm:pw@c.example:8388".toByteArray()) + "#C",
    "vless://11111111-2222-3333-4444-555555555555@a.example:443?security=tls#A-duplicate",
    "not a link at all",
    "unknownscheme://x@y:1",
    "",
)

fun importerSuite(): com.eternalvpn.parser.support.Suite {
    val importer = ConfigImporter()
    return suite(
        "core-parser import",
        case("mixed import keeps valid links, reports the rest") {
            val result = importer.import(LINKS.joinToString("\n"))
            check(result is ImportResult.Partial, "expected partial, got $result")
            result as ImportResult.Partial
            checkEquals(3, result.configs.size, "valid configs")
            checkEquals(1, result.duplicates, "duplicates counted")
            checkEquals(3, result.issues.size, "issues")
            checkEquals(ParseReason.DUPLICATE, result.issues[0].reason)
            checkEquals(ParseReason.UNSUPPORTED_SCHEME, result.issues[1].reason)
            checkEquals(ParseReason.UNSUPPORTED_SCHEME, result.issues[2].reason, "unknown scheme")
        },
        case("base64 subscription body is decoded") {
            val body = LINKS.take(3).joinToString("\n")
            val encoded = java.util.Base64.getEncoder().encodeToString(body.toByteArray())
            val result = importer.import(encoded)
            check(result is ImportResult.Parsed, "expected parsed, got $result")
            checkEquals(3, (result as ImportResult.Parsed).configs.size)
        },
        case("all-invalid input reports Failed") {
            val result = importer.import("hello\nnope")
            check(result is ImportResult.Failed, "expected failed")
        },
        case("blank input reports an empty-line issue") {
            val result = importer.import("  \n# comment only")
            check(result is ImportResult.Failed, "expected failed")
            checkEquals(ParseReason.EMPTY, (result as ImportResult.Failed).issues.single().reason)
        },
        case("subscription id is stamped on imported configs") {
            val result = importer.import(LINKS[0], subscriptionId = "sub-1")
            check(result is ImportResult.Parsed, "expected parsed")
            checkEquals("sub-1", (result as ImportResult.Parsed).configs.single().subscriptionId)
        },
        case("previews never contain credentials") {
            val preview = "vless://super-secret-id@host:443?security=tls#n".asSafePreview()
            check(!preview.contains("super-secret-id"), "id leaked: $preview")
            check(preview.contains("••••"), "mask missing: $preview")
        },
        case("shadowsocks plugin parameter does not break parsing") {
            val body = java.util.Base64.getEncoder().encodeToString("aes-256-gcm:pw@d.example:8388".toByteArray())
            val config = (ShadowsocksParser.parse("ss://$body#D") as ParsedLine.Ok).config
            checkEquals("d.example", config.serverHost)
        },
        case("300 distinct configs import without parser failures") {
            val links = (0 until 300).joinToString("\n") { index ->
                "vless://id-$index@host-$index.example:443?security=tls#Node-$index"
            }
            val result = importer.import(links)
            check(result is ImportResult.Parsed, "expected all 300 to parse")
            checkEquals(300, (result as ImportResult.Parsed).configs.size)
            checkEquals(0, result.duplicates)
        },
    )
}
