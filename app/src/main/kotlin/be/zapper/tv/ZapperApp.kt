package be.zapper.tv

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class ZapperApp : Application() {
    val guide by lazy { GuideRepository(this) }
    val settings by lazy { LinkSettings(this) }
    val updates by lazy { Updates(this) }

    override fun onCreate() {
        super.onCreate()
        val work = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("guide", ExistingPeriodicWorkPolicy.KEEP, work)
    }
}

/** Keeps the stored guide fresh while the app is closed, so it is there right away on the next start. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val refreshed = (applicationContext as ZapperApp).guide.refreshIfDue()
        return if (refreshed) Result.success() else Result.retry()
    }
}
