package be.zapper.back

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Holding Back in any app returns to Zapper. A normal press still goes back.
 * It is off until the user switches it on in the accessibility settings. This is an app of its own, because
 * Google Play Protect refuses to install a downloaded app that contains an accessibility service.
 */
class ReturnService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var returned = false
    private val returnToZapper = Runnable {
        returned = true
        packageManager.getLeanbackLaunchIntentForPackage(ZAPPER)?.let { startActivity(it) }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                returned = false
                handler.postDelayed(returnToZapper, HOLD_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(returnToZapper)
                if (!returned && !event.isCanceled) performGlobalAction(GLOBAL_ACTION_BACK)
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
        const val ZAPPER = "be.zapper.tv"
    }
}
