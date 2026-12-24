package be.zapper.core

/** Compact text format for the locally kept guide: one line per channel or programme, tab separated. */
object GuideCodec {
    private const val HEADER = "zapper-guide-2"

    fun encode(guide: Guide): String = buildString {
        appendLine(HEADER)
        for ((id, channel) in guide.channels) {
            appendLine("C\t$id\t${clean(channel.logoUrl.orEmpty())}")
            for (p in channel.programmes) {
                appendLine("P\t${p.start}\t${p.stop}\t${clean(p.title)}\t${clean(p.description)}\t${clean(p.imageUrl.orEmpty())}\t${p.kind}\t${p.year ?: ""}")
            }
        }
    }

    /** Null when the text is not a guide in the current format. */
    fun decode(text: String): Guide? {
        val lines = text.lineSequence().iterator()
        if (!lines.hasNext() || lines.next() != HEADER) return null
        val channels = LinkedHashMap<String, ChannelGuide>()
        var id: String? = null
        var logo: String? = null
        var programmes = ArrayList<Programme>()
        fun flush() {
            id?.let { channels[it] = ChannelGuide(logo, programmes) }
        }
        for (line in lines) {
            val f = line.split('\t')
            if (f[0] == "C" && f.size == 3) {
                flush()
                id = f[1]
                logo = f[2].ifEmpty { null }
                programmes = ArrayList()
            } else if (f[0] == "P" && f.size == 8) {
                val start = f[1].toLongOrNull() ?: continue
                val stop = f[2].toLongOrNull() ?: continue
                val kind = Kind.entries.firstOrNull { it.name == f[6] } ?: Kind.OTHER
                programmes += Programme(start, stop, f[3], f[4], f[5].ifEmpty { null }, kind, f[7].toIntOrNull())
            }
        }
        flush()
        return Guide(channels)
    }

    private fun clean(value: String) = value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
}
