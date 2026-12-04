/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

/**
 * SAML challenge sent by AWS Client VPN after the first connection:
 * `CRV1:R:<state>:<base64 user>:<https url>`.
 *
 * The state and the SSO address are short-lived secrets. They are kept in char arrays so that
 * [wipe] can overwrite them, and they never appear in [toString].
 */
class Crv1Challenge private constructor(
    private var stateChars: CharArray,
    private var urlChars: CharArray,
) {
    /** Session id for the second connection. Do not log. */
    val state: CharArray get() = stateChars

    /** Address of the SSO login page. Do not log. */
    val url: CharArray get() = urlChars

    /** Overwrite the secrets in memory. */
    fun wipe() {
        stateChars.fill('\u0000')
        urlChars.fill('\u0000')
        stateChars = CharArray(0)
        urlChars = CharArray(0)
    }

    override fun toString(): String = "Crv1Challenge(<hidden>)"

    companion object {
        /**
         * Find a challenge in a line from the core, for example
         * `AUTH_FAILED,CRV1:R:<state>:b'Ti9B':https://...`. The line is
         * `CRV1:<flags>:<state>:<base64 user>:<text>` where the text holds the address of the
         * SSO page. Extra flags (for example `R,E`) and extra text are accepted.
         * Returns null when the line holds no usable challenge.
         */
        fun parse(line: String): Crv1Challenge? {
            val start = line.indexOf(AwsProtocol.CHALLENGE_MARKER)
            if (start < 0) return null
            // The address contains ':' itself, so split into exactly four fields.
            val fields = line.substring(start + AwsProtocol.CHALLENGE_MARKER.length).split(':', limit = 4)
            if (fields.size < 4) return null
            val (flags, state, _, text) = fields
            if (!flags.split(',').contains("R") || state.isEmpty()) return null
            val urlStart = text.indexOf("https://")
            if (urlStart < 0) return null
            val url = text.substring(urlStart).trimEnd('\'', ']', '\r', '\n', ' ')
            if (url.length <= "https://".length) return null
            return Crv1Challenge(state.toCharArray(), url.toCharArray())
        }
    }
}
