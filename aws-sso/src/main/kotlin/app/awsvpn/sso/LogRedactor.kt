/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

/**
 * Removes secrets from text before it reaches the log, the notification or the clipboard:
 * the session id and the SSO address of a CRV1 challenge, the CRV1 password, and any web address.
 */
object LogRedactor {
    private val CHALLENGE = Regex("CRV1:R:[^:\\s']+:")
    private val PASSWORD = Regex("CRV1::[^\\s'\"\\]]*")
    private val URL = Regex("https?://[^\\s'\"\\]]+")

    @JvmStatic
    fun redact(text: String): String {
        if (!text.contains("CRV1") && !text.contains("http")) return text
        return text
            .replace(PASSWORD, "CRV1::<hidden>")
            .replace(CHALLENGE, "CRV1:R:<hidden>:")
            .replace(URL, "<address hidden>")
    }
}
