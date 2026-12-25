package be.zapper.back

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Returns to Zapper with the remote. In a live app that Zapper opened, the first press of Back does it, see
 * [BackCatcher]. In any other app, holding Back or pressing it twice quickly does; a normal press still goes back.
 * It is off until the user switches it on in the accessibility settings. This is an app of its own, because
 * Google Play Protect refuses to install a downloaded app that contains an accessibility service.
 */
class ReturnService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val catcher by lazy { BackCatcher(this, handler, ::openZapper) }
    private var returned = false
    private var lastPress = 0L

    /** Whether Zapper is on the screen, so that the next app is one it opened. */
    private var inZapper = false
    private val returnToZapper = Runnable {
        returned = true
        openZapper()
    }

    private fun openZapper() {
        packageManager.getLeanbackLaunchIntentForPackage(ZAPPER)?.let { startActivity(it) }
    }

    /** Switched on for the first time: go back to Zapper, so nobody has to find the way out of the settings. */
    override fun onServiceConnected() {
        val prefs = getSharedPreferences("service", MODE_PRIVATE)
        if (prefs.getBoolean("connected", false)) return
        prefs.edit().putBoolean("connected", true).apply()
        openZapper()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val app = event.packageName?.toString() ?: return
        if (app == packageName || app == SYSTEM_UI) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (app in LIVE_APPS) catcher.onAppUsed()
            return
        }
        when (app) {
            ZAPPER -> {
                inZapper = true
                catcher.stop()
            }
            in LIVE_APPS -> {
                if (inZapper) catcher.start()
                inZapper = false
            }
            else -> {
                inZapper = false
                catcher.stop()
            }
        }
    }

    /** Only keys of a remote that is paired with this device come here, not those of a TV over HDMI. */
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

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(returnToZapper)
        catcher.stop()
        super.onDestroy()
    }

    private companion object {
        const val HOLD_MS = 600L

        /** From letting go of the first press to the second press. */
        const val TWICE_MS = 700L
        const val ZAPPER = "be.zapper.tv"
        const val SYSTEM_UI = "com.android.systemui"
        val LIVE_APPS = setOf("be.vrt.vrtnu", "be.vmma.vtm.zenderapp", "be.goplay.app")
    }
}
