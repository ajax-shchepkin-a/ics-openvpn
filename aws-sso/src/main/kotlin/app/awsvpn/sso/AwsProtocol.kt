/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

/**
 * Everything the client must know about the AWS Client VPN sign-in, in one place.
 *
 * Flow: the first connection uses [FIRST_USER] and [FIRST_PASSWORD]. The server refuses it with a
 * `CRV1` challenge that holds a session id (state) and the address of the SSO page. After the
 * sign-in, the identity provider posts a SAML response to the port from [FIRST_PASSWORD], and the
 * second connection sends [answer] as its password.
 */
object AwsProtocol {
    /** Port that the identity provider posts the SAML response to. It is announced in [FIRST_PASSWORD]. */
    const val LISTEN_PORT = 35001

    /** User name of the first connection. */
    const val FIRST_USER = "N/A"

    /** Password of the first connection: tells the server which port receives the response. */
    const val FIRST_PASSWORD = "ACS::$LISTEN_PORT"

    /** How long the client waits for the browser sign-in. */
    const val SIGN_IN_TIMEOUT_MILLIS = 3 * 60 * 1000L

    /** Random bytes put before the endpoint name so that DNS returns a fresh server address. */
    const val DNS_PREFIX_BYTES = 12

    /** Start of a challenge in a server message. */
    const val CHALLENGE_MARKER = "CRV1:"

    /** Start of the answer (the password of the second connection). */
    const val ANSWER_PREFIX = "CRV1::"

    /** Password of the second connection: `CRV1::<state>::<SAML response>`. */
    fun answer(state: CharArray, response: ByteArray): String {
        val sb = StringBuilder(ANSWER_PREFIX.length + state.size + 2 + response.size)
        sb.append(ANSWER_PREFIX).append(state).append("::").append(String(response, Charsets.ISO_8859_1))
        return sb.toString()
    }

    /** One line for the shared log: the protocol values this build uses. It holds no secrets. */
    fun describe(): String =
        "Sign-in protocol: SAML over CRV1, response port $LISTEN_PORT, timeout ${SIGN_IN_TIMEOUT_MILLIS / 1000} s, " +
            "DNS prefix $DNS_PREFIX_BYTES bytes"
}
