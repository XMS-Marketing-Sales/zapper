package be.zapper.tv

import android.content.Context
import android.util.Log
import be.zapper.core.Channel
import be.zapper.core.Channels
import be.zapper.core.ChannelGuide
import be.zapper.core.Guide
import be.zapper.core.GuideCodec
import be.zapper.core.LiveLinks
import be.zapper.core.LivePage
import be.zapper.core.XmltvParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class GuideState(
    val guide: Guide = Guide(),
    /** When the guide was last confirmed to be current; 0 when it never was. */
    val checkedAt: Long = 0,
    val loading: Boolean = false,
    val failed: Boolean = false,
    /** Which live page is on air for channels that have more than one, by channel id. */
    val livePages: Map<String, String> = emptyMap(),
) {
    fun livePage(channel: Channel): LivePage =
        channel.livePages.firstOrNull { it.slug == livePages[channel.id] } ?: channel.livePages.first()
}

/** The TV guide: stored on the device, refreshed from a main source with a backup source. */
class GuideRepository(context: Context) {
    private val prefs = context.getSharedPreferences("guide", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "guide.tsv")
    private val mutex = Mutex()
    private var loaded = false

    private val _state = MutableStateFlow(GuideState())
    val state: StateFlow<GuideState> = _state.asStateFlow()

    /** Returns false when neither source could be reached. */
    suspend fun refreshIfDue(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadStored()
            val age = System.currentTimeMillis() - _state.value.checkedAt
            if (age in 0 until REFRESH_MS && storedByThisVersion()) return@withLock true
            _state.update { it.copy(loading = true) }
            try {
                refresh()
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    /** Another version may know more channels, so its guide is not enough. */
    private fun storedByThisVersion() = prefs.getInt(VERSION, 0) == BuildConfig.VERSION_CODE

    private fun loadStored() {
        if (loaded) return
        loaded = true
        val guide = runCatching { file.takeIf { it.exists() }?.readText()?.let(GuideCodec::decode) }.getOrNull()
        val pages = Channels.all.filter { it.livePages.size > 1 }
            .mapNotNull { c -> prefs.getString(PAGE + c.id, null)?.let { c.id to it } }.toMap()
        _state.update {
            it.copy(
                guide = guide ?: Guide(),
                checkedAt = if (guide == null) 0 else prefs.getLong(CHECKED_AT, 0),
                livePages = pages,
            )
        }
    }

    private suspend fun refresh(): Boolean {
        val now = System.currentTimeMillis()
        val stored = _state.value.guide
        var reached = false
        var etag = prefs.getString(ETAG, null).takeIf { stored.channels.isNotEmpty() && storedByThisVersion() }
        var guide = stored
        attempt("main source") {
            val download = download(MAIN_SOURCE, etag, now)
            if (download != null) {
                guide = download.first
                etag = download.second
            }
            reached = true
        }
        if (guide.gaps(now).isNotEmpty()) {
            attempt("backup source") {
                download(BACKUP_SOURCE, null, now)?.let { guide = guide.filledFrom(it.first, now) }
                reached = true
            }
        }
        for (channel in Channels.all) {
            val id = channel.pickxId ?: continue
            var found = stored[channel]
            attempt("guide of ${channel.id}") {
                val text = read(PickxGuide.url(id, now - KEEP_PAST_MS, now + KEEP_AHEAD_MS))
                PickxGuide.parse(text).takeIf { it.isNotEmpty() }?.let { found = ChannelGuide(programmes = it) }
            }
            guide = Guide(guide.channels + (channel.id to found))
        }
        val pages = _state.value.livePages + currentLivePages()

        if (reached) {
            val temp = File(file.path + ".tmp")
            temp.writeText(GuideCodec.encode(guide))
            if (!temp.renameTo(file)) throw IOException("Could not store the guide")
        }
        prefs.edit().apply {
            if (reached) putLong(CHECKED_AT, now).putString(ETAG, etag).putInt(VERSION, BuildConfig.VERSION_CODE)
            pages.forEach { (id, slug) -> putString(PAGE + id, slug) }
        }.apply()
        _state.update {
            it.copy(guide = guide, checkedAt = if (reached) now else it.checkedAt, failed = !reached, livePages = pages)
        }
        return reached
    }

    /** Null when the source has not changed since [etag]. */
    private fun download(url: String, etag: String?, now: Long): Pair<Guide, String?>? {
        val connection = open(url)
        if (etag != null) connection.setRequestProperty("If-None-Match", etag)
        try {
            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> null
                HttpURLConnection.HTTP_OK -> {
                    val guide = connection.inputStream.use { XmltvParser.parse(it, now - KEEP_PAST_MS, now + KEEP_AHEAD_MS) }
                    if (guide.channels.values.all { it.programmes.isEmpty() }) throw IOException("No programmes in $url")
                    guide to connection.getHeaderField("ETag")
                }
                else -> throw IOException("HTTP $code for $url")
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun currentLivePages(): Map<String, String> {
        val result = HashMap<String, String>()
        for (channel in Channels.all.filter { it.livePages.size > 1 }) {
            attempt("live page of ${channel.id}") {
                channel.livePages.firstOrNull { page -> exists(LiveLinks.webPage(channel.service, page.slug)) }
                    ?.let { result[channel.id] = it.slug }
            }
        }
        return result
    }

    private fun read(url: String): String {
        val connection = open(url)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode} for $url")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun exists(url: String): Boolean {
        val connection = open(url)
        try {
            return connection.responseCode == HttpURLConnection.HTTP_OK
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Zapper/1.0 (Android TV)")
        setRequestProperty("Accept-Encoding", "identity")
    }

    private suspend fun attempt(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            kotlin.coroutines.coroutineContext.ensureActive()
            Log.w("Zapper", "Failed: $what", e)
        }
    }

    private companion object {
        const val MAIN_SOURCE = "https://epgshare01.online/epgshare01/epg_ripper_BE2.xml.gz"
        const val BACKUP_SOURCE = "https://raw.githubusercontent.com/firefly2008/kijkluister-epg/main/guide.xml.gz"
        const val HOUR = 3_600_000L
        const val REFRESH_MS = 3 * HOUR
        const val KEEP_PAST_MS = 24 * HOUR
        const val KEEP_AHEAD_MS = 72 * HOUR
        const val CHECKED_AT = "checkedAt"
        const val ETAG = "etag"
        const val VERSION = "version"
        const val PAGE = "page."
    }
}
