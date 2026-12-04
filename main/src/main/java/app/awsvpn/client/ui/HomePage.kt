/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.ui

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import app.awsvpn.client.ConnectionState
import app.awsvpn.client.data.ProfileStore
import de.blinkt.openvpn.R

/** What the home page can ask for. */
interface HomeActions {
    fun connect(uuid: String)
    fun disconnect()
    fun openProfiles()
    fun openActions()
}

/** Status line, one card per profile, and "Other actions" at the bottom. */
class HomePage(
    private val v: Views,
    private val state: ConnectionState,
    private val entries: List<ProfileStore.Entry>,
    private val showPrivateDnsHelp: Boolean,
    private val actions: HomeActions,
) {
    fun build(): View {
        val p = v.palette
        val ctx = v.context
        val col = v.column().apply { setBackgroundColor(p.bg) }
        col.addView(header())

        val body = v.column().apply { setPadding(v.dp(16), v.dp(24), v.dp(16), v.dp(16)) }
        val status = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        status.addView(v.text(ctx.getString(R.string.home_status_label), 16f, p.fg, true))
        val statusText = ctx.getString(if (state.active) state.label else R.string.home_not_connected)
        status.addView(v.text(statusText, 16f, p.fg))
        if (state.active && !state.connected) {
            status.addView(v.spinner(16).apply { (layoutParams as LinearLayout.LayoutParams).leftMargin = v.dp(8) })
        }
        body.addView(status)

        if (entries.isEmpty()) body.addView(emptyCard())
        val activeId = state.activeUuid
        for (e in entries) body.addView(profileCard(e, e.uuid == activeId))

        if (showPrivateDnsHelp) {
            body.addView(v.text(ctx.getString(R.string.home_private_dns_help), 14f, p.fg).apply {
                setPadding(v.dp(4), v.dp(20), v.dp(4), 0)
            })
        }
        col.addView(ScrollView(ctx).apply { addView(body) }, v.params(-1, 0).apply { weight = 1f })

        col.addView(v.divider(), v.params(-1, v.dp(1)))
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(v.dp(16), v.dp(14), v.dp(20), v.dp(14) + v.insets.bottom)
            setOnClickListener { actions.openActions() }
        }
        bar.addView(v.text("\u2699", 20f, p.fg).apply { setPadding(0, 0, v.dp(8), 0) })
        bar.addView(v.text(ctx.getString(R.string.home_other_actions), 16f, p.fg, true))
        col.addView(bar)
        return col
    }

    private fun header(): View {
        val p = v.palette
        val h = LinearLayout(v.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(p.band)
            setPadding(v.dp(16), v.insets.top + v.dp(10), v.dp(16), v.dp(10))
        }
        h.addView(android.widget.ImageView(v.context).apply {
            setImageResource(R.drawable.ic_logo)
            setColorFilter(p.dim)
            layoutParams = v.params(v.dp(40), v.dp(34))
        })
        val t = v.column().apply { setPadding(v.dp(8), 0, 0, 0) }
        t.addView(v.text("AWS", 11f, p.dim))
        t.addView(v.text("VPN Client", 18f, p.dim))
        h.addView(t)
        return h
    }

    private fun emptyCard(): View {
        val ctx = v.context
        val c = v.card()
        val t = v.column()
        t.addView(v.text(ctx.getString(R.string.home_no_profile), 16f, v.palette.fg))
        t.addView(v.text(ctx.getString(R.string.home_no_profile_hint), 14f, v.palette.dim).apply { setPadding(0, v.dp(4), 0, 0) })
        c.addView(t, v.weighted())
        c.addView(v.action(ctx.getString(R.string.home_import), true) { actions.openProfiles() })
        return c
    }

    private fun profileCard(e: ProfileStore.Entry, mine: Boolean): View {
        val p = v.palette
        val ctx = v.context
        val c = v.card()
        val t = v.column()
        t.addView(v.text(e.name, 16f, p.fg))
        val st = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, v.dp(6), 0, 0) }
        if (mine && state.connected) st.addView(v.checkIcon(18)) else if (mine) st.addView(v.spinner(16))
        val label = ctx.getString(if (mine) state.label else R.string.home_not_connected)
        st.addView(v.text(label, 15f, if (mine && state.connected) p.green else p.dim).apply { if (mine) setPadding(v.dp(8), 0, 0, 0) })
        t.addView(st)
        c.addView(t, v.weighted())
        val enabled = mine || !state.active
        c.addView(v.action(ctx.getString(if (mine) R.string.home_disconnect else R.string.home_connect), enabled) {
            if (mine) actions.disconnect() else actions.connect(e.uuid)
        })
        return c
    }
}
