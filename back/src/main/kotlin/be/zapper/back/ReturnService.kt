package be.zapper.back

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Holding Back in any app, or pressing it twice quickly, returns to Zapper. A normal press still goes back.
 * The second way is for a TV's own remote, which keeps a held Back for its own menu.
 * It is off until the user switches it on in the accessibility settings. This is an app of its own, because
 * Google Play Protect refuses to install a downloaded app that contains an accessibility service.
 */
class ReturnService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var returned = false
    private var lastPress = 0L
    private val returnToZapper = Runnable {
        returned = true
        packageManager.getLeanbackLaunchIntentForPackage(ZAPPER)?.let { startActivity(it) }
    }

    /** Switched on for the first time: go back to Zapper, so nobody has to find the way out of the settings. */
    override fun onServiceConnected() {
        val prefs = getSharedPreferences("service", MODE_PRIVATE)
        if (prefs.getBoolean("connected", false)) return
        prefs.edit().putBoolean("connected", true).apply()
        returnToZapper.run()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                returned = false
                if (event.eventTime - lastPress <= TWICE_MS) returnToZapper.run() else handler.postDelayed(returnToZapper, HOLD_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(returnToZapper)
                if (!returned && !event.isCanceled) {
                    lastPress = event.eventTime
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            }
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(returnToZapper)
        super.onDestroy()
    }

    private companion object {
        const val HOLD_MS = 600L

        /** From letting go of the first press to the second press. */
        const val TWICE_MS = 700L
        const val ZAPPER = "be.zapper.tv"
    }
}
