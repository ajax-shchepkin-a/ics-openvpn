/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.sso

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.awsvpn.client.MainScreen
import de.blinkt.openvpn.R
import de.blinkt.openvpn.core.OpenVPNService

/**
 * Shown when a sign-in for a reconnect was not completed in time. A new sign-in needs the browser,
 * which Android lets only a visible app open, so a tap on the notification opens the app and starts
 * the connection again. The notification has the same id as the sign-in request, so the next sign-in
 * takes its place.
 */
object SignInReminder {
    const val EXTRA_RECONNECT = "reconnect_uuid"

    fun show(ctx: Context, uuid: String) {
        val open = Intent(ctx, MainScreen::class.java)
            .putExtra(EXTRA_RECONNECT, uuid)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(
            ctx, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val note = NotificationCompat.Builder(ctx, OpenVPNService.NOTIFICATION_CHANNEL_USERREQ_ID)
            .setSmallIcon(R.drawable.ic_stat_aws)
            .setContentTitle(ctx.getString(R.string.sso_retry_title))
            .setContentText(ctx.getString(R.string.sso_retry_text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(AndroidBrowser.NOTIFICATION_ID, note)
    }
}
