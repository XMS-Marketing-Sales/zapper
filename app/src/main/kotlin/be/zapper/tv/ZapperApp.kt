package be.zapper.tv

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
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
    val quickReturn by lazy { QuickReturn(this, updates) }
    private var startedActivities = 0

    /** Whether any screen of Zapper is showing. */
    val onScreen: Boolean get() = startedActivities > 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities--
                if (!onScreen) SilentUpdateWorker.schedule(this@ZapperApp)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        val work = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("guide", ExistingPeriodicWorkPolicy.KEEP, work)
    }
}

/** Keeps the stored guide fresh while the app is closed, so it is there right away on the next start. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ZapperApp
        val refreshed = app.guide.refreshIfDue()
        if (!app.onScreen) SilentUpdateWorker.schedule(app)
        return if (refreshed) Result.success() else Result.retry()
    }
}
