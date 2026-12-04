/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.ui

import android.app.Activity
import android.app.AlertDialog
import android.text.InputFilter
import android.widget.EditText
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import app.awsvpn.client.data.LogFiles
import app.awsvpn.client.data.ProfileStore
import de.blinkt.openvpn.R

/** The dialogs of the app. */
class Dialogs(private val activity: Activity, private val v: Views) {
    /** Dialogs follow the theme chosen in the app, not only the system theme. */
    private fun builder() = AlertDialog.Builder(
        activity,
        if (v.palette.night) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert,
    )

    private fun str(id: Int, vararg args: Any) = activity.getString(id, *args)

    /**
     * Ask for a profile name. The dialog stays open and shows the problem while [check] returns
     * a message (for example when the name is already used).
     */
    fun askName(title: String, initial: String, check: (String) -> String?, onOk: (String) -> Unit) {
        val input = EditText(activity).apply {
            setText(initial)
            setSelectAllOnFocus(true)
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(40))
            // Colors from the app theme, so the text is readable on the dark and the light dialog.
            setTextColor(v.palette.fg)
            setHintTextColor(v.palette.dim)
            highlightColor = (v.palette.accent and 0x00FFFFFF) or 0x66000000
            backgroundTintList = android.content.res.ColorStateList.valueOf(v.palette.accent)
        }
        val dlg = builder()
            .setTitle(title)
            .setView(FrameLayout(activity).apply { setPadding(v.dp(20), v.dp(8), v.dp(20), 0); addView(input) })
            .setPositiveButton(R.string.dialog_ok, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = input.text.toString().trim()
                val problem = if (name.isEmpty()) str(R.string.dialog_enter_name) else check(name)
                if (problem != null) {
                    input.error = problem
                } else {
                    dlg.dismiss()
                    onOk(name)
                }
            }
        }
        dlg.show()
    }

    /** A name check that rejects names used by other profiles. */
    fun nameCheck(exceptUuid: String? = null): (String) -> String? =
        { n -> if (ProfileStore.nameTaken(activity, n, exceptUuid)) str(R.string.profiles_name_taken) else null }

    fun confirmDelete(entry: ProfileStore.Entry, onDelete: () -> Unit) {
        builder()
            .setTitle(str(R.string.dialog_delete_title, entry.name))
            .setMessage(R.string.dialog_delete_message)
            .setPositiveButton(R.string.profiles_delete) { _, _ -> onDelete() }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    /** Show the published version and offer the download page. */
    fun updateAvailable(manifest: app.awsvpn.updates.UpdateManifest, installed: String, onDownload: (String) -> Unit) {
        val notes = if (manifest.notes.isEmpty()) "" else manifest.notes + "\n"
        builder()
            .setTitle(str(R.string.update_available_title, manifest.version))
            .setMessage(str(R.string.update_available_message, installed, notes))
            .setPositiveButton(R.string.update_download) { _, _ -> onDownload(manifest.url) }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    fun message(text: String) {
        builder().setMessage(text).setPositiveButton(R.string.dialog_ok, null).show()
    }

    fun pickTheme(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
        val labels = arrayOf(R.string.theme_auto_long, R.string.theme_light, R.string.theme_dark).map { str(it) }.toTypedArray()
        builder()
            .setTitle(R.string.sheet_theme)
            .setSingleChoiceItems(labels, current.ordinal) { d, i ->
                d.dismiss()
                onPick(ThemeMode.entries[i])
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    /** Icon, name and version, then what the app does and its license. */
    fun about() {
        val fg = v.palette.fg
        val dim = v.palette.dim
        val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: ""
        val box = v.column().apply { setPadding(v.dp(24), v.dp(20), v.dp(24), v.dp(8)) }
        val head = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(ImageView(activity).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(v.dp(56), v.dp(56)).apply { rightMargin = v.dp(16) }
        })
        val names = v.column()
        names.addView(v.text(str(R.string.about_name), 20f, fg, true))
        names.addView(v.text(str(R.string.about_version, version), 15f, dim))
        head.addView(names)
        box.addView(head)
        box.addView(v.text(str(R.string.about_description), 15f, fg).apply { setPadding(0, v.dp(18), 0, 0) })
        box.addView(v.text(str(R.string.about_license), 13f, dim).apply { setPadding(0, v.dp(14), 0, 0) })
        builder()
            .setView(box)
            .setPositiveButton(R.string.dialog_ok, null)
            .show()
    }

    /** Pick one of the saved logs to share; the newest is preselected. */
    fun pickLog(files: List<java.io.File>, onShare: (java.io.File) -> Unit) {
        var chosen = 0
        val labels = files.map { it.name.removePrefix(LogFiles.PREFIX).removeSuffix(LogFiles.SUFFIX).replace('_', ' ') }.toTypedArray()
        builder()
            .setTitle(R.string.logs_share_title)
            .setSingleChoiceItems(labels, 0) { _, i -> chosen = i }
            .setPositiveButton(R.string.dialog_share) { _, _ -> onShare(files[chosen]) }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }
}
