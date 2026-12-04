/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.Inet6Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class Crv1ChallengeTest {
    private val line = "AUTH_FAILED,CRV1:R:abc123state:b'Ti9B':https://idp.example.com/sso?x=1&y=a:b"

    @Test
    fun parsesStateAndUrl() {
        val c = Crv1Challenge.parse(line)!!
        assertEquals("abc123state", String(c.state))
        assertEquals("https://idp.example.com/sso?x=1&y=a:b", String(c.url))
    }

    @Test
    fun ignoresQuotesAroundTheLine() {
        val c = Crv1Challenge.parse("Verification Failed: 'Auth' ['CRV1:R:s1:dXNlcg==:https://h/p']")!!
        assertEquals("s1", String(c.state))
        assertEquals("https://h/p", String(c.url))
    }

    @Test
    fun rejectsLinesWithoutChallenge() {
        assertNull(Crv1Challenge.parse("AUTH_FAILED"))
        assertNull(Crv1Challenge.parse("CRV1:R:state:b'x':http://insecure"))
        assertNull(Crv1Challenge.parse("CRV1:R::b'x':https://h"))
    }

    @Test
    fun wipeClearsSecretsAndToStringHidesThem() {
        val c = Crv1Challenge.parse(line)!!
        val state = c.state
        assertFalse(c.toString().contains("abc123state"))
        c.wipe()
        assertTrue(state.all { it == '\u0000' })
        assertEquals(0, c.state.size)
    }
}

class OvpnImporterTest {
    private val sample = """
        client
        dev tun
        proto udp
        remote cvpn-endpoint-0000.prod.clientvpn.eu-west-1.amazonaws.com 443
        remote-random-hostname
        auth-user-pass
        auth-federate
        auth-retry interact
        cipher AES-256-GCM
        verify-x509-name vpn-server.example.com name
        <ca>
        -----BEGIN CERTIFICATE-----
        remote this-line-inside-block-stays
        -----END CERTIFICATE-----
        </ca>
    """.trimIndent()

    @Test
    fun readsServerAndOptions() {
        val p = OvpnImporter.parse(sample)
        assertEquals("cvpn-endpoint-0000.prod.clientvpn.eu-west-1.amazonaws.com", p.host)
        assertEquals(443, p.port)
        assertEquals("udp", p.proto)
        assertEquals("vpn-server.example.com", p.verifyX509Name)
        assertEquals("AES-256-GCM", p.cipher)
    }

    @Test
    fun removesOurOptionsButKeepsTheCertificateBlock() {
        val cfg = OvpnImporter.parse(sample).config
        for (word in listOf("remote-random-hostname", "auth-user-pass", "auth-federate", "auth-retry")) {
            assertFalse(word, cfg.lines().any { it.trim().startsWith(word) })
        }
        assertFalse(cfg.lines().any { it.trim().startsWith("remote ") && !it.contains("inside-block") })
        assertTrue(cfg.contains("remote this-line-inside-block-stays"))
        assertTrue(cfg.contains("<ca>") && cfg.contains("</ca>"))
    }

    @Test
    fun rejectsProfilesWithoutServerOrCa() {
        try {
            OvpnImporter.parse("client\n<ca>\nx\n</ca>\n")
            fail()
        } catch (e: ProfileException) {
            assertTrue(e.message!!.contains("server address"))
        }
        try {
            OvpnImporter.parse("client\nremote h 443\n")
            fail()
        } catch (e: ProfileException) {
            assertTrue(e.message!!.contains("CA certificate"))
        }
    }
}

class ServerResolverTest {
    @Test
    fun prefixIs24HexCharsAndDiffers() {
        val a = ServerResolver.randomPrefix()
        assertTrue(a.matches(Regex("[0-9a-f]{24}")))
        assertFalse(a == ServerResolver.randomPrefix())
    }

    @Test
    fun usesPrefixAndReturnsFirstIpv4() {
        var asked = ""
        val ip = ServerResolver.resolve("h.example.com", "p1") {
            asked = it
            listOf(InetAddress.getByName("2001:db8::1"), InetAddress.getByName("192.0.2.7"))
        }
        assertEquals("p1.h.example.com", asked)
        assertEquals("192.0.2.7", ip)
    }

    @Test
    fun explainsWhenThereIsNoIpv4() {
        try {
            ServerResolver.resolve("h", "p") { listOf(Inet6Address.getByName("2001:db8::1")) }
            fail()
        } catch (e: ProfileException) {
            assertTrue(e.message!!.contains("IPv4"))
        }
    }
}

class SamlListenerTest {
    private fun freePort() = ServerSocket(0).use { it.localPort }

    private fun post(port: Int, host: String, body: ByteArray) {
        Socket("127.0.0.1", port).use { s ->
            val head = "POST / HTTP/1.1\r\nHost: $host\r\nContent-Type: application/x-www-form-urlencoded\r\n" +
                "Content-Length: ${body.size}\r\n\r\n"
            s.getOutputStream().apply { write(head.toByteArray()); write(body); flush() }
            try {
                s.getInputStream().readBytes() // wait for the answer
            } catch (e: java.net.SocketException) {
                // A rejected request is closed without reading its body, so a reset is fine.
            }
        }
    }

    @Test
    fun receivesLongResponseAndDecodesIt() {
        val port = freePort()
        val listener = SamlListener(port, 10_000)
        listener.open()
        val pool = Executors.newSingleThreadExecutor()
        val result = pool.submit<ByteArray?> { listener.awaitResponse() }
        // ~21 KB like the real response: base64 with '+', '/', '=' sent percent-encoded.
        val raw = ("PHNhbWw+" + "QUJDRA/=".repeat(2900)).toByteArray()
        val encoded = "RelayState=x&SAMLResponse=" +
            String(raw).replace("+", "%2B").replace("/", "%2F").replace("=", "%3D")
        assertTrue(encoded.length > 20_000)
        post(port, "127.0.0.1:$port", encoded.toByteArray())
        val got = result.get(5, TimeUnit.SECONDS)
        assertNotNull(got)
        assertArrayEquals(raw, got)
        listener.close()
        pool.shutdownNow()
    }

    @Test
    fun ignoresRequestsWithForeignHostThenAcceptsRealOne() {
        val port = freePort()
        val listener = SamlListener(port, 10_000)
        listener.open()
        val pool = Executors.newSingleThreadExecutor()
        val result = pool.submit<ByteArray?> { listener.awaitResponse() }
        post(port, "evil.example.com:$port", "SAMLResponse=bad".toByteArray())
        post(port, "localhost:$port", "SAMLResponse=good".toByteArray())
        assertEquals("good", String(result.get(5, TimeUnit.SECONDS)!!))
        listener.close()
        pool.shutdownNow()
    }

    @Test
    fun returnsNullOnTimeout() {
        val port = freePort()
        val listener = SamlListener(port, 1200)
        listener.open()
        assertNull(listener.awaitResponse())
        listener.close()
    }

    @Test
    fun listensOnLoopbackOnly() {
        val port = freePort()
        val listener = SamlListener(port, 500)
        listener.open()
        val field = SamlListener::class.java.getDeclaredField("server").apply { isAccessible = true }
        val addr = (field.get(listener) as ServerSocket).inetAddress
        assertTrue(addr.isLoopbackAddress)
        listener.close()
    }
}
