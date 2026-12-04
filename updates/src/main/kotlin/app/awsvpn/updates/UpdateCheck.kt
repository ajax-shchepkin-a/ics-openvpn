/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.updates

/** Result of comparing the installed version with the published one. */
sealed interface UpdateResult {
    data object UpToDate : UpdateResult
    data class Available(val manifest: UpdateManifest) : UpdateResult
    data object Invalid : UpdateResult
}

object UpdateCheck {
    /** True when [candidate] is newer than [installed]. Versions are numbers separated by dots. */
    fun isNewer(candidate: String, installed: String): Boolean {
        val a = parts(candidate)
        val b = parts(installed)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun evaluate(manifestText: String, installedVersion: String): UpdateResult {
        val manifest = UpdateManifest.parse(manifestText) ?: return UpdateResult.Invalid
        return if (isNewer(manifest.version, installedVersion)) UpdateResult.Available(manifest) else UpdateResult.UpToDate
    }

    /**
     * The manifest to tell the user about, or null: nothing newer, the user turned the check off,
     * or this version was already announced.
     */
    fun shouldNotify(result: UpdateResult, lastNotified: String?, enabled: Boolean): UpdateManifest? {
        if (!enabled || result !is UpdateResult.Available) return null
        return if (result.manifest.version == lastNotified) null else result.manifest
    }

    private fun parts(version: String): List<Int> =
        version.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
}
