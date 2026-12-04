/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    @Test
    fun firstConnectionAnnouncesTheListenPort() {
        assertEquals("N/A", AwsProtocol.FIRST_USER)
        assertEquals("ACS::${AwsProtocol.LISTEN_PORT}", AwsProtocol.FIRST_PASSWORD)
    }

    @Test
    fun answerHasTheDocumentedShape() {
        val answer = AwsProtocol.answer("state1".toCharArray(), "RESPONSE".toByteArray())
        assertEquals("CRV1::state1::RESPONSE", answer)
    }

    @Test
    fun serverMessagesFromTheFixtureFile() {
        val lines = javaClass.getResourceAsStream("/fixtures/server-messages.txt")!!
            .bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue(lines.isNotEmpty())
        for (line in lines) {
            val (expected, message) = line.split('\t', limit = 2)
            val parsed = Crv1Challenge.parse(message)
            when (expected) {
                "ok" -> {
                    assertNotNull(message, parsed)
                    assertEquals("s3cr3tstate", String(parsed!!.state))
                    assertTrue(String(parsed.url).startsWith("https://idp.example.com/sso"))
                }
                else -> assertNull(message, parsed)
            }
        }
    }

    @Test
    fun redactorHidesEverythingTheFixtureHolds() {
        val line = "AUTH_FAILED,CRV1:R:s3cr3tstate:b'Ti9B':https://idp.example.com/sso/start?token=abc"
        val clean = LogRedactor.redact(line)
        assertFalse(clean.contains("s3cr3tstate"))
        assertFalse(clean.contains("idp.example.com"))
        assertFalse(clean.contains("token=abc"))
        assertEquals("CRV1::<hidden>", LogRedactor.redact("CRV1::state::SAMLDATA"))
    }

    @Test
    fun describeNamesTheValuesInUse() {
        val line = AwsProtocol.describe()
        assertTrue(line.contains("${AwsProtocol.LISTEN_PORT}"))
        assertTrue(line.contains("CRV1"))
    }
}
