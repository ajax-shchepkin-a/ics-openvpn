/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Receives the SAML response that the identity provider posts to http://127.0.0.1:35001 after
 * the user signs in. It listens only on the loopback address and takes exactly one response.
 *
 * The response is a short-lived credential. It is returned as a byte array (not a String) so
 * the caller can overwrite it after use, and it is never logged.
 */
class SamlListener(
    private val port: Int = AwsProtocol.LISTEN_PORT,
    private val timeoutMillis: Long = AwsProtocol.SIGN_IN_TIMEOUT_MILLIS,
) : ResponseReceiver {
    @Volatile private var server: ServerSocket? = null

    /** Open the port. Call before the browser is started, so the response cannot be missed. */
    @Throws(IOException::class)
    override fun open() {
        // Loopback only: nothing from the network can connect.
        server = ServerSocket(port, 4, InetAddress.getByName("127.0.0.1")).apply {
            reuseAddress = true
        }
    }

    /**
     * Wait for the response. Returns the decoded SAMLResponse value, or null on timeout or when
     * [close] is called. Blocks, so call it on a background thread.
     */
    override fun awaitResponse(): ByteArray? {
        val deadline = System.currentTimeMillis() + timeoutMillis
        val srv = server ?: return null
        while (System.currentTimeMillis() < deadline) {
            val socket = try {
                srv.soTimeout = 1000
                srv.accept()
            } catch (e: SocketTimeoutException) {
                continue
            } catch (e: IOException) {
                return null // closed
            }
            socket.use {
                val value = handle(it)
                if (value != null) return value
            }
        }
        return null
    }

    /** Stop listening. Safe to call more than once. */
    override fun close() {
        try {
            server?.close()
        } catch (_: IOException) {
        }
        server = null
    }

    /** Handle one HTTP request. Returns the SAMLResponse bytes for a valid POST, else null. */
    private fun handle(socket: Socket): ByteArray? {
        socket.soTimeout = 5000
        // One request may take 10 seconds in total, so a slow sender cannot hold up the real response.
        val deadline = System.nanoTime() + REQUEST_DEADLINE_NANOS
        try {
            val input = socket.getInputStream()
            val head = readHead(input, deadline) ?: return reply(socket, 400, "Bad request.")
            val lines = head.split("\r\n")
            val method = lines[0].substringBefore(' ')
            val host = lines.drop(1).firstOrNull { it.startsWith("Host:", ignoreCase = true) }
                ?.substringAfter(':')?.trim()
            // Protection against DNS rebinding: only our own address is accepted.
            if (host != "127.0.0.1:$port" && host != "localhost:$port") {
                return reply(socket, 400, "Bad request.")
            }
            if (method != "POST") return reply(socket, 200, "Ready. Waiting for sign-in.")
            val length = lines.drop(1)
                .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(':')?.trim()?.toIntOrNull()
            if (length == null || length <= 0 || length > MAX_BODY) {
                return reply(socket, 400, "Bad request.")
            }
            val body = readExactly(input, length, deadline) ?: return reply(socket, 400, "Bad request.")
            val value = extractField(body, "SAMLResponse")
            body.fill(0)
            if (value == null || value.isEmpty()) {
                return reply(socket, 400, "Sign-in response not found.")
            }
            reply(socket, 200, "Signed in. You can close this tab and return to the app.")
            return value
        } catch (e: IOException) {
            return null
        }
    }

    /** Read the request line and headers (up to the empty line). */
    private fun readHead(input: InputStream, deadline: Long): String? {
        val out = ByteArrayOutputStream()
        var matched = 0
        while (out.size() < MAX_HEAD) {
            if (System.nanoTime() > deadline) return null
            val b = input.read()
            if (b < 0) return null
            out.write(b)
            matched = if (b == "\r\n\r\n"[matched].code) matched + 1 else if (b == '\r'.code) 1 else 0
            if (matched == 4) return out.toString(Charsets.ISO_8859_1.name()).dropLast(4)
        }
        return null
    }

    private fun readExactly(input: InputStream, length: Int, deadline: Long): ByteArray? {
        val data = ByteArray(length)
        var read = 0
        while (read < length) {
            if (System.nanoTime() > deadline) return null
            val n = input.read(data, read, length - read)
            if (n < 0) return null
            read += n
        }
        return data
    }

    private fun reply(socket: Socket, status: Int, text: String): ByteArray? {
        val body = "<!doctype html><meta charset=\"utf-8\"><p>$text</p>".toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 $status ${if (status == 200) "OK" else "Bad Request"}\r\n" +
            "Content-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        try {
            socket.getOutputStream().apply {
                write(head.toByteArray(Charsets.ISO_8859_1))
                write(body)
                flush()
            }
        } catch (_: IOException) {
        }
        return null
    }

    companion object {

        private const val REQUEST_DEADLINE_NANOS = 10_000_000_000L

        private const val MAX_HEAD = 16 * 1024
        private const val MAX_BODY = 256 * 1024

        /** Find `name=value` in a form body and decode the value (percent and '+'). */
        internal fun extractField(body: ByteArray, name: String): ByteArray? {
            val key = "$name=".toByteArray(Charsets.ISO_8859_1)
            var i = 0
            while (i < body.size) {
                val atStart = i == 0 || body[i - 1] == '&'.code.toByte()
                if (atStart && startsWith(body, i, key)) {
                    var end = i + key.size
                    while (end < body.size && body[end] != '&'.code.toByte()) end++
                    return decode(body, i + key.size, end)
                }
                while (i < body.size && body[i] != '&'.code.toByte()) i++
                i++
            }
            return null
        }

        private fun startsWith(data: ByteArray, at: Int, prefix: ByteArray): Boolean {
            if (at + prefix.size > data.size) return false
            for (k in prefix.indices) if (data[at + k] != prefix[k]) return false
            return true
        }

        private fun decode(data: ByteArray, from: Int, to: Int): ByteArray {
            val out = ByteArrayOutputStream(to - from)
            var i = from
            while (i < to) {
                val c = data[i].toInt()
                if (c == '%'.code && i + 2 < to) {
                    val hi = Character.digit(data[i + 1].toInt(), 16)
                    val lo = Character.digit(data[i + 2].toInt(), 16)
                    if (hi >= 0 && lo >= 0) {
                        out.write(hi * 16 + lo)
                        i += 3
                        continue
                    }
                }
                out.write(if (c == '+'.code) ' '.code else c)
                i++
            }
            return out.toByteArray()
        }
    }
}
