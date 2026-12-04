/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SsoFlowTest {
    private class Receiver(var open: Boolean = true, var response: ByteArray? = null, var fail: Exception? = null) : ResponseReceiver {
        var closed = 0
        override fun open() { if (!open) throw IOException("port in use") }
        override fun awaitResponse(): ByteArray? { fail?.let { throw it }; return response }
        override fun close() { closed++ }
    }

    private class Browser(val works: Boolean = true) : BrowserOpener {
        var openedUrl: String? = null
        var closed = 0
        override fun open(url: String): Boolean { openedUrl = url; return works }
        override fun close() { closed++ }
    }

    private class Log : FlowLog {
        val lines = mutableListOf<String>()
        override fun info(message: String) { lines += message }
        override fun error(message: String) { lines += message }
    }

    private fun challenge() = Crv1Challenge.parse("AUTH_FAILED,CRV1:R:the-state:b'x':https://idp.example.com/sso")!!

    @Test
    fun signInReturnsThePasswordAndLogsNoSecrets() {
        val receiver = Receiver(response = "SAMLDATA".toByteArray())
        val browser = Browser()
        val log = Log()
        val flow = SsoFlow(receiver, browser, log)
        assertTrue(flow.begin())
        val c = challenge()
        assertEquals("CRV1::the-state::SAMLDATA", flow.awaitPassword(c))
        assertEquals("https://idp.example.com/sso", browser.openedUrl)
        assertEquals(1, browser.closed)
        assertEquals(1, receiver.closed)
        assertEquals(0, c.state.size) // wiped
        assertTrue(log.lines.none { it.contains("SAMLDATA") || it.contains("the-state") || it.contains("idp.example.com") })
    }

    @Test
    fun busyPortStopsTheFlow() {
        val log = Log()
        assertFalse(SsoFlow(Receiver(open = false), Browser(), log).begin())
        assertTrue(log.lines.single().contains("35001"))
    }

    @Test
    fun browserThatCannotOpenGivesNoPassword() {
        val receiver = Receiver(response = "X".toByteArray())
        assertNull(SsoFlow(receiver, Browser(works = false), Log()).awaitPassword(challenge()))
        assertEquals(1, receiver.closed)
    }

    @Test
    fun timeoutGivesNoPassword() {
        val log = Log()
        assertNull(SsoFlow(Receiver(response = null), Browser(), log).awaitPassword(challenge()))
        assertTrue(log.lines.any { it.contains("not completed") })
    }

    @Test
    fun unexpectedErrorGivesNoPasswordAndCleansUp() {
        val receiver = Receiver(fail = IllegalStateException("boom"))
        val browser = Browser()
        val c = challenge()
        assertNull(SsoFlow(receiver, browser, Log()).awaitPassword(c))
        assertEquals(1, browser.closed)
        assertEquals(0, c.state.size)
    }
}
