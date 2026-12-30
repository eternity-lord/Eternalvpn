package com.eternalvpn.engine

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.IDN
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A small HTTP/1.1 probe which performs RFC 1929 authentication to the local
 * SOCKS5 inbound before issuing a real request. It follows no redirects and
 * accepts only HTTP 204 as a verified connection.
 */
class Socks5Http204Verifier @JvmOverloads constructor(
    private val url: String = DEFAULT_VERIFY_URL,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 10_000,
) : ConnectionVerifier {
    init {
        require(connectTimeoutMs > 0 && readTimeoutMs > 0) { "Probe timeouts must be positive" }
    }

    override suspend fun verify(endpoint: LocalProxyConfig): ProbeResult =
        withContext(Dispatchers.IO) {
            val started = System.nanoTime()
            try {
                probe(endpoint, started)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: SocketTimeoutException) {
                ProbeResult.failed(ProbeFailure.TIMEOUT)
            } catch (_: ConnectException) {
                ProbeResult.failed(ProbeFailure.CONNECTION_REFUSED)
            } catch (_: IOException) {
                ProbeResult.failed(ProbeFailure.NETWORK_UNAVAILABLE)
            } catch (_: IllegalArgumentException) {
                ProbeResult.failed(ProbeFailure.INVALID_RESPONSE)
            } catch (_: Exception) {
                ProbeResult.failed(ProbeFailure.VERIFY_ERROR)
            }
        }

    private fun probe(endpoint: LocalProxyConfig, started: Long): ProbeResult {
        val target = Target.parse(url)
        Socket().use { socket ->
            socket.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMs)
            socket.soTimeout = readTimeoutMs
            val input = DataInputStream(socket.getInputStream())
            val output = DataOutputStream(socket.getOutputStream())
            socksConnect(input, output, endpoint, target)

            val httpSocket = if (target.secure) {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val tls = factory.createSocket(
                    socket,
                    target.host,
                    target.port,
                    true,
                ) as SSLSocket
                tls.useClientMode = true
                tls.soTimeout = readTimeoutMs
                val parameters = tls.sslParameters
                parameters.endpointIdentificationAlgorithm = "HTTPS"
                tls.sslParameters = parameters
                tls.startHandshake()
                tls
            } else {
                socket
            }

            val request = buildString {
                append("GET ").append(target.path).append(" HTTP/1.1\r\n")
                append("Host: ").append(target.authority).append("\r\n")
                append("User-Agent: EternalVPN/1.0\r\n")
                append("Accept: */*\r\n")
                append("Connection: close\r\n\r\n")
            }
            httpSocket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
            httpSocket.getOutputStream().flush()
            val status = readStatus(DataInputStream(httpSocket.getInputStream()))
            val latency = ((System.nanoTime() - started) / 1_000_000).coerceAtLeast(0)
            return if (status == 204) {
                ProbeResult.verified(latency)
            } else {
                ProbeResult(
                    statusCode = status,
                    latencyMs = latency,
                    failure = ProbeFailure.INVALID_RESPONSE,
                )
            }
        }
    }

    private fun socksConnect(
        input: DataInputStream,
        output: DataOutputStream,
        endpoint: LocalProxyConfig,
        target: Target,
    ) {
        // Offer username/password only. A no-auth fallback would violate the
        // loopback authentication requirement.
        output.write(byteArrayOf(5, 1, 2))
        output.flush()
        val method = readExact(input, 2)
        if (method[0] != 5.toByte() || method[1] != 2.toByte()) {
            throw IOException("SOCKS authentication was rejected")
        }

        val username = endpoint.username.toByteArray(Charsets.UTF_8)
        val password = endpoint.password.toByteArray(Charsets.UTF_8)
        require(username.size in 1..255 && password.size in 1..255) {
            "SOCKS credentials must fit in one byte length field"
        }
        output.writeByte(1)
        output.writeByte(username.size)
        output.write(username)
        output.writeByte(password.size)
        output.write(password)
        output.flush()
        val auth = readExact(input, 2)
        if (auth[0] != 1.toByte() || auth[1] != 0.toByte()) {
            throw IOException("SOCKS credentials were rejected")
        }

        val address = socksAddress(target.host)
        output.writeByte(5)
        output.writeByte(1) // CONNECT
        output.writeByte(0)
        output.write(address.first.toInt())
        output.write(address.second)
        output.writeShort(target.port)
        output.flush()

        val reply = readExact(input, 4)
        if (reply[0] != 5.toByte() || reply[1] != 0.toByte()) {
            throw IOException("SOCKS CONNECT failed")
        }
        when (reply[3].toInt() and 0xff) {
            1 -> readExact(input, 4)
            4 -> readExact(input, 16)
            3 -> {
                val length = readExact(input, 1)[0].toInt() and 0xff
                readExact(input, length)
            }
            else -> throw IOException("Invalid SOCKS address")
        }
        readExact(input, 2) // bound port
    }

    private fun readStatus(input: DataInputStream): Int {
        val header = ByteArrayOutputStream()
        var matched = 0
        val terminator = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
        while (matched < terminator.size) {
            val next = input.read()
            if (next < 0) throw EOFException("HTTP response ended before headers")
            header.write(next)
            if (header.size() > MAX_HEADER_BYTES) throw IOException("HTTP response headers are too large")
            matched = when {
                next == terminator[matched].toInt() and 0xff -> matched + 1
                matched > 0 && next == terminator[0].toInt() and 0xff -> 1
                else -> 0
            }
        }
        if (matched < terminator.size) throw IOException("Incomplete HTTP response headers")
        val statusLine = header.toString(Charsets.ISO_8859_1.name()).lineSequence().first()
        val parts = statusLine.split(' ')
        if (parts.size < 2 || !parts[0].startsWith("HTTP/")) {
            throw IOException("Invalid HTTP status line")
        }
        return parts[1].toIntOrNull() ?: throw IOException("Invalid HTTP status code")
    }

    private fun socksAddress(host: String): Pair<Byte, ByteArray> {
        ipv4Bytes(host)?.let { return 1.toByte() to it }
        if (host.contains(':')) {
            require(host.matches(Regex("[0-9A-Fa-f:.]+"))) { "Invalid IPv6 literal" }
            return 4.toByte() to InetAddress.getByName(host).address
        }
        val domain = IDN.toASCII(host).toByteArray(Charsets.US_ASCII)
        require(domain.isNotEmpty() && domain.size <= 255) { "Invalid destination domain" }
        return 3.toByte() to byteArrayOf(domain.size.toByte()) + domain
    }

    private data class Target(
        val host: String,
        val port: Int,
        val secure: Boolean,
        val path: String,
        val authority: String,
    ) {
        companion object {
            fun parse(value: String): Target {
                val uri = URI(value)
                require(uri.userInfo == null) { "Probe URLs must not contain user info" }
                val secure = when (uri.scheme?.lowercase()) {
                    "https" -> true
                    "http" -> false
                    else -> throw IllegalArgumentException("Probe URL must use HTTP or HTTPS")
                }
                val rawHost = uri.host ?: throw IllegalArgumentException("Probe URL has no host")
                val host = rawHost.removePrefix("[").removeSuffix("]")
                val port = when {
                    uri.port >= 0 -> uri.port
                    secure -> 443
                    else -> 80
                }
                require(port in 1..65535) { "Probe URL port is invalid" }
                val path = buildString {
                    append(if (uri.rawPath.isNullOrEmpty()) "/" else uri.rawPath)
                    uri.rawQuery?.let { append('?').append(it) }
                }
                val displayHost = if (host.contains(':')) "[$host]" else host
                val defaultPort = if (secure) 443 else 80
                val authority = if (port == defaultPort) displayHost else "$displayHost:$port"
                return Target(host, port, secure, path, authority)
            }
        }
    }

    private companion object {
        const val DEFAULT_VERIFY_URL = "https://www.google.com/generate_204"
        const val MAX_HEADER_BYTES = 16 * 1024
    }
}

private fun readExact(input: DataInputStream, size: Int): ByteArray {
    require(size >= 0) { "Negative read size" }
    val result = ByteArray(size)
    var offset = 0
    while (offset < size) {
        val count = input.read(result, offset, size - offset)
        if (count < 0) throw EOFException("Unexpected end of stream")
        offset += count
    }
    return result
}

private fun ipv4Bytes(host: String): ByteArray? {
    val parts = host.split('.')
    if (parts.size != 4) return null
    val values = parts.map { it.toIntOrNull() ?: return null }
    if (values.any { it !in 0..255 }) return null
    return values.map { it.toByte() }.toByteArray()
}
