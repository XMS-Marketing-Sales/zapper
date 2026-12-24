package be.zapper.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Programmes worth a place in the films list; anything else is [OTHER]. */
enum class Kind { OTHER, FILM, NEW_SERIES }

data class Programme(
    val start: Long,
    val stop: Long,
    val title: String,
    val description: String = "",
    val imageUrl: String? = null,
    val kind: Kind = Kind.OTHER,
    val year: Int? = null,
) {
    fun isOnAt(now: Long) = now in start until stop

    fun progressAt(now: Long): Float =
        if (stop <= start) 0f else ((now - start).toFloat() / (stop - start)).coerceIn(0f, 1f)
}

data class ChannelGuide(val logoUrl: String? = null, val programmes: List<Programme> = emptyList()) {
    fun now(at: Long): Programme? = programmes.firstOrNull { it.isOnAt(at) }

    fun next(at: Long): Programme? = programmes.firstOrNull { it.start > at }

    /**
     * Programmes of a TV day. Late-night shows belong to the evening before, so a day runs from
     * 6:00 to 6:00; [dayOffset] 0 is the TV day that contains [at].
     */
    fun day(at: Long, dayOffset: Int, zone: ZoneId): List<Programme> {
        val date = tvDate(at, zone).plusDays(dayOffset.toLong())
        val from = date.atTime(DAY_START_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atTime(DAY_START_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
        return programmes.filter { it.stop > from && it.start < to }
    }

    companion object {
        const val DAY_START_HOUR = 6

        fun tvDate(at: Long, zone: ZoneId): LocalDate =
            Instant.ofEpochMilli(at).atZone(zone).minusHours(DAY_START_HOUR.toLong()).toLocalDate()
    }
}

/** A film or new series in the guide. */
data class Pick(val channel: Channel, val programme: Programme, val tomorrow: Boolean)

/** Guide data for Zapper's channels, keyed by [Channel.id]. */
data class Guide(val channels: Map<String, ChannelGuide> = emptyMap()) {
    operator fun get(channel: Channel): ChannelGuide = channels[channel.id] ?: EMPTY

    /** Films and new series that are on now or start before the end of the next TV day, in order of time. */
    fun picks(at: Long, zone: ZoneId): List<Pick> = Channels.all.flatMap { channel ->
        (0..1).flatMap { offset ->
            this[channel].day(at, offset, zone)
                .filter { it.kind != Kind.OTHER && it.stop > at }
                .map { Pick(channel, it, tomorrow = offset == 1) }
        }.distinctBy { it.programme.start }
    }.sortedBy { it.programme.start }

    /** Channels with a source that has nothing on at [at]; those are worth asking the backup source for. */
    fun gaps(at: Long): List<Channel> =
        Channels.all.filter { it.guideIds.isNotEmpty() && this[it].now(at) == null }

    /** Takes [other]'s data for channels where this guide has nothing on at [at] but [other] does. */
    fun filledFrom(other: Guide, at: Long): Guide {
        val merged = channels.toMutableMap()
        for (channel in gaps(at)) {
            val candidate = other[channel]
            if (candidate.now(at) != null) {
                merged[channel.id] = candidate.copy(logoUrl = this[channel].logoUrl ?: candidate.logoUrl)
            }
        }
        return Guide(merged)
    }

    private companion object {
        val EMPTY = ChannelGuide()
    }
}
