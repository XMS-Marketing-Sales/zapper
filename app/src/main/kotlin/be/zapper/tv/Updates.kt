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
    private var checkedAt = 0L

    suspend fun checkIfDue() {
        val now = System.currentTimeMillis()
        if (now - checkedAt in 0 until CHECK_INTERVAL) return
        try {
            val version = JSONObject(withContext(Dispatchers.IO) { fetch("version.json") { it.bufferedReader().readText() } })
            val latest = Update(version.getLong("code"), version.getString("name"))
            found.value = latest.takeIf { it.code > installedCode() }
            checkedAt = now
        } catch (e: IOException) {
            Log.w("Zapper", "Failed: update check", e)
        } catch (e: JSONException) {
            Log.w("Zapper", "Failed: update check, unexpected version file", e)
        }
    }

    /** Downloads the newest release and opens the installer. Returns false when either is impossible. */
    suspend fun install(): Boolean {
        val file = File(context.cacheDir, "updates/zapper.apk")
        try {
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                fetch("zapper.apk") { input -> file.outputStream().use { input.copyTo(it) } }
            }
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

    private fun <T> fetch(name: String, read: (InputStream) -> T): T {
        val connection = URL("$LATEST/$name").openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val LATEST = "https://github.com/XMS-Marketing-Sales/zapper/releases/latest/download"
        const val CHECK_INTERVAL = 60 * 60_000L
    }
}
