/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.updates

/**
 * The version file published next to the APK, a flat JSON object:
 * `{"version": "1.1.0", "url": "https://...", "sha256": "<64 hex digits>", "notes": "..."}`.
 * `notes` is optional.
 */
data class UpdateManifest(val version: String, val url: String, val sha256: String, val notes: String) {
    companion object {
        /** Largest accepted file, so a wrong address cannot exhaust memory. */
        const val MAX_SIZE = 16 * 1024

        private val VERSION = Regex("""\d+(\.\d+){0,3}""")
        private val SHA256 = Regex("""[0-9a-fA-F]{64}""")

        /** Returns null when the text is not a valid version file. */
        fun parse(text: String): UpdateManifest? {
            if (text.length > MAX_SIZE) return null
            val version = field(text, "version") ?: return null
            val url = field(text, "url") ?: return null
            val sha = field(text, "sha256") ?: return null
            if (!VERSION.matches(version) || !url.startsWith("https://") || !SHA256.matches(sha)) return null
            return UpdateManifest(version, url, sha.lowercase(), field(text, "notes") ?: "")
        }

        private fun field(text: String, name: String): String? {
            val m = Regex(""""$name"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(text) ?: return null
            return m.groupValues[1].replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\")
        }
    }
}
