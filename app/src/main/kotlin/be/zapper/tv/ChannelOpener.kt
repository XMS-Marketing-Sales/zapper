package be.zapper.tv

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import be.zapper.core.Channel
import be.zapper.core.LinkOption
import be.zapper.core.LiveLinks
import be.zapper.core.LivePage
import be.zapper.core.Service

enum class OpenResult { LIVE_LINK, APP_ONLY, NOT_INSTALLED }

/** Remembers which kind of link works best for each app on this TV. */
class LinkSettings(context: Context) {
    private val prefs = context.getSharedPreferences("links", Context.MODE_PRIVATE)

    fun preferred(service: Service): String? = prefs.getString(service.name, null)

    fun prefer(service: Service, optionId: String) = prefs.edit().putString(service.name, optionId).apply()
}

class ChannelOpener(private val context: Context, private val settings: LinkSettings) {

    fun open(channel: Channel, page: LivePage): OpenResult {
        val service = channel.service
        if (service == Service.WEBSITE) {
            context.startActivity(LivePageActivity.intent(context, page))
            return OpenResult.LIVE_LINK
        }
        if (!isInstalled(service)) return OpenResult.NOT_INSTALLED
        for (option in LiveLinks.attempts(service, page.slug, settings.preferred(service))) {
            val uri = option.uri
            if (uri != null && start(viewIntent(service, uri))) return OpenResult.LIVE_LINK
        }
        return if (startApp(service.packageName)) OpenResult.APP_ONLY else OpenResult.NOT_INSTALLED
    }

    /** Opens exactly this link, so it can be tried out. Returns false when the app does not accept it. */
    fun tryOption(service: Service, option: LinkOption): Boolean =
        option.uri?.let { start(viewIntent(service, it)) } ?: startApp(service.packageName)

    fun isInstalled(service: Service): Boolean = try {
        context.packageManager.getPackageInfo(service.packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun openStore(service: Service): Boolean =
        start(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${service.packageName}"))) ||
            start(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${service.packageName}")))

    fun openAccessibilitySettings(): Boolean = start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    private fun viewIntent(service: Service, uri: String) =
        Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(service.packageName)

    fun startApp(packageName: String): Boolean {
        val packages = context.packageManager
        val intent = packages.getLeanbackLaunchIntentForPackage(packageName)
            ?: packages.getLaunchIntentForPackage(packageName)
            ?: return false
        return start(intent)
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
