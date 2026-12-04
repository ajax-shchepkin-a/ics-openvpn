/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.update

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context

/** The saved choices about the update check. */
class UpdateSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** Check in the background (on by default). */
    var autoCheck: Boolean
        get() = prefs.getBoolean("auto_update_check", true)
        set(value) = prefs.edit().putBoolean("auto_update_check", value).apply()

    /** The newest version the user was told about, so each version is announced once. */
    var lastNotified: String?
        get() = prefs.getString("update_notified", null)
        set(value) = prefs.edit().putString("update_notified", value).apply()
}

/** Plans the background check: once per period from `update.properties`, only with a network. */
object UpdateScheduler {
    private const val JOB_ID = 7002

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (!UpdateSource.configured || !UpdateSettings(context).autoCheck) {
            scheduler.cancel(JOB_ID)
            return
        }
        // Keep the running schedule when nothing changed, so the period is not restarted at every start.
        if (scheduler.getPendingJob(JOB_ID)?.intervalMillis == UpdateSource.PERIOD_MILLIS) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJob::class.java))
            .setPeriodic(UpdateSource.PERIOD_MILLIS)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build()
        scheduler.schedule(job)
    }
}
