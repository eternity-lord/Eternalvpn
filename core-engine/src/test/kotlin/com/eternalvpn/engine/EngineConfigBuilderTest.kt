package com.eternalvpn.engine

import com.eternalvpn.parser.IdCredential
import com.eternalvpn.parser.PasswordCredential
import com.eternalvpn.parser.Protocol
import com.eternalvpn.parser.Security
import com.eternalvpn.parser.ShadowsocksCredential
import com.eternalvpn.parser.StreamSettings
import com.eternalvpn.parser.Transport
import com.eternalvpn.parser.VpnConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineConfigBuilderTest {

    @Test
    fun `xray document binds authenticated socks only to loopback`() {
        val config = config(
            vpn = vpn(
                transport = Transport.XHTTP,
                security = Security.REALITY,
                path = "/tunnel",
                host = "cdn.example",
                publicKey = "public-key",
                shortId = "0123456789abcdef",
                flow = "xtls-rprx-vision",
            ),
        )

        val document = XrayConfigBuilder.document(config)
        val inbound = (document.getValue("inbounds") as List<*>).single() as Map<*, *>
        assertEquals("127.0.0.1", inbound["listen"])
        val settings = inbound["settings"] as Map<*, *>
        assertEquals("password", settings["auth"])
        assertEquals("127.0.0.1", settings["ip"])
        assertEquals("local-user", ((settings["users"] as List<*>).single() as Map<*, *>)["user"])

        val outbound = (document["outbounds"] as List<*>).single() as Map<*, *>
        assertEquals("vless", outbound["protocol"])
        val stream = outbound["streamSettings"] as Map<*, *>
        assertEquals("xhttp", stream["network"])
        val reality = stream["realitySettings"] as Map<*, *>
        assertEquals("public-key", reality["publicKey"])
        assertEquals("0123456789abcdef", reality["shortId"])
        assertFalse(reality.containsKey("allowInsecure"))
        assertEquals("/tunnel", (stream["xhttpSettings"] as Map<*, *>)["path"])
    }

    @Test
    fun `tls is verified and transport settings match the imported link`() {
        val config = config(
            vpn = vpn(
                transport = Transport.WS,
                security = Security.TLS,
                path = "/socket",
                host = "cdn.example",
                alpn = "h2,http/1.1",
                fingerprint = "chrome",
            ),
        )
        val document = XrayConfigBuilder.document(config)
        val outbound = (document["outbounds"] as List<*>).single() as Map<*, *>
        val stream = outbound["streamSettings"] as Map<*, *>
        assertEquals("ws", stream["network"])
        val tls = stream["tlsSettings"] as Map<*, *>
        assertEquals(false, tls["allowInsecure"])
        assertEquals(listOf("h2", "http/1.1"), tls["alpn"])
        assertEquals("chrome", tls["fingerprint"])
        assertEquals("/socket", (stream["wsSettings"] as Map<*, *>)["path"])
        assertTrue(XrayConfigBuilder.build(config).contains("\"allowInsecure\":false"))
    }

    @Test
    fun `all supported protocols produce their native outbound settings`() {
        val configs = listOf(
            vpn(protocol = Protocol.VLESS),
            vpn(protocol = Protocol.VMESS),
            vpn(protocol = Protocol.TROJAN),
            vpn(protocol = Protocol.SHADOWSOCKS),
        )
        val documents = configs.map { XrayConfigBuilder.document(config(vpn = it)) }
        assertEquals(
            listOf("vless", "vmess", "trojan", "shadowsocks"),
            documents.map { ((it["outbounds"] as List<*>).single() as Map<*, *>)["protocol"] },
        )
        val shadowsocks = ((documents.last()["outbounds"] as List<*>).single() as Map<*, *>)["settings"] as Map<*, *>
        assertEquals("aes-256-gcm", shadowsocks["method"])
        assertEquals("server-secret", shadowsocks["password"])
    }

    @Test
    fun `hev document uses the same authenticated loopback endpoint`() {
        val yaml = HevConfigBuilder.build(config())
        assertTrue(yaml.contains("address: 127.0.0.1"))
        assertTrue(yaml.contains("port: 10808"))
        assertTrue(yaml.contains("username: 'local-user'"))
        assertTrue(yaml.contains("password: 'local''password'"))
        assertTrue(yaml.contains("udp: 'tcp'"))
        assertFalse(yaml.contains("0.0.0.0"))
    }

    @Test
    fun `unsafe local binding and credentials are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LocalProxyConfig(host = "0.0.0.0", password = "secret")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LocalProxyConfig(password = "line\nbreak")
        }
        assertThrows(IllegalArgumentException::class.java) {
            config(dnsServers = listOf("dns.example")).validate()
        }
    }

    @Test
    fun `safe strings never contain proxy or server credentials`() {
        val config = config()
        assertFalse(config.toString().contains("server-secret"))
        assertFalse(config.toString().contains("local'password"))
        assertFalse(config.local.toString().contains("local'password"))
        assertFalse(config.vpn.toString().contains("server-secret"))
        assertFalse(config.vpn.toString().contains("server-id"))
    }

    private fun config(
        vpn: VpnConfig = vpn(),
        dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8"),
    ) = EngineConfig(
        vpn = vpn,
        local = LocalProxyConfig(port = 10808, username = "local-user", password = "local'password"),
        dnsServers = dnsServers,
    )

    private fun vpn(
        protocol: Protocol = Protocol.VLESS,
        transport: Transport = Transport.TCP,
        security: Security = Security.TLS,
        path: String? = null,
        host: String? = null,
        publicKey: String? = null,
        shortId: String? = null,
        flow: String? = null,
        alpn: String? = null,
        fingerprint: String? = null,
    ): VpnConfig {
        val credential = when (protocol) {
            Protocol.VLESS, Protocol.VMESS -> IdCredential("server-id")
            Protocol.TROJAN -> PasswordCredential("server-secret")
            Protocol.SHADOWSOCKS -> ShadowsocksCredential("aes-256-gcm", "server-secret")
        }
        return VpnConfig(
            fingerprint = "fingerprint-${protocol.name}",
            name = "Test server",
            protocol = protocol,
            serverHost = "server.example",
            serverPort = 443,
            credential = credential,
            stream = StreamSettings(
                transport = transport,
                security = if (protocol == Protocol.SHADOWSOCKS) Security.NONE else security,
                path = path,
                host = host,
                sni = if (security == Security.NONE) null else "server.example",
                alpn = alpn,
                fingerprint = fingerprint,
                publicKey = publicKey,
                shortId = shortId,
                flow = flow,
            ),
        )
    }
}
