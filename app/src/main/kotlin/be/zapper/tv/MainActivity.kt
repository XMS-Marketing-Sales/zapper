package be.zapper.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import be.zapper.tv.ui.ZapperUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ZapperApp
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    val reached = app.guide.refreshIfDue()
                    delay(if (reached) 15 * MINUTE else MINUTE)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    app.updates.check()
                    delay(60 * MINUTE)
                }
            }
        }
        setContent { ZapperUi(app.guide, app.updates, app.quickReturn, app.settings, ChannelOpener(this, app.settings)) }
    }

    override fun onResume() {
        super.onResume()
        (application as ZapperApp).quickReturn.refresh()
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
