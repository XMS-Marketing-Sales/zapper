package be.zapper.tv

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import java.text.Collator
import java.util.Locale

/** A TV app on this device. [image] is its wide TV banner, or its icon when it has none. */
data class InstalledApp(val packageName: String, val name: String, val image: Drawable?, val wide: Boolean)

/** All apps that show up on the TV's own home screen, except Zapper, by name. */
fun installedApps(context: Context): List<InstalledApp> {
    val packages = context.packageManager
    val tvApps = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
    return packages.queryIntentActivities(tvApps, 0)
        .map { it.activityInfo }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map { activity ->
            val banner = runCatching { activity.loadBanner(packages) }.getOrNull()
            InstalledApp(
                packageName = activity.packageName,
                name = activity.applicationInfo.loadLabel(packages).toString(),
                image = banner ?: runCatching { activity.loadIcon(packages) }.getOrNull(),
                wide = banner != null,
            )
        }
        .sortedWith(compareBy(Collator.getInstance(Locale.forLanguageTag("nl-BE"))) { it.name })
}
