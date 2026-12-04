/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client

import android.content.Intent
import app.awsvpn.client.ui.ThemeMode

/** Seam for the adb test hooks. Release builds have none. */
object DebugHooks {
    interface Host {
        fun importProfile(text: String, name: String)
        fun applyTheme(mode: ThemeMode)
        fun showProfiles()
        fun connectFirst()
    }

    @Suppress("UNUSED_PARAMETER")
    fun handle(host: Host, intent: Intent?) {
    }
}
