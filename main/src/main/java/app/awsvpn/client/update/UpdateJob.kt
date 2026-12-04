/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.update

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import app.awsvpn.updates.UpdateCheck
import app.awsvpn.updates.UpdateManifest
import de.blinkt.openvpn.R
import de.blinkt.openvpn.core.OpenVPNService
import java.io.IOException
import kotlin.concurrent.thread

/** The background check. It tells the user once about each new version and does nothing else. */
class UpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread(name = "update-job") {
            try {
                check()
            } catch (_: IOException) {
                // No network or a bad answer: try again in the next period.
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    private fun check() {
        val settings = UpdateSettings(this)
        if (!UpdateSource.configured || !settings.autoCheck) return
        val installed = packageManager.getPackageInfo(packageName, 0).versionName ?: return
        val result = UpdateCheck.evaluate(UpdateSource.fetch(), installed)
        val manifest = UpdateCheck.shouldNotify(result, settings.lastNotified, settings.autoCheck) ?: return
        if (announce(manifest)) settings.lastNotified = manifest.version
    }

    /** Returns false when the notification cannot be shown, so the next period tries again. */
    private fun announce(manifest: UpdateManifest): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val open = PendingIntent.getActivity(
            this, 0, Intent(Intent.ACTION_VIEW, Uri.parse(manifest.url)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val note = NotificationCompat.Builder(this, OpenVPNService.NOTIFICATION_CHANNEL_USERREQ_ID)
            .setSmallIcon(R.drawable.ic_stat_aws)
            .setContentTitle(getString(R.string.update_notification_title, manifest.version))
            .setContentText(getString(R.string.update_notification_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, note)
        return true
    }

    private companion object {
        const val NOTIFICATION_ID = 7003
    }
}
