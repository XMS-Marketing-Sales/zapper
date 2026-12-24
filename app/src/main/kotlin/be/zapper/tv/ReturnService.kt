package be.zapper.tv

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Optional: holding Back in any app returns to Zapper. A normal press still goes back.
 * It is off until the user switches it on in the accessibility settings.
 */
class ReturnService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var returned = false
    private val returnToZapper = Runnable {
        returned = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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

    companion object {
        private const val HOLD_MS = 600L

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            val own = ComponentName(context, ReturnService::class.java)
            return enabled.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}
