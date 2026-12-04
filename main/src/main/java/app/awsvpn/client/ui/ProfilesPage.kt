/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.ui

import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import app.awsvpn.client.data.ProfileStore
import de.blinkt.openvpn.R

/** What the profiles page can ask for. */
interface ProfilesActions {
    fun back()
    fun select(uuid: String)
    fun add()
    fun rename(entry: ProfileStore.Entry)
    fun delete(entry: ProfileStore.Entry)
}

/** The list of profiles with Add, Rename and Delete. */
class ProfilesPage(
    private val v: Views,
    private val entries: List<ProfileStore.Entry>,
    private val selectedUuid: String?,
    private val activeUuid: String?,
    private val actions: ProfilesActions,
) {
    fun build(): View {
        val p = v.palette
        val ctx = v.context
        val col = v.column().apply { setBackgroundColor(p.bg) }
        col.addView(header())
        val body = v.column().apply { setPadding(v.dp(16), v.dp(20), v.dp(16), v.dp(16)) }

        val canAdd = entries.size < ProfileStore.MAX_PROFILES
        val sel = entries.firstOrNull { it.uuid == selectedUuid }
        val tools = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tools.addView(v.text(ctx.getString(R.string.profiles_count, entries.size, ProfileStore.MAX_PROFILES), 14f, p.dim), v.weighted())
        tools.addView(v.pill(ctx.getString(R.string.profiles_add), canAdd) { actions.add() })
        tools.addView(v.pill(ctx.getString(R.string.profiles_rename), sel != null) { actions.rename(sel!!) })
        tools.addView(v.pill(ctx.getString(R.string.profiles_delete), sel != null && sel.uuid != activeUuid) { actions.delete(sel!!) })
        body.addView(tools)

        val table = v.column().apply {
            background = v.rounded(p.bg, p.cardLine, 8)
            clipChildren = true
            layoutParams = v.params().apply { topMargin = v.dp(16) }
        }
        table.addView(v.text(ctx.getString(R.string.profiles_column), 15f, p.fg, true).apply {
            setPadding(v.dp(46), v.dp(12), v.dp(12), v.dp(12))
            setBackgroundColor(p.cardBg)
        })
        if (entries.isEmpty()) {
            table.addView(v.text(ctx.getString(R.string.profiles_empty), 14f, p.dim).apply { setPadding(v.dp(16), v.dp(16), v.dp(16), v.dp(16)) })
        }
        for (e in entries) {
            table.addView(v.divider(), v.params(-1, v.dp(1)))
            table.addView(row(e))
        }
        body.addView(table)
        body.addView(v.text(ctx.getString(if (canAdd) R.string.profiles_hint else R.string.profiles_limit), 13f, p.dim).apply {
            setPadding(v.dp(2), v.dp(14), v.dp(2), 0)
        })
        col.addView(ScrollView(ctx).apply { addView(body) }, v.params(-1, 0).apply { weight = 1f })
        col.setPadding(0, 0, 0, v.insets.bottom)
        return col
    }

    /** The whole header is the back button, so it is easy to hit. */
    private fun header(): View {
        val p = v.palette
        val h = LinearLayout(v.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = RippleDrawable(ColorStateList.valueOf(p.cardLine), ColorDrawable(p.band), null)
            minimumHeight = v.insets.top + v.dp(64)
            setPadding(v.dp(16), v.insets.top, v.dp(16), 0)
            setOnClickListener { actions.back() }
        }
        h.addView(v.text("\u2039", 30f, p.fg).apply { setPadding(0, 0, v.dp(14), v.dp(4)) })
        h.addView(v.text(v.context.getString(R.string.profiles_title), 20f, p.fg, true))
        return h
    }

    private fun row(e: ProfileStore.Entry): View {
        val p = v.palette
        val chosen = e.uuid == selectedUuid
        val row = LinearLayout(v.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(v.dp(16), v.dp(14), v.dp(12), v.dp(14))
            if (chosen) setBackgroundColor(p.cardBg)
            setOnClickListener { actions.select(e.uuid) }
        }
        row.addView(View(v.context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(p.bg)
                if (chosen) setStroke(v.dp(5), p.blue) else setStroke(v.dp(2), p.dim)
            }
            layoutParams = LinearLayout.LayoutParams(v.dp(16), v.dp(16)).apply { rightMargin = v.dp(16) }
        })
        row.addView(v.text(e.name, 16f, p.fg), v.weighted())
        return row
    }
}
