package be.zapper.tv

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** A newer version of Zapper, such as "v1.3". */
data class Update(val code: Long, val name: String)

/**
 * Finds newer releases of Zapper and hands them to Android's own installer, which asks the user to confirm.
 * Android only accepts an update that is signed with the same key as the installed app.
 */
class Updates(private val context: Context) {
    private val found = MutableStateFlow<Update?>(null)
    val available: StateFlow<Update?> = found.asStateFlow()

    /** Looks for a newer release. Returns false when that is not possible now. */
    suspend fun check(): Boolean {
        try {
            val version = JSONObject(withContext(Dispatchers.IO) { fetch("version.json") { it.bufferedReader().readText() } })
            val latest = Update(version.getLong("code"), version.getString("name"))
            found.value = latest.takeIf { it.code > installedCode() }
            return true
        } catch (e: IOException) {
            Log.w("Zapper", "Failed: update check", e)
        } catch (e: JSONException) {
            Log.w("Zapper", "Failed: update check, unexpected version file", e)
        }
        return false
    }

    /** Fetches Zapper's second app, for a trial version of Zapper from that same trial. */
    suspend fun downloadQuickReturn(): File {
        val source = withContext(Dispatchers.IO) {
            val trial = runCatching { JSONObject(fetch("version.json", BuildConfig.TRIAL) { it.bufferedReader().readText() }).getLong("code") }
            if (trial.getOrNull() == installedCode()) BuildConfig.TRIAL else BuildConfig.UPDATES
        }
        return download("zapper-terug.apk", source)
    }

    /** Fetches an app of the newest release. */
    suspend fun download(name: String = "zapper.apk", source: String = BuildConfig.UPDATES): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "updates/$name")
        file.parentFile?.mkdirs()
        fetch(name, source) { input -> file.outputStream().use { input.copyTo(it) } }
        file
    }

    /** Downloads the newest release and opens the installer. Returns false when either is impossible. */
    suspend fun install(): Boolean {
        try {
            val file = download()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
            return true
        } catch (e: IOException) {
            Log.w("Zapper", "Failed: update download", e)
        } catch (e: ActivityNotFoundException) {
            Log.w("Zapper", "Failed: no installer", e)
        }
        return false
    }

    /** The version that is installed now, such as "1.2.20". */
    val installedName: String get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    @Suppress("DEPRECATION")
    private fun installedCode(): Long = context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()

    private fun <T> fetch(name: String, source: String = BuildConfig.UPDATES, read: (InputStream) -> T): T {
        val connection = URL("$source/$name").openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

}
