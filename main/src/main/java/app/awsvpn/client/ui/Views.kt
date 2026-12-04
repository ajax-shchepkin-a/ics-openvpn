/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** Space taken by the system bars. */
data class Insets(val top: Int, val bottom: Int)

/** Small view builders in the colors of one [Palette]. The screens are built in code, without layout files. */
class Views(val context: Context, val palette: Palette, val insets: Insets) {
    fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    fun text(text: CharSequence, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    fun rounded(fill: Int, line: Int, radiusDp: Int, lineDp: Int = 1) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        if (lineDp > 0) setStroke(dp(lineDp), line)
    }

    fun params(width: Int = ViewGroup.LayoutParams.MATCH_PARENT, height: Int = ViewGroup.LayoutParams.WRAP_CONTENT) =
        LinearLayout.LayoutParams(width, height)

    /** A layout parameter that takes the free space in a row or column. */
    fun weighted(): LinearLayout.LayoutParams = params(0).apply { weight = 1f }

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    fun spinner(sizeDp: Int) = ProgressBar(context).apply {
        isIndeterminate = true
        indeterminateTintList = ColorStateList.valueOf(palette.dim)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    fun checkIcon(sizeDp: Int) = TextView(context).apply {
        text = "\u2713"
        textSize = 10f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(palette.green)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), palette.green)
        }
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    /** A switch that is clearly bright when on. The row around it handles taps. */
    fun toggle(checked: Boolean) = View(context).apply {
        val on = checked
        background = rounded(if (on) palette.accent else palette.cardLine, if (on) palette.accent else palette.dim, 15, 1)
        layoutParams = LinearLayout.LayoutParams(dp(50), dp(30))
        val thumb = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
        foreground = android.graphics.drawable.InsetDrawable(thumb, if (on) dp(23) else dp(3), dp(3), if (on) dp(3) else dp(23), dp(3))
        tag = on
    }

    fun divider() = View(context).apply { setBackgroundColor(palette.separator) }

    /** A bordered rounded row with the content vertically centered. */
    fun card() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(16), dp(14), dp(16))
        background = rounded(palette.cardBg, palette.cardLine, 12)
        layoutParams = params().apply { topMargin = dp(16) }
    }

    /** Bold text button, grey and not clickable when [enabled] is false. */
    fun action(label: String, enabled: Boolean, onClick: () -> Unit) =
        text(label, 16f, if (enabled) palette.blue else palette.dim, true).apply {
            alpha = if (enabled) 1f else 0.6f
            setPadding(dp(12), dp(12), dp(8), dp(12))
            if (enabled) setOnClickListener { onClick() }
        }

    /** Outlined pill button. */
    fun pill(label: String, enabled: Boolean, onClick: () -> Unit) =
        text(label, 14f, if (enabled) palette.blue else palette.dim, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = rounded(Color.TRANSPARENT, if (enabled) palette.blue else palette.cardLine, 20, 2)
            if (enabled) setOnClickListener { onClick() }
            layoutParams = params(ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) }
        }
}
