/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import de.blinkt.openvpn.R
import de.blinkt.openvpn.core.VpnStatus
import app.awsvpn.sso.AwsProtocol
import app.awsvpn.sso.LogRedactor
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves the redacted log as a text file and prepares it for sharing. Keeps the last few files. */
object LogFiles {
    const val PREFIX = "vpn-log-"
    const val SUFFIX = ".txt"

    private const val KEEP = 10

    private fun dir(ctx: Context) = File(ctx.filesDir, "logs").apply { mkdirs() }

    /** Saved log files, newest first. */
    fun list(ctx: Context): List<File> =
        dir(ctx).listFiles { f -> f.name.endsWith(SUFFIX) }?.sortedByDescending { it.name } ?: emptyList()

    /** Write the current log (secrets hidden) to a new file and drop the oldest files. */
    fun save(ctx: Context): File {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val file = File(dir(ctx), "$PREFIX$stamp$SUFFIX")
        val body = VpnStatus.getlogbuffer().joinToString("\n") { LogRedactor.redact(it.getString(ctx)) }
        val text = "${AwsProtocol.describe()}\n$body"
        file.writeText(text + "\n")
        list(ctx).drop(KEEP).forEach { it.delete() }
        return file
    }

    fun shareIntent(ctx: Context, file: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.logs", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, ctx.getString(R.string.logs_share_title)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
