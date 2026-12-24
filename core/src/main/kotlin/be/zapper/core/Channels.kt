package be.zapper.core

/** One of the official broadcaster apps Zapper hands over to. */
enum class Service(val appName: String, val packageName: String) {
    VRT_MAX("VRT MAX", "be.vrt.vrtnu"),
    VTM_GO("VTM GO", "be.vmma.vtm.zenderapp"),
    PLAY("Play", "be.goplay.app"),
    FOCUS_WTV("Focus WTV +", "be.focuswtv.androidtv"),
}

/**
 * A live page on the broadcaster's own site. A channel can have several, because Play temporarily
 * swaps Play Reality for a seasonal channel; [name] overrides the channel name while it is active.
 */
data class LivePage(val slug: String, val name: String? = null)

data class Channel(
    val id: String,
    val name: String,
    val service: Service,
    val livePages: List<LivePage>,
    /** Ids in the guide sources, best first. */
    val guideIds: List<String>,
)

object Channels {
    val all: List<Channel> = listOf(
        channel("vrt1", "VRT 1", Service.VRT_MAX, "vrt1", "VRT.1.be", "VRT1.nl"),
        channel("canvas", "Canvas", Service.VRT_MAX, "vrt-canvas", "VRT.Canvas.HD.be", "CANVAS.be", "VRTCanvas.nl"),
        channel("ketnet", "Ketnet", Service.VRT_MAX, "ketnet", "Ketnet.be", "KETNET.be", "Ketnet.nl"),
        channel("vtm", "VTM", Service.VTM_GO, "vtm", "VTM.HD.be", "VTM.be", "VTM.nl"),
        channel("vtm2", "VTM 2", Service.VTM_GO, "vtm2", "VTM.2.be", "VTM2.be", "VTM2.nl"),
        channel("vtm3", "VTM 3", Service.VTM_GO, "vtm3", "VTM.3.be", "VTM3.be", "VTM3.nl"),
        channel("vtm4", "VTM 4", Service.VTM_GO, "vtm4", "VTM.4.be", "VTM4.nl"),
        channel("vtmgold", "VTM Gold", Service.VTM_GO, "vtm-gold", "VTM.GOLD.be"),
        channel("play", "Play", Service.PLAY, "play", "Play.be", "VIER.be", "Play4.nl"),
        channel("playfictie", "Play Fictie", Service.PLAY, "play-fictie", "Play.Fictie.be", "VIJF.be", "Play5.nl"),
        channel("playactie", "Play Actie", Service.PLAY, "play-actie", "Play.Actie.be", "ZES.be", "Play6.nl"),
        Channel(
            "playreality", "Play Reality", Service.PLAY,
            listOf(LivePage("play-reality"), LivePage("play-kerst", "Play Kerst")),
            listOf("Play.Reality.be"),
        ),
        channel("playcrime", "Play Crime", Service.PLAY, "play-crime"),
        channel("focuswtv", "Focus & WTV", Service.FOCUS_WTV, "tv-zone"),
    )

    val guideIds: Set<String> = all.flatMap { it.guideIds }.toSet()

    private fun channel(id: String, name: String, service: Service, slug: String, vararg guideIds: String) =
        Channel(id, name, service, listOf(LivePage(slug)), guideIds.toList())
}
