package com.eternalvpn.engine

/** Builds hev-socks5-tunnel YAML for an already-created Android VpnService fd. */
object HevConfigBuilder {
    fun build(config: EngineConfig): String {
        config.validate()
        val local = config.local
        return buildString {
            append("tunnel:\n")
            append("  mtu: ").append(config.mtu).append('\n')
            append("  ipv4: ").append(config.tunIpv4).append('\n')
            append("  ipv6: ").append(yamlQuote(config.tunIpv6)).append('\n')
            append("  icmp: 'off'\n")
            append('\n')
            append("socks5:\n")
            append("  address: ").append(local.host).append('\n')
            append("  port: ").append(local.port).append('\n')
            append("  domain-address-type: unspec\n")
            // UDP-over-TCP works with Xray's authenticated SOCKS inbound and avoids
            // exposing a second UDP listener on the device.
            append("  udp: 'tcp'\n")
            append("  username: ").append(yamlQuote(local.username)).append('\n')
            append("  password: ").append(yamlQuote(local.password)).append('\n')
            append('\n')
            append("misc:\n")
            append("  connect-timeout: 10000\n")
            append("  tcp-read-write-timeout: 300000\n")
            append("  udp-read-write-timeout: 60000\n")
            append("  log-file: null\n")
            append("  log-level: error\n")
        }
    }

    private fun yamlQuote(value: String): String = "'" + value.replace("'", "''") + "'"
}
