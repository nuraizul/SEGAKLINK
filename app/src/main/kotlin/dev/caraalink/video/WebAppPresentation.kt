package dev.caraalink.video

import android.annotation.SuppressLint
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
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Tells the page's JavaScript bridge that a text field was tapped, then blurs
 * the field so the page's own (missing on the car) keyboard never tries to open.
 */
class SearchBridge(private val onInputFocus: () -> Unit) {
    @JavascriptInterface
    fun onInputFocus() {
        onInputFocus.invoke()
    }
}

private const val SEARCH_HOOK_JS = """
(function () {
  if (window.__carSearchHooked) return;
  window.__carSearchHooked = true;
  document.addEventListener('focusin', function (e) {
    var t = e.target;
    if (!t) return;
    var editable = t.isContentEditable || t.tagName === 'TEXTAREA' ||
      (t.tagName === 'INPUT' && (!t.type || t.type === 'text' || t.type === 'search'));
    if (editable && window.CarSearch) {
      t.blur();
      window.CarSearch.onInputFocus();
    }
  }, true);
})();
"""

/**
 * A normal web page (YouTube / YouTube Music) as a plain View with a back
 * button, a manual search button, and a keyboard panel that opens when a search
 * field is tapped. Shared by the car ([WebAppPresentation]) and Car Preview.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
fun buildWebContent(
    context: Context,
    url: String,
    onExit: () -> Unit,
    onWebView: (WebView) -> Unit = {},
): View {
    fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    val music = url.contains("music.")
    val mainHandler = Handler(Looper.getMainLooper())
    val frame = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }

    val web = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                view?.evaluateJavascript(SEARCH_HOOK_JS, null)
            }
        }
        webChromeClient = WebChromeClient()
    }
    onWebView(web)

    lateinit var keyboard: KeyboardPanel
    fun showKeyboard() {
        keyboard.reset()
        keyboard.view.visibility = View.VISIBLE
    }
    fun hideKeyboard() {
        keyboard.view.visibility = View.GONE
    }
    keyboard = buildKeyboardPanel(
        context,
        onEnter = { query ->
            hideKeyboard()
            web.loadUrl(searchUrl(query, music))
        },
        onClose = { hideKeyboard() },
    )

    web.addJavascriptInterface(SearchBridge { mainHandler.post { showKeyboard() } }, "CarSearch")

    frame.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

    // Round "back" button, same as the home screen uses.
    frame.addView(
        TextView(context).apply {
            text = "‹"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#2B2D42"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(200, 255, 255, 255))
            }
            isClickable = true
            setOnClickListener { onExit() }
        },
        FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP or Gravity.START).apply {
            setMargins(dp(12), dp(12), 0, 0)
        },
    )

    // Manual fallback: opens the keyboard even if the page's search field isn't detected.
    frame.addView(
        TextView(context).apply {
            text = "Cari"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#2B2D42"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(Color.argb(200, 255, 255, 255))
            }
            isClickable = true
            setOnClickListener { showKeyboard() }
        },
        FrameLayout.LayoutParams(dp(120), dp(52), Gravity.TOP or Gravity.END).apply {
            setMargins(0, dp(12), dp(12), 0)
        },
    )

    frame.addView(
        keyboard.view,
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM),
    )

    web.loadUrl(url)
    return frame
}

/** Shows a web page full-screen on the car display. */
class WebAppPresentation(
    context: Context,
    display: Display,
    private val url: String,
    private val onExit: () -> Unit,
) : Presentation(context, display) {

    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildWebContent(context, url, onExit) { web = it })
    }

    override fun onStop() {
        super.onStop()
        web?.apply {
            stopLoading()
            destroy()
        }
        web = null
    }
}
