package be.zapper.tv

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A streaming service whose titles Zapper can open directly. */
enum class StreamService(val id: String, val appName: String, val packageName: String) {
    NETFLIX("netflix", "Netflix", "com.netflix.ninja"),
    STREAMZ("streamz", "Streamz", "be.dpgmedia.streamz"),
}

/** A film or series in a streaming app. [links] are tried in order. */
data class StreamTitle(val service: StreamService, val title: String, val note: String, val links: List<String>)

/** The titles come from feed/titles.json in Zapper's own repository, so they change without a new app version. */
class StreamTitles(context: Context) {
    private val file = File(context.filesDir, "titles.json")

    suspend fun load(): List<StreamTitle> = withContext(Dispatchers.IO) {
        try {
            val text = download()
            parse(text).also { file.writeText(text) }
        } catch (e: IOException) {
            Log.w("Zapper", "Failed: streaming titles", e)
            stored()
        } catch (e: JSONException) {
            Log.w("Zapper", "Failed: streaming titles", e)
            stored()
        }
    }

    private fun stored() = runCatching { parse(file.readText()) }.getOrDefault(emptyList())

    private fun download(): String {
        val connection = URL(SOURCE).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(text: String): List<StreamTitle> {
        val titles = JSONObject(text).getJSONArray("titles")
        return (0 until titles.length()).map(titles::getJSONObject).mapNotNull { item ->
            val service = StreamService.entries.firstOrNull { it.id == item.getString("service") } ?: return@mapNotNull null
            val links = item.getJSONArray("links")
            StreamTitle(service, item.getString("title"), item.optString("note"), (0 until links.length()).map(links::getString))
        }
    }

    private companion object {
        const val SOURCE = "https://raw.githubusercontent.com/XMS-Marketing-Sales/zapper/main/feed/titles.json"
    }
}
