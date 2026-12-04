/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.update

import app.awsvpn.updates.UpdateManifest
import de.blinkt.openvpn.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where the version file is published and how often to look. Both come from `update.properties`. */
object UpdateSource {
    val MANIFEST_URL: String = BuildConfig.UPDATE_MANIFEST_URL
    val PERIOD_MILLIS: Long = BuildConfig.UPDATE_INTERVAL_HOURS * 60L * 60L * 1000L

    val configured: Boolean get() = MANIFEST_URL.startsWith("https://")

    /** Download the version file. Blocks, so call it on a background thread. Throws [IOException]. */
    fun fetch(): String {
        val connection = URL(MANIFEST_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.useCaches = false
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw UpdateServerException(connection.responseCode)
            val bytes = connection.inputStream.use { it.readNBytes(UpdateManifest.MAX_SIZE + 1) }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }
}

/** The server answered, but not with the version file (for example 404 when nothing is published). */
class UpdateServerException(val code: Int) : IOException("HTTP $code")
