/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.update

import android.content.Context
import de.blinkt.openvpn.BuildConfig

/** The installed version: the name is compared with the published one, the build number only identifies the build. */
object AppVersion {
    fun name(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** For example `1.2.3 (#123)`. */
    fun shown(context: Context): String = "${name(context)} (#${BuildConfig.VERSION_CODE})"
}
