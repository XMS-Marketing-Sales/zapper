package be.zapper.back

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import android.widget.TextView

/**
 * A small window over a live app that has the focus, so that the next press of the remote comes here, whichever
 * remote it is. Back calls [onBack]. With any other key the viewer wants the app itself: the window gives the
 * focus and that key to the app, and only takes the focus again once the app has not been used for a while.
 */
class BackCatcher(private val service: AccessibilityService, private val handler: Handler, private val onBack: () -> Unit) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private var window: FrameLayout? = null
    private val params = LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_ALT_FOCUSABLE_IM, PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.BOTTOM or Gravity.END
        title = "Zapper"
    }
    private val hideHint = Runnable { window?.getChildAt(0)?.alpha = 0f }
    private val takeFocus = Runnable { setFocusable(true) }

    fun start() {
        stop()
        params.flags = params.flags and LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        val view = KeyWindow(service).apply { addView(hint(context)) }
        windows.addView(view, params)
        window = view
        handler.postDelayed(hideHint, HINT_MS)
    }

    fun stop() {
        handler.removeCallbacks(hideHint)
        handler.removeCallbacks(takeFocus)
        window?.let(windows::removeViewImmediate)
        window = null
    }

    /** The viewer moves around in the app, so leave the keys to the app for longer. */
    fun onAppUsed() {
        if (window == null || params.flags and LayoutParams.FLAG_NOT_FOCUSABLE == 0) return
        handler.removeCallbacks(takeFocus)
        handler.postDelayed(takeFocus, IDLE_MS)
    }

    private fun setFocusable(focusable: Boolean) {
        val view = window ?: return
        params.flags = if (focusable) params.flags and LayoutParams.FLAG_NOT_FOCUSABLE.inv() else params.flags or LayoutParams.FLAG_NOT_FOCUSABLE
        windows.updateViewLayout(view, params)
    }

    private fun giveToApp(keyCode: Int) {
        hideHint.run()
        setFocusable(false)
        onAppUsed()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val action = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> AccessibilityService.GLOBAL_ACTION_DPAD_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> AccessibilityService.GLOBAL_ACTION_DPAD_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> AccessibilityService.GLOBAL_ACTION_DPAD_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> AccessibilityService.GLOBAL_ACTION_DPAD_RIGHT
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> AccessibilityService.GLOBAL_ACTION_DPAD_CENTER
            else -> return
        }
        handler.postDelayed({ service.performGlobalAction(action) }, FOCUS_CHANGE_MS)
    }

    private fun hint(context: Context) = TextView(context).apply {
        val unit = resources.displayMetrics.density
        text = context.getString(R.string.back_hint)
        textSize = 18f
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(0xE6121722.toInt())
            cornerRadius = 10 * unit
        }
        setPadding((18 * unit).toInt(), (10 * unit).toInt(), (18 * unit).toInt(), (10 * unit).toInt())
    }

    private inner class KeyWindow(context: Context) : FrameLayout(context) {
        init {
            val margin = (28 * resources.displayMetrics.density).toInt()
            setPadding(margin, margin, margin, margin)
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    Log.i("Zapper", "Back: to Zapper")
                    onBack()
                }
            } else if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                Log.i("Zapper", "Key ${event.keyCode}: to the app")
                giveToApp(event.keyCode)
            }
            return true
        }
    }

    private companion object {
        const val HINT_MS = 6_000L
        const val IDLE_MS = 30_000L
        const val FOCUS_CHANGE_MS = 150L
    }
}
