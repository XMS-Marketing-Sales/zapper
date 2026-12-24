package be.zapper.tv

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Installs a new version while Zapper is not on the screen. From Android 12 an app may update itself
 * without asking, once the user has allowed it to install apps, which Android asks at the first use of
 * the update button. When a TV asks for confirmation anyway, that button remains.
 */
class SilentUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ZapperApp
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || app.onScreen) return Result.success()
        if (!app.packageManager.canRequestPackageInstalls()) return Result.success()
        app.updates.check()
        val update = app.updates.available.value ?: return Result.success()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(REFUSED, 0) == update.code) return Result.success()
        try {
            val file = app.updates.download()
            if (!app.onScreen) withContext(Dispatchers.IO) { install(file, update.code) }
        } catch (e: IOException) {
            Log.w("Zapper", "Failed: silent update", e)
        } catch (e: SecurityException) {
            Log.w("Zapper", "Failed: silent update", e)
        }
        return Result.success()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun install(file: File, code: Long) {
        val installer = applicationContext.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(applicationContext.packageName)
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        installer.openSession(installer.createSession(params)).use { session ->
            session.openWrite("zapper.apk", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val result = Intent(applicationContext, SilentUpdateReceiver::class.java).putExtra(SilentUpdateReceiver.CODE, code)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            session.commit(PendingIntent.getBroadcast(applicationContext, 0, result, flags).intentSender)
        }
    }

    companion object {
        const val PREFS = "updates"
        const val REFUSED = "refused"

        /** Shortly after leaving Zapper, so that a quick look at another app is not disturbed. */
        fun schedule(context: Context) {
            val work = OneTimeWorkRequestBuilder<SilentUpdateWorker>().setInitialDelay(1, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniqueWork("update", ExistingWorkPolicy.REPLACE, work)
        }
    }
}

/** Hears how the silent update went. */
class SilentUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        Log.i("Zapper", "Silent update: status $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        if (status == PackageInstaller.STATUS_SUCCESS) return
        // This TV wants a confirmation: do not try this version again, the update button remains.
        context.getSharedPreferences(SilentUpdateWorker.PREFS, Context.MODE_PRIVATE).edit()
            .putLong(SilentUpdateWorker.REFUSED, intent.getLongExtra(CODE, 0)).apply()
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, 0)
            try {
                context.packageManager.packageInstaller.abandonSession(session)
            } catch (e: SecurityException) {
                Log.w("Zapper", "Failed: abandon update", e)
            }
        }
    }

    companion object {
        const val CODE = "code"
    }
}
