/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client

import android.content.Context
import app.awsvpn.client.sso.SsoSession
import app.awsvpn.client.update.UpdateScheduler
import app.awsvpn.sso.LogRedactor
import de.blinkt.openvpn.core.AppHooks

/** Registers the app's parts in the VPN code. Called once when a process of the app starts. */
object AppIntegration {
    @JvmStatic
    fun install(context: Context) {
        AppHooks.setExternalAuth(SsoSession)
        AppHooks.setTextFilter { LogRedactor.redact(it) }
        UpdateScheduler.schedule(context)
    }
}
