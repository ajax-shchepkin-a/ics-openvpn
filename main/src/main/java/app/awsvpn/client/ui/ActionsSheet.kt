/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.FrameLayout
import app.awsvpn.client.data.ProfileStore
import de.blinkt.openvpn.R

/** What the bottom sheet "Other actions" can ask for. */
interface SheetActions {
    fun openProfiles()
    fun shareLogs()
    fun checkUpdates()
    fun setAutoUpdates(enabled: Boolean)
    fun pickTheme()
    fun showAbout()
}

/**
 * Bottom sheet in three groups: Profiles and Theme; the update settings; Share logs and About.
 */
class ActionsSheet(
    private val v: Views,
    private val profileCount: Int,
    private val theme: ThemeMode,
    private val autoUpdates: Boolean,
    private val actions: SheetActions,
) {
    fun show() {
        val p = v.palette
        val ctx = v.context
        val dlg = Dialog(ctx)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val sheet = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(p.bg)
                val r = v.dp(18).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(0, v.dp(10), 0, v.dp(14) + v.insets.bottom)
        }
        sheet.addView(
            View(ctx).apply { background = v.rounded(p.cardLine, p.cardLine, 2, 0) },
            v.params(v.dp(36), v.dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = v.dp(6) },
        )

        fun row(label: String, hint: String? = null, end: View? = null, onClick: () -> Unit) {
            val r = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(v.dp(24), v.dp(if (hint == null) 16 else 12), v.dp(24), v.dp(if (hint == null) 16 else 12))
                setOnClickListener { onClick() }
            }
            val names = v.column()
            names.addView(v.text(label, 16f, p.fg))
            if (hint != null) names.addView(v.text(hint, 13f, p.dim).apply { setPadding(0, v.dp(2), 0, 0) })
            r.addView(names, v.weighted())
            if (end != null) r.addView(end)
            sheet.addView(r)
        }
        fun value(text: String) = v.text(text, 15f, p.dim)
        fun group() {
            sheet.addView(v.divider(), v.params(-1, v.dp(1)).apply {
                leftMargin = v.dp(24); rightMargin = v.dp(24); topMargin = v.dp(4); bottomMargin = v.dp(4)
            })
        }
        fun go(action: () -> Unit): () -> Unit = { dlg.dismiss(); action() }

        row(ctx.getString(R.string.sheet_profiles), end = value(ctx.getString(R.string.profiles_count, profileCount, ProfileStore.MAX_PROFILES)), onClick = go { actions.openProfiles() })
        row(ctx.getString(R.string.sheet_theme), end = value(ctx.getString(themeLabel(theme))), onClick = go { actions.pickTheme() })
        group()
        var auto = autoUpdates
        var toggle = v.toggle(auto)
        val holder = FrameLayout(ctx).apply { addView(toggle) }
        row(ctx.getString(R.string.sheet_auto_updates), ctx.getString(R.string.sheet_auto_updates_hint), holder) {
            auto = !auto
            holder.removeAllViews()
            toggle = v.toggle(auto)
            holder.addView(toggle)
            actions.setAutoUpdates(auto)
        }
        row(ctx.getString(R.string.sheet_updates), ctx.getString(R.string.sheet_updates_hint), onClick = go { actions.checkUpdates() })
        group()
        row(ctx.getString(R.string.sheet_share_logs), onClick = go { actions.shareLogs() })
        row(ctx.getString(R.string.sheet_about), onClick = go { actions.showAbout() })

        dlg.setContentView(sheet)
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
        }
        dlg.show()
    }

    companion object {
        fun themeLabel(mode: ThemeMode): Int = when (mode) {
            ThemeMode.AUTO -> R.string.theme_auto
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.DARK -> R.string.theme_dark
        }
    }
}
