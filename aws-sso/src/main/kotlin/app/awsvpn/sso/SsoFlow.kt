/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

/** Receives the SAML response that the identity provider posts after the sign-in. */
interface ResponseReceiver {
    /** Start listening. Throws [java.io.IOException] when the port is not available. */
    fun open()

    /** Wait for the response. Returns null on timeout or after [close]. */
    fun awaitResponse(): ByteArray?

    fun close()
}

/** Shows the SSO page to the user. */
interface BrowserOpener {
    /** Returns false when the page could not be shown (the reason is reported through [FlowLog]). */
    fun open(url: String): Boolean

    /** Called when the sign-in has ended, successfully or not (for example to remove a notification). */
    fun close()
}

/** Messages for the log of the app. They never contain secrets. */
interface FlowLog {
    fun info(message: String)
    fun error(message: String)
}

/**
 * One sign-in between the first and the second connection. The steps are: listen, show the SSO
 * page, wait for the SAML response, build the password. All secrets are overwritten when the flow
 * ends. The class has no Android dependencies; the platform parts come in through the interfaces.
 */
class SsoFlow(
    private val receiver: ResponseReceiver,
    private val browser: BrowserOpener,
    private val log: FlowLog,
) {
    /**
     * Open the listener. Do this before the page is shown so that the response cannot arrive early.
     * Returns false when the port is not available.
     */
    fun begin(): Boolean = try {
        receiver.open()
        true
    } catch (e: java.io.IOException) {
        log.error("Could not open port ${AwsProtocol.LISTEN_PORT}. Close other sign-in apps and try again.")
        false
    }

    /**
     * Show the page and wait for the sign-in. Blocks up to the receiver timeout. Returns the
     * password for the second connection, or null when the sign-in did not complete. Wipes the
     * challenge in every case.
     */
    fun awaitPassword(challenge: Crv1Challenge): String? {
        try {
            if (!browser.open(String(challenge.url))) return null
            log.info("Browser opened. Waiting for sign-in (up to ${AwsProtocol.SIGN_IN_TIMEOUT_MILLIS / 60_000} minutes).")
            val response = receiver.awaitResponse()
            if (response == null) {
                log.info("Sign-in not completed: timed out or cancelled.")
                return null
            }
            try {
                log.info("SSO response received, size: ${response.size} bytes")
                val password = AwsProtocol.answer(challenge.state, response)
                log.info("Password length for the connection: ${password.length} bytes")
                return password
            } finally {
                response.fill(0)
            }
        } catch (e: Exception) {
            log.error("Sign-in error: ${e.javaClass.simpleName}")
            return null
        } finally {
            receiver.close()
            browser.close()
            challenge.wipe()
        }
    }

    /** Stop waiting (the user pressed Disconnect). */
    fun cancel() = receiver.close()
}
