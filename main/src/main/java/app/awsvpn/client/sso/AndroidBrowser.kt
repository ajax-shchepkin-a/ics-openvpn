/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.sso

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.awsvpn.sso.BrowserOpener
import de.blinkt.openvpn.R
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.VpnStatus

/**
 * Shows the SSO page in the phone browser. With the app in front the browser opens at once.
 * Otherwise (the AWS session ended and the VPN needs a new sign-in in the background) Android does
 * not allow it, so a notification asks the user to tap. The address is not logged.
 */
class AndroidBrowser(private val service: OpenVPNService) : BrowserOpener {
    override fun open(url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (appIsVisible()) {
                service.startActivity(intent)
            } else {
                notify(intent)
            }
            true
        } catch (e: ActivityNotFoundException) {
            VpnStatus.logError(service.getString(R.string.sso_no_browser))
            false
        } catch (e: SecurityException) {
            VpnStatus.logError(service.getString(R.string.sso_browser_blocked))
            false
        }
    }

    override fun close() {
        notifications().cancel(NOTIFICATION_ID)
    }

    /** True when the app screen is on top, so the system lets the app open the browser itself. */
    private fun appIsVisible(): Boolean {
        val manager = service.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return manager.runningAppProcesses?.any {
            it.processName == service.packageName &&
                it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        } == true
    }

    private fun notify(intent: Intent) {
        val tap = PendingIntent.getActivity(
            service, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val note = NotificationCompat.Builder(service, OpenVPNService.NOTIFICATION_CHANNEL_USERREQ_ID)
            .setSmallIcon(R.drawable.ic_stat_aws)
            .setContentTitle(service.getString(R.string.sso_notification_title))
            .setContentText(service.getString(R.string.sso_notification_text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        notifications().notify(NOTIFICATION_ID, note)
    }

    private fun notifications() = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private companion object {
        const val NOTIFICATION_ID = 7001
    }
}
