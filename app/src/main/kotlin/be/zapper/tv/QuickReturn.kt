package be.zapper.tv

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

enum class QuickReturnState { MISSING, OUTDATED, OFF, ON }

/**
 * The separate app "Zapper terug", which returns to Zapper when Back is held or pressed twice. Zapper fetches it from its
 * own releases and offers it to Android, which asks the user to confirm; the user then switches it on in
 * the TV's accessibility settings.
 */
class QuickReturn(private val context: Context, private val updates: Updates) {
    private val current = MutableStateFlow(read())
    val state: StateFlow<QuickReturnState> = current.asStateFlow()

    /** Whether to propose quick return on this start: once, and once more when a new version needs it. */
    fun shouldOffer(): Boolean {
        val prefs = context.getSharedPreferences("quick-return", Context.MODE_PRIVATE)
        if (state.value == QuickReturnState.ON || prefs.getInt("offered", 0) >= NEEDED) return false
        prefs.edit().putInt("offered", NEEDED).apply()
        return true
    }

    fun refresh() {
        current.value = read()
    }

    private fun read(): QuickReturnState {
        try {
            @Suppress("DEPRECATION")
            if (context.packageManager.getPackageInfo(PACKAGE, 0).versionCode < NEEDED) return QuickReturnState.OUTDATED
        } catch (_: PackageManager.NameNotFoundException) {
            return QuickReturnState.MISSING
        }
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return if (enabled.orEmpty().split(':').any { it.startsWith("$PACKAGE/") }) QuickReturnState.ON else QuickReturnState.OFF
    }

    /** Fetches the app and lets Android ask to install it. Returns false when that is impossible now. */
    suspend fun install(): Boolean {
        try {
            val file = updates.download("zapper-terug.apk")
            withContext(Dispatchers.IO) { offer(file) }
            return true
        } catch (e: IOException) {
            Log.w("Zapper", "Failed: quick return download", e)
        } catch (e: SecurityException) {
            Log.w("Zapper", "Failed: quick return install", e)
        }
        return false
    }

    private fun offer(file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(PACKAGE)
        installer.openSession(installer.createSession(params)).use { session ->
            session.openWrite("zapper-terug.apk", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val result = Intent(context, QuickReturnReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(context, 1, result, flags).intentSender)
        }
    }

    fun openSettings(): Boolean = try {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("Zapper", "Failed: no accessibility settings", e)
        false
    }

    companion object {
        const val PACKAGE = "be.zapper.back"

        /** The first version that also returns when Back is pressed twice. */
        private const val NEEDED = 40
    }
}

/** Shows Android's own question, and hears how the installation went. */
class QuickReturnReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        Log.i("Zapper", "Quick return: status $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        val app = context.applicationContext as ZapperApp
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION && app.onScreen) {
            @Suppress("DEPRECATION")
            val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        app.quickReturn.refresh()
    }
}
