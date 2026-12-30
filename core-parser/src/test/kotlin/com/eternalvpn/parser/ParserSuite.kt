package com.eternalvpn.parser

import com.eternalvpn.parser.support.case
import com.eternalvpn.parser.support.check
import com.eternalvpn.parser.support.checkEquals
import com.eternalvpn.parser.support.checkNear
import com.eternalvpn.parser.support.suite

/** Real share links, including the base64 VMess payload decoded inline. */
private const val VMESS_JSON =
    """{"v":"2","ps":"TEST VMess","add":"1.2.3.4","port":"443","id":"b831381d-6324-4d53-ad4f-8cda48b30811",""" +
        """"aid":"0","scy":"auto","net":"ws","type":"none","host":"cdn.example.com","path":"/ray","tls":"tls","sni":"cdn.example.com"}"""

fun vmessLink(): String =
    "vmess://" + java.util.Base64.getEncoder().encodeToString(VMESS_JSON.toByteArray(Charsets.UTF_8))

fun parserSuite(): com.eternalvpn.parser.support.Suite = suite(
    "core-parser",
    case("vless tcp + tls parses every field") {
        val link = "vless://11111111-2222-3333-4444-555555555555@example.com:443?security=tls&type=tcp&sni=example.com&fp=chrome#DE%20Frankfurt"
        val config = (VlessParser.parse(link) as ParsedLine.Ok).config
        checkEquals(Protocol.VLESS, config.protocol, "protocol")
        checkEquals("example.com", config.serverHost, "host")
        checkEquals(443, config.serverPort, "port")
        checkEquals("11111111-2222-3333-4444-555555555555", (config.credential as IdCredential).id, "id")
        checkEquals(Security.TLS, config.stream.security, "security")
        checkEquals(Transport.TCP, config.stream.transport, "transport")
        checkEquals("example.com", config.stream.sni, "sni")
        checkEquals("chrome", config.stream.fingerprint, "fingerprint")
        checkEquals("DE Frankfurt", config.name, "name")
        checkEquals("DE", config.countryCode, "country from remark")
    },
    case("vless ws + reality requires and keeps the public key") {
        val link = "vless://abc@9.9.9.9:8443?type=ws&security=reality&pbk=PUBKEY&sid=0123456789abcdef&path=%2Fws&host=h.example&serviceName=s&fp=firefox#RL"
        val config = (VlessParser.parse(link) as ParsedLine.Ok).config
        checkEquals(Security.REALITY, config.stream.security, "security")
        checkEquals("PUBKEY", config.stream.publicKey, "public key")
        checkEquals("0123456789abcdef", config.stream.shortId, "short id")
        checkEquals("/ws", config.stream.path, "path")
        checkEquals("h.example", config.stream.host, "host")
        checkEquals("s", config.stream.serviceName, "service name")
        checkEquals(Transport.WS, config.stream.transport, "transport")
    },
    case("vless reality without public key is rejected") {
        val link = "vless://abc@9.9.9.9:8443?security=reality#x"
        val result = VlessParser.parse(link)
        check(result is ParsedLine.Bad, "expected rejection")
        checkEquals(ParseReason.REALITY_PUBLIC_KEY_REQUIRED, (result as ParsedLine.Bad).reason)
    },
    case("vless missing id and bad port are rejected") {
        check(VlessParser.parse("vless://@host:443") is ParsedLine.Bad, "empty id")
        check(VlessParser.parse("vless://id@host:99999") is ParsedLine.Bad, "port out of range")
        check(VlessParser.parse("vless://id@:443") is ParsedLine.Bad, "missing host")
    },
    case("vmess base64 json parses and decodes remark") {
        val config = (VmessParser.parse(vmessLink()) as ParsedLine.Ok).config
        checkEquals(Protocol.VMESS, config.protocol)
        checkEquals("1.2.3.4", config.serverHost)
        checkEquals(443, config.serverPort)
        checkEquals("b831381d-6324-4d53-ad4f-8cda48b30811", (config.credential as IdCredential).id)
        checkEquals(Transport.WS, config.stream.transport)
        checkEquals("/ray", config.stream.path)
        checkEquals("cdn.example.com", config.stream.host)
        checkEquals("cdn.example.com", config.stream.sni)
        checkEquals(Security.TLS, config.stream.security)
    },
    case("vmess with numeric port and grpc parses") {
        val json = """{"ps":"g","add":"5.6.7.8","port":8443,"id":"id-1","net":"grpc","type":"none","tls":"","path":"","host":""}"""
        val link = "vmess://" + java.util.Base64.getEncoder().encodeToString(json.toByteArray())
        val config = (VmessParser.parse(link) as ParsedLine.Ok).config
        checkEquals(8443, config.serverPort)
        checkEquals(Transport.GRPC, config.stream.transport)
        checkEquals(Security.NONE, config.stream.security)
    },
    case("vmess invalid base64 and invalid json are rejected") {
        check(VmessParser.parse("vmess://!!!!") is ParsedLine.Bad, "bad base64")
        val badJson = "vmess://" + java.util.Base64.getEncoder().encodeToString("{not json".toByteArray())
        check(VmessParser.parse(badJson) is ParsedLine.Bad, "bad json")
    },
    case("trojan password with encoded characters parses") {
        val link = "trojan://p%40ss%3Aword@4.4.4.4:443?security=tls&type=ws&path=%2Ftrojan&host=t.example#TR%20Istanbul"
        val config = (TrojanParser.parse(link) as ParsedLine.Ok).config
        checkEquals(Protocol.TROJAN, config.protocol)
        checkEquals("p@ss:word", (config.credential as PasswordCredential).password)
        checkEquals("/trojan", config.stream.path)
        checkEquals(Transport.WS, config.stream.transport)
        checkEquals("TR Istanbul", config.name)
    },
    case("trojan defaults to tls when security is omitted") {
        val config = (TrojanParser.parse("trojan://pw@4.4.4.4:443#x") as ParsedLine.Ok).config
        checkEquals(Security.TLS, config.stream.security)
        checkEquals("4.4.4.4", config.stream.sni)
    },
    case("shadowsocks whole-body base64 parses") {
        val body = java.util.Base64.getEncoder().encodeToString("aes-256-gcm:secret@1.1.1.1:8388".toByteArray())
        val config = (ShadowsocksParser.parse("ss://$body#SS") as ParsedLine.Ok).config
        checkEquals(Protocol.SHADOWSOCKS, config.protocol)
        checkEquals("1.1.1.1", config.serverHost)
        checkEquals(8388, config.serverPort)
        val credential = config.credential as ShadowsocksCredential
        checkEquals("aes-256-gcm", credential.method)
        checkEquals("secret", credential.password)
    },
    case("shadowsocks SIP002 userinfo base64 parses") {
        val user = java.util.Base64.getEncoder().encodeToString("chacha20-ietf-poly1305:hunter2".toByteArray())
        val config = (ShadowsocksParser.parse("ss://$user@2.2.2.2:443#SIP") as ParsedLine.Ok).config
        checkEquals("2.2.2.2", config.serverHost)
        checkEquals("chacha20-ietf-poly1305", (config.credential as ShadowsocksCredential).method)
    },
    case("shadowsocks plain form and bad input") {
        val config = (ShadowsocksParser.parse("ss://aes-128-gcm:pw@3.3.3.3:8388#P") as ParsedLine.Ok).config
        checkEquals(8388, config.serverPort)
        check(ShadowsocksParser.parse("ss://nopassword@3.3.3.3:8388") is ParsedLine.Bad, "missing password")
        check(ShadowsocksParser.parse("ss://aes-256-gcm:pw@3.3.3.3:0") is ParsedLine.Bad, "bad port")
    },
    case("fingerprint is stable and separates differing credentials") {
        val a = Fingerprint.of(Protocol.VLESS, "Example.com", 443, Transport.TCP, IdCredential("id"))
        val b = Fingerprint.of(Protocol.VLESS, "example.com", 443, Transport.TCP, IdCredential("id"))
        val c = Fingerprint.of(Protocol.VLESS, "example.com", 443, Transport.WS, IdCredential("id"))
        val d = Fingerprint.of(Protocol.VLESS, "example.com", 443, Transport.TCP, IdCredential("other"))
        checkEquals(a, b, "host case must not matter")
        check(a != c, "transport must matter")
        check(a != d, "credential must matter")
        checkEquals(64, a.length, "sha-256 hex length")
    },
    case("share link round trip keeps the credential") {
        val link = "vless://11111111-2222-3333-4444-555555555555@example.com:443?type=ws&security=tls&path=%2Fray&host=h.example&sni=example.com#Node"
        val config = (VlessParser.parse(link) as ParsedLine.Ok).config
        val rebuilt = ShareLinkBuilder.build(config)
        val reparsed = (VlessParser.parse(rebuilt) as ParsedLine.Ok).config
        checkEquals(config.fingerprint, reparsed.fingerprint, "round trip fingerprint")
        checkEquals(config.credential.canonical, reparsed.credential.canonical, "round trip credential")
        checkEquals("/ray", reparsed.stream.path, "round trip path")
    },
    case("VMess null fields are valid JSON values") {
        val json = """{"ps":"nulls","add":"7.7.7.7","port":"443","id":"id","net":"tcp","type":"none","host":null,"path":null,"tls":""}"""
        val link = "vmess://" + java.util.Base64.getEncoder().encodeToString(json.toByteArray())
        val config = (VmessParser.parse(link) as ParsedLine.Ok).config
        checkEquals("7.7.7.7", config.serverHost)
        checkEquals(null, config.stream.host)
        checkEquals(null, config.stream.path)
    },
    case("opaque payloads and invalid userinfo never appear in previews") {
        val vmessPreview = vmessLink().asSafePreview()
        check(!vmessPreview.contains("b831381d"), "VMess payload leaked")
        val invalid = ConfigImporter().import("vless://super-secret-id@host:not-a-port#n")
        val issue = (invalid as ImportResult.Failed).issues.single()
        check(!issue.preview.contains("super-secret-id"), "userinfo leaked in preview")
        check(issue.extra?.contains("super-secret-id") != true, "userinfo leaked in detail")
        check("not a link".asSafePreview().contains("••••"), "raw invalid input was echoed")
    },
    case("links without user info are rejected without leaking authority") {
        val vless = ConfigImporter().import("vless://super-secret-id:443#n")
        val vlessIssue = (vless as ImportResult.Failed).issues.single()
        checkEquals(ParseReason.MALFORMED_URL, vlessIssue.reason)
        check(!vlessIssue.preview.contains("super-secret-id"), "VLESS authority leaked")
        val trojan = ConfigImporter().import("trojan://super-secret-password:443#n")
        val trojanIssue = (trojan as ImportResult.Failed).issues.single()
        checkEquals(ParseReason.MALFORMED_URL, trojanIssue.reason)
        check(!trojanIssue.preview.contains("super-secret-password"), "Trojan authority leaked")
    },
    case("VLESS flow survives parsing and share-link round trip") {
        val link = "vless://abc@9.9.9.9:8443?security=reality&pbk=PUBKEY&sid=0123456789abcdef&flow=xtls-rprx-vision#RL"
        val config = (VlessParser.parse(link) as ParsedLine.Ok).config
        checkEquals("xtls-rprx-vision", config.stream.flow)
        val rebuilt = ShareLinkBuilder.build(config)
        val reparsed = (VlessParser.parse(rebuilt) as ParsedLine.Ok).config
        checkEquals(config.stream.flow, reparsed.stream.flow)
    },
    case("credential string representations are masked") {
        check(!(IdCredential("secret-id").toString().contains("secret-id")), "id leaked")
        check(!(PasswordCredential("secret-password").toString().contains("secret-password")), "password leaked")
        check(!(ShadowsocksCredential("aes-256-gcm", "secret-password").toString().contains("secret-password")), "SS password leaked")
    },
    case("country flag emoji is read from the remark") {
        checkEquals("IR", CountryFromRemark.parse("\uD83C\uDDEE\uD83C\uDDF7 تهران"), "flag pair")
        checkEquals("DE", CountryFromRemark.parse("[DE] Frankfurt"), "bracket code")
        checkEquals(null, CountryFromRemark.parse("Frankfurt"), "no code")
    },
)
