package dev.caraalink.lyrics

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.caraalink.settings.AppSettings
import dev.caraalink.video.attachSwipe
import dev.caraalink.widgets.NowPlayingInfo

/**
 * Page 2 of the car home screen: the song that's playing now, with its lyrics.
 * Follows the phone's media session; swipe right or tap ‹ to go back.
 */
fun buildLyricsContent(context: Context, onBack: () -> Unit): View {
    fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    val dark = AppSettings.darkMode(context)
    val textPrimary = Color.parseColor(if (dark) "#F4F4F8" else "#2B2D42")
    val textSecondary = Color.parseColor(if (dark) "#C9CDDA" else "#4A4E69")
    val glassFill = if (dark) Color.argb(55, 255, 255, 255) else Color.argb(140, 255, 255, 255)
    val glassStroke = if (dark) Color.argb(100, 255, 255, 255) else Color.argb(220, 255, 255, 255)
    val gradient = if (dark) {
        intArrayOf(Color.parseColor("#1B1F3B"), Color.parseColor("#2A1B3D"), Color.parseColor("#14302E"))
    } else {
        intArrayOf(Color.parseColor("#FDE2F3"), Color.parseColor("#DDEBFF"), Color.parseColor("#E3F9EE"))
    }
    val accent = Color.parseColor("#E53935")

    fun glass(radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(glassFill)
        setStroke(dp(2), glassStroke)
    }

    val root = FrameLayout(context).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, gradient)
    }
    val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(20), dp(24), dp(20))
    }

    // Brand stripe, same as the home screen.
    root.addView(
        View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(accent, Color.parseColor("#FF7043")),
            )
        },
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6), Gravity.TOP),
    )

    // Header: back button, title, artist.
    val header = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    header.addView(
        TextView(context).apply {
            text = "‹"
            gravity = Gravity.CENTER
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(glassFill)
                setStroke(dp(2), glassStroke)
            }
            isClickable = true
            setOnClickListener { onBack() }
        },
        LinearLayout.LayoutParams(dp(52), dp(52)),
    )
    val titleView = TextView(context).apply {
        setTextColor(textPrimary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        typeface = Typeface.DEFAULT_BOLD
        setSingleLine(true)
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    val artistView = TextView(context).apply {
        setTextColor(textSecondary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setSingleLine(true)
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    header.addView(
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(titleView)
            addView(artistView)
        },
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(16) },
    )
    column.addView(header)

    // Status line ("searching", "not found", ...).
    val statusView = TextView(context).apply {
        setTextColor(textSecondary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setPadding(0, dp(12), 0, dp(8))
    }
    column.addView(statusView)

    // Lyrics card, scrolls if the song is long.
    val lyricsView = TextView(context).apply {
        setTextColor(textPrimary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        setLineSpacing(0f, 1.35f)
    }
    val scroll = ScrollView(context).apply {
        background = glass(24)
        setPadding(dp(24), dp(18), dp(24), dp(18))
        addView(lyricsView)
    }
    column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

    root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    attachSwipe(root, null, onBack)

    // Follow the phone's media session: poll the now-playing holder and fetch
    // lyrics once per new track. Results from a track that has since changed
    // are dropped, so a slow lookup can't overwrite the current song.
    val handler = Handler(Looper.getMainLooper())
    var shownKey: String? = null
    var fetchToken = 0

    fun render() {
        val title = NowPlayingInfo.title
        val artist = NowPlayingInfo.artist
        val key = NowPlayingInfo.trackKey
        if (title == null || key == null) {
            titleView.text = "Tiada lagu dimainkan"
            artistView.text = ""
            lyricsView.text = ""
            statusView.text = "Main lagu dari Spotify, YouTube Music, atau app lain yang ada notifikasi media."
            shownKey = null
            return
        }
        titleView.text = title
        artistView.text = artist.orEmpty()
        if (key == shownKey) return
        shownKey = key
        lyricsView.text = ""
        statusView.text = "Mencari lirik…"
        val token = ++fetchToken
        val duration = NowPlayingInfo.durationMs
        Thread {
            val result = LyricsRepository.fetch(title, artist, duration)
            handler.post {
                if (token != fetchToken) return@post
                when (result) {
                    is LyricsResult.Found -> {
                        statusView.text = ""
                        lyricsView.text = result.text
                    }
                    is LyricsResult.NotFound -> statusView.text = "Lirik tak dijumpai untuk lagu ni."
                    is LyricsResult.Error -> statusView.text = result.message
                }
            }
        }.start()
    }

    val ticker = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000L)
        }
    }
    root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { handler.post(ticker) }
        override fun onViewDetachedFromWindow(v: View) { handler.removeCallbacks(ticker) }
    })
    return root
}

/** Page 2 on the car display. */
class LyricsPresentation(
    context: Context,
    display: Display,
    private val onBack: () -> Unit,
) : Presentation(context, display) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLyricsContent(context, onBack))
    }
}
