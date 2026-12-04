/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client

import android.app.Activity
import android.content.Intent
import app.awsvpn.client.ui.ThemeMode
import java.io.File

/**
 * Hooks for adb, so tests can drive the screen without taps. Extras of the start intent:
 * import_path (file in the app files dir) with import_name, theme (0 auto, 1 light, 2 dark),
 * page=profiles, auto_connect=true. Only debug builds have them.
 */
object DebugHooks {
    interface Host {
        fun importProfile(text: String, name: String)
        fun applyTheme(mode: ThemeMode)
        fun showProfiles()
        fun connectFirst()
    }

    fun handle(host: Host, intent: Intent?) {
        if (intent == null || host !is Activity) return
        intent.getStringExtra("import_path")?.let { path ->
            val file = File(host.filesDir, path)
            if (!file.exists()) return@let
            val text = file.readText()
            file.delete()
            host.importProfile(text, intent.getStringExtra("import_name") ?: path.substringBeforeLast('.'))
        }
        if (intent.hasExtra("theme")) {
            val mode = ThemeMode.entries.getOrElse(intent.getIntExtra("theme", 0)) { ThemeMode.AUTO }
            intent.removeExtra("theme") // else recreate() would read it again and loop
            host.intent = intent
            host.applyTheme(mode)
        }
        if (intent.getStringExtra("page") == "profiles") host.showProfiles()
        if (intent.getBooleanExtra("auto_connect", false)) host.connectFirst()
    }
}
