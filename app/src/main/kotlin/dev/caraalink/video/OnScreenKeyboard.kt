package dev.caraalink.video

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import dev.caraalink.settings.AppSettings

/** A keyboard panel plus a way to clear what was typed before showing it again. */
class KeyboardPanel(val view: View, val reset: () -> Unit)

/**
 * Bottom-docked on-screen keyboard. It appears over the YouTube page when a
 * search field is tapped, and works without a phone: touches come from the car
 * the same way they do for everything else on the head unit.
 */
fun buildKeyboardPanel(
    context: Context,
    onEnter: (String) -> Unit,
    onClose: () -> Unit,
): KeyboardPanel {
    fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    val dark = AppSettings.darkMode(context)
    val heightDp = context.resources.displayMetrics.heightPixels / context.resources.displayMetrics.density
    val compact = heightDp < 480
    val keyHeight = dp(if (compact) 40 else 52)
    val gap = dp(2)
    val textPrimary = Color.parseColor(if (dark) "#F4F4F8" else "#2B2D42")
    val panelFill = if (dark) Color.argb(235, 27, 31, 59) else Color.argb(240, 246, 248, 252)
    val keyFill = if (dark) Color.argb(90, 255, 255, 255) else Color.argb(255, 255, 255, 255)
    val keyStroke = if (dark) Color.argb(100, 255, 255, 255) else Color.argb(220, 210, 215, 225)
    val accent = Color.parseColor("#E53935")

    fun box(fill: Int, radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(fill)
        setStroke(dp(1), keyStroke)
    }

    val query = StringBuilder()
    val queryView = TextView(context).apply {
        setTextColor(textPrimary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 18f else 22f)
        setSingleLine(true)
        background = box(keyFill, 10)
        setPadding(dp(14), dp(8), dp(14), dp(8))
        hint = "Taip di sini…"
    }

    fun refresh() {
        queryView.text = query.toString()
    }

    fun append(text: String) {
        query.append(text)
        refresh()
    }

    fun key(label: String, fill: Int = keyFill, textColor: Int = textPrimary, onTap: () -> Unit): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 16f else 20f)
        typeface = Typeface.DEFAULT_BOLD
        background = box(fill, 10)
        isClickable = true
        setOnClickListener { onTap() }
    }

    fun keyParams(weight: Float) = LinearLayout.LayoutParams(0, keyHeight, weight).apply {
        setMargins(gap, gap, gap, gap)
    }

    val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            val r = dp(16).toFloat()
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setColor(panelFill)
        }
        setPadding(dp(10), dp(10), dp(10), dp(10))
        isClickable = true // swallow touches so they don't reach the page underneath
        visibility = View.GONE
    }

    panel.addView(queryView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(6)
    })

    listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm").forEach { letters ->
        panel.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            letters.forEach { ch ->
                addView(key(ch.toString()) { append(ch.toString()) }, keyParams(1f))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    panel.addView(LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(key("Tutup") { onClose() }, keyParams(2f))
        addView(key("Ruang") { append(" ") }, keyParams(4f))
        addView(key("Hapus") {
            if (query.isNotEmpty()) {
                query.deleteCharAt(query.length - 1)
                refresh()
            }
        }, keyParams(2f))
        addView(key("Enter", fill = accent, textColor = Color.WHITE) {
            val q = query.toString().trim()
            if (q.isNotEmpty()) onEnter(q)
        }, keyParams(2f))
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    return KeyboardPanel(panel) {
        query.setLength(0)
        refresh()
    }
}

/** Address of YouTube's (or YouTube Music's) own results page for a query. */
fun searchUrl(query: String, music: Boolean): String {
    val q = java.net.URLEncoder.encode(query, "UTF-8")
    return if (music) "https://music.youtube.com/search?q=$q"
    else "https://m.youtube.com/results?search_query=$q"
}
