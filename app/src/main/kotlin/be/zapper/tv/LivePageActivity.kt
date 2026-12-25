package be.zapper.tv

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import be.zapper.core.LivePage

/**
 * Shows a broadcaster's own public live page, with its own player, cookie choices and adverts, for
 * channels without a TV app. A script (assets/player.js) refuses optional cookies, starts the player
 * and keeps its sound on; once it plays, it is asked to go full screen, as if its full screen button
 * was pressed. A curtain hides the page meanwhile. Any arrow key, or a page where this does not
 * work, shows the page with a pointer that the remote moves.
 */
class LivePageActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var pointer: PointerView
    private lateinit var hint: TextView
    private var fullScreen: View? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null
    private var script = ""
    private var seenFor = 0
    private var attempts = 0
    private var signingIn = false
    private lateinit var curtain: TextView

    private val hidePointer = Runnable { if (fullScreen != null) pointer.visibility = View.GONE }

    private val openCurtain = Runnable { curtain.visibility = View.GONE }

    private val lookForPlayer = object : Runnable {
        override fun run() {
            if (fullScreen != null || attempts >= FULL_SCREEN_ATTEMPTS) return
            // Older web views cannot add the script to every page by themselves.
            web.evaluateJavascript("$script\nwindow.__zapperPlayer(false)") { ready ->
                seenFor = if (ready == "true") seenFor + 1 else 0
                if (seenFor >= SECONDS_BEFORE_FULL_SCREEN && fullScreen == null) {
                    attempts++
                    seenFor = 0
                    // A page may only go full screen in response to a key or tap, so give it a key first.
                    web.requestFocus()
                    web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_F9))
                    web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_F9))
                    web.evaluateJavascript("__zapperPlayer(true)", null)
                }
            }
            web.evaluateJavascript("window.__zapperSignIn && __zapperSignIn()") { onSignIn(it == "true") }
            handler.postDelayed(this, 1000)
        }
    }

    /** The viewer signs in on the site itself, once; the web view keeps the session. */
    private fun onSignIn(asked: Boolean) {
        if (asked == signingIn) return
        signingIn = asked
        handler.removeCallbacks(openCurtain)
        if (asked) {
            hint.text = SIGN_IN_HINT
            openCurtain.run()
        } else {
            hint.text = HINT
            attempts = 0
            curtain.visibility = View.VISIBLE
            handler.postDelayed(openCurtain, CURTAIN_MS)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(URL)
        if (url == null) return finish()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        web = try {
            WebView(this)
        } catch (_: RuntimeException) {
            // Some TVs have no web view, or it is being updated.
            Toast.makeText(this, "Deze tv kan de website niet tonen", Toast.LENGTH_LONG).show()
            return finish()
        }
        pointer = PointerView(this)
        hint = TextView(this).apply {
            text = HINT
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundColor(0xDD0B0E14.toInt())
            setPadding(28, 14, 28, 14)
        }
        root.addView(web)
        root.addView(hint, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        root.addView(pointer)
        val player = intent.getStringExtra(PLAYER)
        curtain = TextView(this).apply {
            text = "${intent.getStringExtra(NAME)} wordt gestart…"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFF0B0E14.toInt())
            visibility = if (player == null) View.GONE else View.VISIBLE
        }
        root.addView(curtain, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)

        // Lets a player that fails on one TV be examined from a computer, only where the owner allowed that.
        // ADB_ENABLED stays off with wireless debugging alone.
        val developer = listOf(Settings.Global.ADB_ENABLED, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)
            .any { Settings.Global.getInt(contentResolver, it, 0) == 1 }
        if (developer) WebView.setWebContentsDebuggingEnabled(true)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }
        val host = Uri.parse(url).host.orEmpty()
        web.webViewClient = PageClient(host.removePrefix("www."))
        web.webChromeClient = PageChrome()
        script = assets.open("player.js").bufferedReader().use { it.readText() }
            .replace("__SELECTOR__", player.orEmpty())
            .replace("__VOLUME__", intent.getFloatExtra(VOLUME, 1f).toString())
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, script, setOf("*"))
        }
        web.loadUrl(url)
        if (player != null) handler.postDelayed(lookForPlayer, 1000)
        handler.postDelayed(openCurtain, CURTAIN_MS)
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.onResume()
    }

    override fun onPause() {
        if (::web.isInitialized) web.onPause()
        // Otherwise a session that was just started could be lost when the TV goes off.
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::web.isInitialized) {
            root.removeAllViews()
            web.destroy()
        }
        super.onDestroy()
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        if (::curtain.isInitialized && curtain.visibility == View.VISIBLE && event.keyCode in POINTER_KEYS) {
            if (down) openCurtain.run()
            return true
        }
        // The page itself shows an ordinary keyboard focus we do not want, so no key reaches it.
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) move(-1, 0, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) move(1, 0, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_UP -> if (down) move(0, -1, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) move(0, 1, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (down && event.repeatCount == 0) tap()
            // Without this, the web view uses Back to leave full screen instead of returning to Zapper.
            KeyEvent.KEYCODE_BACK -> if (!down && !event.isCanceled) finish()
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun showPointer(): Boolean {
        handler.removeCallbacks(hidePointer)
        handler.postDelayed(hidePointer, 4000)
        val hidden = pointer.visibility != View.VISIBLE
        pointer.visibility = View.VISIBLE
        return hidden
    }

    private fun move(dx: Int, dy: Int, repeats: Int) {
        if (showPointer()) return
        val step = root.height / 60f * (1 + repeats.coerceAtMost(12) / 3f)
        val y = pointer.y0 + dy * step
        pointer.moveTo((pointer.x0 + dx * step).coerceIn(0f, root.width - 1f), y.coerceIn(0f, root.height - 1f))
        if (fullScreen == null && (y < 0 || y > root.height)) web.scrollBy(0, (dy * step * 2).toInt())
    }

    private fun tap() {
        showPointer()
        val target = fullScreen ?: web
        val at = SystemClock.uptimeMillis()
        for ((action, time) in listOf(MotionEvent.ACTION_DOWN to at, MotionEvent.ACTION_UP to at + 60)) {
            val event = MotionEvent.obtain(at, time, action, pointer.x0, pointer.y0, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            target.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    private fun closeWith(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    private inner class PageClient(private val site: String) : WebViewClient() {
        /**
         * Stays on the broadcaster's site: adverts and links to other sites do not open. A site may
         * take a first visitor past its own sign-in or privacy server and back, as Trends does.
         */
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame || (request.isRedirect && request.url.scheme == "https")) return false
            val host = request.url.host.orEmpty()
            Log.i("Zapper", "Leaves the site for $host")
            return request.url.scheme != "https" || (host != site && !host.endsWith(".$site"))
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            seenFor = 0
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) closeWith("De website van de zender is niet bereikbaar")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            closeWith("De website van de zender is gestopt, probeer opnieuw")
            return true
        }
    }

    private inner class PageChrome : WebChromeClient() {
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            fullScreen?.let(root::removeView)
            fullScreen = view
            fullScreenCallback = callback
            root.addView(view, 1, FrameLayout.LayoutParams(MATCH, MATCH))
            hint.visibility = View.GONE
            handler.postDelayed(openCurtain, 500)
            pointer.visibility = View.GONE
        }

        /** No placeholder picture while a video is loading. */
        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

        override fun onHideCustomView() {
            fullScreen?.let(root::removeView)
            fullScreen = null
            fullScreenCallback?.onCustomViewHidden()
            fullScreenCallback = null
            hint.visibility = View.VISIBLE
            pointer.visibility = View.VISIBLE
        }

        /** Only lets a player use the TV's own copy protection; never the camera or microphone. */
        override fun onPermissionRequest(request: PermissionRequest) {
            val protectedMedia = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
            if (protectedMedia in request.resources) request.grant(arrayOf(protectedMedia)) else request.deny()
        }
    }

    private class PointerView(context: Context) : View(context) {
        var x0 = -1f
            private set
        var y0 = -1f
            private set
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFB627.toInt() }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 3f * resources.displayMetrics.density / 2
        }

        fun moveTo(x: Float, y: Float) {
            x0 = x
            y0 = y
            invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            if (x0 < 0) moveTo(w / 2f, h / 2f)
        }

        override fun onDraw(canvas: Canvas) {
            val radius = height / 70f
            canvas.drawCircle(x0, y0, radius, fill)
            canvas.drawCircle(x0, y0, radius, ring)
        }
    }

    companion object {
        private const val URL = "url"
        private const val PLAYER = "player"
        private const val VOLUME = "volume"
        private const val NAME = "name"
        private const val SECONDS_BEFORE_FULL_SCREEN = 3
        private const val FULL_SCREEN_ATTEMPTS = 4
        private const val HINT = "Pijltjes: aanwijzer    OK: klikken    Terug: naar Zapper"
        private const val SIGN_IN_HINT =
            "Eén keer inloggen: ga met de pijltjes naar een vak en druk OK om te typen    Terug: naar Zapper"
        private const val CURTAIN_MS = 25_000L
        private val POINTER_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
        )
        private const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT
        private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT

        fun intent(context: Context, name: String, page: LivePage): Intent = Intent(context, LivePageActivity::class.java)
            .putExtra(NAME, name)
            .putExtra(URL, page.slug)
            .putExtra(PLAYER, page.player)
            .putExtra(VOLUME, page.volume)
    }
}
