/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

/**
 * Profile of an AWS Client VPN endpoint, cleaned for use with our own login.
 *
 * @property config the profile text without the lines that our code sets itself
 *   (remote, auth-user-pass, auth-federate and similar). It holds no secrets: only the
 *   public CA certificate and connection settings.
 */
data class ImportedProfile(
    val host: String,
    val port: Int,
    val proto: String,
    val verifyX509Name: String?,
    val cipher: String?,
    val config: String,
)

/** Reads an .ovpn file exported from AWS Client VPN. */
object OvpnImporter {
    /** Options that the app sets itself (server address, credentials), so the file's values are skipped. */
    private val SKIPPED = setOf(
        "remote", "remote-random-hostname", "auth-user-pass", "auth-federate", "auth-retry",
    )

    /** Largest accepted file, so a wrong file cannot exhaust memory. */
    const val MAX_SIZE = 256 * 1024

    fun parse(text: String): ImportedProfile {
        if (text.length > MAX_SIZE) throw ProfileException("The profile file is too large.")

        var host: String? = null
        var port = 443
        var proto = "udp"
        var verifyName: String? = null
        var cipher: String? = null
        var hasCa = false
        var block: String? = null // name of the inline block we are inside, e.g. "ca"
        val kept = StringBuilder()

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (block != null) {
                kept.append(raw).append('\n')
                if (line == "</$block>") block = null
                continue
            }
            if (line.startsWith("<") && line.endsWith(">") && !line.startsWith("</")) {
                block = line.substring(1, line.length - 1)
                if (block == "ca") hasCa = true
                kept.append(raw).append('\n')
                continue
            }
            val words = line.split(Regex("\\s+"))
            when (words[0]) {
                "remote" -> {
                    if (host == null && words.size >= 2) {
                        host = words[1]
                        words.getOrNull(2)?.toIntOrNull()?.let { port = it }
                        words.getOrNull(3)?.let { proto = it }
                    }
                }
                "proto" -> words.getOrNull(1)?.let { proto = it }
                "verify-x509-name" -> if (words.size >= 2) verifyName = words[1]
                "cipher" -> if (words.size >= 2) cipher = words[1]
            }
            if (words[0] in SKIPPED) continue
            kept.append(raw).append('\n')
        }

        if (host == null) throw ProfileException("The profile has no server address.")
        if (!hasCa) throw ProfileException("The profile has no CA certificate.")
        if (port !in 1..65535) throw ProfileException("The profile has a wrong port.")
        val protoName = if (proto.startsWith("tcp")) "tcp" else "udp"
        return ImportedProfile(host, port, protoName, verifyName, cipher, kept.toString())
    }
}
