package be.zapper.core

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.PushbackInputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory

/** Streams an XMLTV file (plain or gzipped), keeping only Zapper's channels and the wanted period. */
object XmltvParser {
    private val TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")

    fun parse(input: InputStream, from: Long, to: Long): Guide {
        val handler = Handler(from, to)
        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
        factory.newSAXParser().parse(InputSource(unzip(input)), handler)
        return handler.guide()
    }

    fun parseTime(value: String): Long? =
        runCatching { OffsetDateTime.parse(value.trim(), TIME).toInstant().toEpochMilli() }.getOrNull()

    private fun unzip(input: InputStream): InputStream {
        val stream = PushbackInputStream(input.buffered(BUFFER), 2)
        val first = stream.read()
        val second = stream.read()
        if (second >= 0) stream.unread(second)
        if (first >= 0) stream.unread(first)
        return if (first == 0x1f && second == 0x8b) GZIPInputStream(stream, BUFFER) else stream
    }

    private const val BUFFER = 64 * 1024

    private class Handler(private val from: Long, private val to: Long) : DefaultHandler() {
        private val logos = HashMap<String, String>()
        private val programmes = HashMap<String, MutableList<Programme>>()

        private var channelId: String? = null
        private var programmeChannel: String? = null
        private var start = 0L
        private var stop = 0L
        private var title = ""
        private var description = ""
        private var image: String? = null
        private val categories = HashSet<String>()
        private var episode = ""
        private var year: Int? = null
        private var premiere = false
        private var text: StringBuilder? = null

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
            when (name(localName, qName)) {
                "channel" -> channelId = attributes.getValue("id")?.takeIf { it in Channels.guideIds }
                "programme" -> startProgramme(attributes)
                "icon" -> {
                    val url = attributes.getValue("src")?.let(::secureUrl) ?: return
                    val channel = channelId
                    if (channel != null) logos.putIfAbsent(channel, url)
                    else if (programmeChannel != null && image == null) image = url
                }
                "premiere" -> premiere = true
                "title", "desc", "category", "date", "episode-num" -> if (programmeChannel != null) text = StringBuilder()
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text?.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            when (name(localName, qName)) {
                "channel" -> channelId = null
                "title" -> takeText()?.let { if (title.isEmpty()) title = it }
                "desc" -> takeText()?.let { if (description.isEmpty()) description = it }
                "category" -> takeText()?.let { categories += it }
                "date" -> takeText()?.let { year = it.take(4).toIntOrNull() }
                "episode-num" -> takeText()?.let { if (episode.isEmpty()) episode = it }
                "programme" -> {
                    val channel = programmeChannel ?: return
                    if (title.isNotEmpty()) {
                        programmes.getOrPut(channel) { ArrayList() } += Programme(start, stop, title, description, image, kind(), year)
                    }
                    programmeChannel = null
                }
            }
        }

        private fun startProgramme(attributes: Attributes) {
            programmeChannel = null
            val id = attributes.getValue("channel")
            if (id !in Channels.guideIds) return
            start = attributes.getValue("start")?.let(::parseTime) ?: return
            stop = attributes.getValue("stop")?.let(::parseTime) ?: return
            if (stop <= start || stop <= from || start >= to) return
            programmeChannel = id
            title = ""
            description = ""
            image = null
            categories.clear()
            episode = ""
            year = null
            premiere = false
        }

        private fun kind(): Kind = when {
            "Documentary" in categories -> Kind.OTHER
            "Movie" in categories -> Kind.FILM
            "Series" in categories && categories.any { it in FICTION } && categories.none { it in NOT_FICTION } &&
                (premiere || FIRST_EPISODE.matches(episode)) -> Kind.NEW_SERIES
            else -> Kind.OTHER
        }

        private fun takeText(): String? = text?.toString()?.replace(WHITESPACE, " ")?.trim().also { text = null }

        fun guide() = Guide(
            Channels.all.mapNotNull { channel ->
                val ids = channel.guideIds
                val logo = ids.firstNotNullOfOrNull { logos[it] }
                // A source can list a channel twice, under an old and a new id: take the fullest one.
                val listing = ids.mapNotNull { programmes[it] }.maxByOrNull { list -> list.maxOf { it.stop } }
                if (logo == null && listing == null) null
                else channel.id to ChannelGuide(logo, withoutOverlaps(listing.orEmpty()))
            }.toMap(),
        )

        private fun withoutOverlaps(list: List<Programme>): List<Programme> {
            val result = ArrayList<Programme>(list.size)
            for (programme in list.sortedBy { it.start }) {
                if (result.isEmpty() || programme.start >= result.last().stop) result += programme
            }
            return result
        }
    }

    private val FICTION = setOf("Drama", "Crime drama", "Comedy drama", "Mystery", "Thriller", "Science fiction", "Fantasy", "Action")
    private val NOT_FICTION = setOf("Children", "Reality", "Soap", "Talk", "Game show")

    /** The first episode of a season, such as S2E1, S02E01 or E1. */
    private val FIRST_EPISODE = Regex("(S\\d+\\s*)?E0*1")
    private val WHITESPACE = Regex("\\s+")

    private fun name(localName: String?, qName: String?) = if (qName.isNullOrEmpty()) localName else qName

    /** Android blocks plain http; the image hosts also serve https. */
    private fun secureUrl(url: String): String? = when {
        url.endsWith("/nologo.png") -> null
        url.startsWith("http://") -> "https://" + url.removePrefix("http://")
        url.startsWith("https://") -> url
        else -> null
    }
}
