package com.eternalvpn.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Socks5Http204VerifierTest {

    @Test
    fun `authenticated socks probe accepts a real 204`() = runTest {
        val server = FakeSocksServer(204)
        try {
            val result = Socks5Http204Verifier("http://example.test/204").verify(server.endpoint())
            assertTrue(result.isVerified)
            assertEquals(204, result.statusCode)
            assertTrue(server.request.startsWith("GET /204 HTTP/1.1"))
            assertNull(server.failure.get())
        } finally {
            server.close()
        }
    }

    @Test
    fun `non 204 response is not a verified connection`() = runTest {
        val server = FakeSocksServer(200)
        try {
            val result = Socks5Http204Verifier("http://example.test/200").verify(server.endpoint())
            assertFalse(result.isVerified)
            assertEquals(200, result.statusCode)
            assertEquals(ProbeFailure.INVALID_RESPONSE, result.failure)
            assertNull(server.failure.get())
        } finally {
            server.close()
        }
    }

    private class FakeSocksServer(private val status: Int) : AutoCloseable {
        private val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val failure = AtomicReference<Throwable?>(null)
        @Volatile var request: String = ""
        private val thread = Thread({
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 5_000
                    val input = DataInputStream(socket.getInputStream())
                    val output = DataOutputStream(socket.getOutputStream())

                    val greeting = readFully(input, 3)
                    check(greeting.contentEquals(byteArrayOf(5, 1, 2))) { "client offered no-auth" }
                    output.write(byteArrayOf(5, 2))
                    output.flush()

                    val authHeader = readFully(input, 2)
                    check(authHeader[0] == 1.toByte()) { "not username/password auth" }
                    val username = readFully(input, authHeader[1].toInt())
                    val passwordLength = readFully(input, 1)[0].toInt()
                    val password = readFully(input, passwordLength)
                    check(String(username) == "user") { "wrong username" }
                    check(String(password) == "p@ss") { "wrong password" }
                    output.write(byteArrayOf(1, 0))
                    output.flush()

                    val connect = readFully(input, 4)
                    check(connect[0] == 5.toByte() && connect[1] == 1.toByte()) { "not CONNECT" }
                    when (connect[3].toInt() and 0xff) {
                        1 -> readFully(input, 4)
                        4 -> readFully(input, 16)
                        3 -> {
                            val length = readFully(input, 1)[0].toInt()
                            readFully(input, length)
                        }
                        else -> error("unknown address type")
                    }
                    readFully(input, 2)
                    // Successful SOCKS CONNECT reply: IPv4 127.0.0.1, port 0.
                    output.write(byteArrayOf(5, 0, 0, 1, 127, 0, 0, 1, 0, 0))
                    output.flush()
                    request = readHeaders(input)
                    output.write(
                        "HTTP/1.1 $status Test\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            .toByteArray(),
                    )
                    output.flush()
                }
            } catch (error: Throwable) {
                failure.set(error)
            } finally {
                server.close()
            }
        }, "fake-socks-204").apply {
            isDaemon = true
            start()
        }

        fun endpoint() = LocalProxyConfig(
            port = server.localPort,
            username = "user",
            password = "p@ss",
        )

        override fun close() {
            server.close()
            thread.join(2_000)
        }
    }

    private companion object {
        fun readFully(input: DataInputStream, size: Int): ByteArray {
            val result = ByteArray(size)
            var offset = 0
            while (offset < size) {
                val count = input.read(result, offset, size - offset)
                check(count >= 0) { "unexpected EOF" }
                offset += count
            }
            return result
        }

        fun readHeaders(input: DataInputStream): String {
            val result = StringBuilder()
            while (result.length < 16 * 1024) {
                val next = input.read()
                check(next >= 0) { "unexpected EOF" }
                result.append(next.toChar())
                if (result.endsWith("\r\n\r\n")) return result.toString()
            }
            error("headers too large")
        }
    }
}
