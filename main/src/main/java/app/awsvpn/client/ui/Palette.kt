/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.ui

import android.content.Context
import android.content.res.Configuration

/** How the colors are chosen: like the phone, or fixed. */
enum class ThemeMode { AUTO, LIGHT, DARK }

/** The saved theme choice. */
class ThemeSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)

    var mode: ThemeMode
        get() = ThemeMode.entries.getOrElse(prefs.getInt(KEY, 0)) { ThemeMode.AUTO }
        set(value) = prefs.edit().putInt(KEY, value.ordinal).apply()

    fun isNight(config: Configuration): Boolean = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AUTO -> (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    private companion object {
        const val KEY = "theme"
    }
}

/** Colors of one theme. */
class Palette(val night: Boolean) {
    val bg = if (night) 0xFF17181D.toInt() else 0xFFF8F8FB.toInt()
    val band = if (night) 0xFF202228.toInt() else 0xFFE9E8EE.toInt()
    val fg = if (night) 0xFFECECF2.toInt() else 0xFF1F1F27.toInt()
    val dim = if (night) 0xFFA3A3B2.toInt() else 0xFF5F5F6B.toInt()
    val cardBg = if (night) 0xFF23252C.toInt() else 0xFFEFEFF5.toInt()
    val cardLine = if (night) 0xFF3A3C46.toInt() else 0xFFCDCDD8.toInt()
    val separator = if (night) 0xFF33353E.toInt() else 0xFFD9D9E2.toInt()
    val blue = if (night) 0xFF8DB0F7.toInt() else 0xFF2B66D9.toInt()
    /** Bright color for things that are switched on, and for the cursor in text fields. */
    val accent = if (night) 0xFF6B7CFF.toInt() else 0xFF2B66D9.toInt()
    val green = if (night) 0xFF6FCF7A.toInt() else 0xFF2E7D32.toInt()
}
