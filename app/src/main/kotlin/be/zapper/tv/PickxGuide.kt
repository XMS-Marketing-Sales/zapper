package be.zapper.tv

import be.zapper.core.Programme
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** The public TV guide of Proximus Pickx, which also lists the regional channels. */
object PickxGuide {
    private const val SOURCE = "https://api.prod-ntvbe.tvapi-web.pickx.be/AGL/1.5/A/NLD/WEB/PXS/TRAY/EPG"

    fun url(channel: Int, from: Long, to: Long) =
        "$SOURCE?filter_startTime=$from&filter_endTime=$to&filter_channelIds=$channel&metasubset=epg_small"

    fun parse(text: String): List<Programme> = try {
        val channels = JSONObject(text).getJSONObject("resultObj").getJSONArray("containers")
        val items = channels.optJSONObject(0)?.optJSONArray("containers")
        (0 until (items?.length() ?: 0)).map { items!!.getJSONObject(it).getJSONObject("metadata") }.map { item ->
            val description = listOf(item.optString("episodeTitle"), item.optString("longDescription"))
                .filter { it.any(Char::isLetterOrDigit) }.distinct().joinToString("\n")
            Programme(item.getLong("airingStartTime"), item.getLong("airingEndTime"), item.getString("title").trim(), description)
        }.sortedBy { it.start }
    } catch (e: JSONException) {
        throw IOException("Unexpected guide data", e)
    }
}
