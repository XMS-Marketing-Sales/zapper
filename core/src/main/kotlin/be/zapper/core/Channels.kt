package be.zapper.core

/** Where a channel opens: an official broadcaster app, or [WEBSITE] for channels without a TV app. */
enum class Service(val appName: String, val packageName: String) {
    VRT_MAX("VRT MAX", "be.vrt.vrtnu"),
    VTM_GO("VTM GO", "be.vmma.vtm.zenderapp"),
    PLAY("Play", "be.goplay.app"),
    RAKUTEN("Rakuten TV", "tv.wuaki.apptv"),
    PLEX("Plex", "com.plexapp.android"),
    DAZN("DAZN", "com.dazn"),
    WEBSITE("de website van de zender", ""),
}

/**
 * A live page on the broadcaster's own site. A channel can have several, because Play temporarily
 * swaps Play Reality for a seasonal channel; [name] and [logoUrl] override those of the channel while it is active.
 * For [Service.WEBSITE] the [slug] is the full address and [player] the CSS selector of its player,
 * or null when a video has to be picked first; [volume] turns down a stream that is louder than the others.
 */
data class LivePage(val slug: String, val name: String? = null, val player: String? = null, val volume: Float = 1f, val logoUrl: String? = null)

data class Channel(
    val id: String,
    val name: String,
    val service: Service,
    val livePages: List<LivePage>,
    /** Ids in the guide sources, best first. */
    val guideIds: List<String>,
    /** Shown instead of the programme for channels without guide data. */
    val info: String? = null,
    /** The logo on the broadcaster's own site, for channels whose logo in the guide is missing or outdated. */
    val logoUrl: String? = null,
    /** Number in the Pickx guide, for channels that are missing from the other sources. */
    val pickxId: Int? = null,
)

object Channels {
    private const val FOCUS_WTV_IMAGES = "https://focus-wtv.be/public/_980xAUTO_crop_center-center_none"
    private const val THEMAX_IMAGES = "https://themaxassets.tv2zcdn2.com/images"

    /** Made for a dark background. */
    const val PLAY_IMAGES = "https://assets.play.tv"

    val all: List<Channel> = listOf(
        channel("vrt1", "VRT 1", Service.VRT_MAX, "vrt1", "VRT.1.be", "VRT1.nl"),
        channel("canvas", "Canvas", Service.VRT_MAX, "vrt-canvas", "VRT.Canvas.HD.be", "CANVAS.be", "VRTCanvas.nl"),
        channel("ketnet", "Ketnet", Service.VRT_MAX, "ketnet", "Ketnet.be", "KETNET.be", "Ketnet.nl"),
        channel("vtm", "VTM", Service.VTM_GO, "vtm", "VTM.HD.be", "VTM.be", "VTM.nl"),
        channel("vtm2", "VTM 2", Service.VTM_GO, "vtm2", "VTM.2.be", "VTM2.be", "VTM2.nl"),
        channel("vtm3", "VTM 3", Service.VTM_GO, "vtm3", "VTM.3.be", "VTM3.be", "VTM3.nl"),
        channel("vtm4", "VTM 4", Service.VTM_GO, "vtm4", "VTM.4.be", "VTM4.nl"),
        channel("vtmgold", "VTM Gold", Service.VTM_GO, "vtm-gold", "VTM.GOLD.be"),
        channel("play", "Play", Service.PLAY, "play", "Play.be", "VIER.be", "Play4.nl")
            .copy(logoUrl = "$PLAY_IMAGES/2025-10/playtrans-t3if5v-t43zd5.png"),
        channel("playfictie", "Play Fictie", Service.PLAY, "play-fictie", "Play.Fictie.be", "VIJF.be", "Play5.nl")
            .copy(logoUrl = "$PLAY_IMAGES/2025-10/playfictie-t3pn7m-1-t3thia-t43zfp.png"),
        channel("playactie", "Play Actie", Service.PLAY, "play-actie", "Play.Actie.be", "ZES.be", "Play6.nl")
            .copy(logoUrl = "$PLAY_IMAGES/2025-10/playactie-t3pn8c-1-t3thim-t43zh5.png"),
        Channel(
            "playreality", "Play Reality", Service.PLAY,
            listOf(LivePage("play-reality"), LivePage("play-kerst", "Play Kerst", logoUrl = "$PLAY_IMAGES/2026-11/play-kerst2026programmalogo1800x100095-tp61fj.png")),
            listOf("Play.Reality.be"),
        ),
        channel("playcrime", "Play Crime", Service.PLAY, "play-crime")
            .copy(logoUrl = "$PLAY_IMAGES/2025-10/playcrime-t3pnae-1-t3thhx-t43zn8.png", pickxId = 1278),
        website("trendsz", "Trends Z", "https://trends.knack.be/trends-z/", "[id^=bb-channel]", "Trends.Z.be"),
        website("tvoost", "TV Oost", "https://www.tvoost.be/live", ".tvo-live")
            .copy(logoUrl = "https://www.tvoost.be/static/img/tvoost-logo.png", pickxId = 1123),
        website("avs", "AVS", "https://avs.be/avs-nieuws", "iframe[src*=clevercast]")
            .copy(logoUrl = "https://avs.be/public/transforms/import/_1200x630_crop_center-center_82_none_ns/AVS-logo.jpg", pickxId = 1116),
        website("ring", "Ring", "https://www.ringtv.be/kijk-ring", ".shaka-container")
            .copy(info = "Doorlopend de recentste programma's", logoUrl = "https://www.ringtv.be/themes/custom/ringtv/dist/img/favicons/apple-touch-icon.png"),
        website("bruzz", "BRUZZ", "https://www.bruzz.be/live/popup/#/bruzz/watch", ".video-player iframe")
            .copy(logoUrl = "https://www.bruzz.be/themes/custom/drupack/favicons/apple-touch-icon.png", pickxId = 1013),
        // Not live: its programmes on demand, on the free platform of the Flemish theme channels.
        website("plattelandstv", "PlattelandsTv", "https://www.themax.be/content-partner/plattelands-tv", "#video-player")
            .copy(info = "Programma's via Themax, met een Themax-account", logoUrl = "$THEMAX_IMAGES/2e0d3d1c679cad231833eebb982d50a172c864a8_sm.webp"),
        website("dobbit", "Dobbit TV", "https://www.themax.be/content-partner/dobbit", "#video-player")
            .copy(info = "Programma's via Themax, met een Themax-account", logoUrl = "$THEMAX_IMAGES/c307c889bc7068a98b55a35e89179e5055646dd7_sm.webp"),
        website("ment", "MENT", "https://www.themax.be/content-partner/ment", "#video-player")
            .copy(info = "Programma's via Themax, met een Themax-account", logoUrl = "$THEMAX_IMAGES/9aae3b43f30d54ba53b17b47dd34d6441c18a216_sm.webp"),
        website("sportmaxx", "SportMaxx", "https://www.themax.be/content-partner/sportmaxx", "#video-player")
            .copy(info = "Programma's via Themax, met een Themax-account", logoUrl = "$THEMAX_IMAGES/0416285389b0ce41c9e3f02d31b4fd1ad7806d09_sm.webp"),
        website("foodchannel", "Food Channel", "https://www.themax.be/content-partner/food-channel-2", "#video-player")
            .copy(info = "Programma's via Themax, met een Themax-account", logoUrl = "$THEMAX_IMAGES/f0574e53ef90a34eeef66249b28a170ee294d80f_sm.webp"),
        website("themax", "Themax", "https://www.themax.be/home", null)
            .copy(info = "Op aanvraag, met een Themax-account", logoUrl = "https://www.themax.be/branding/theme/assets/dynamic_assets/logo-lbg.png"),
        website("focus", "Focus", "https://focus-wtv.be/focus-live", ".Livestream-item iframe").run {
            // Measured some 4 dB louder than WTV.
            copy(livePages = livePages.map { it.copy(volume = 0.65f) }, logoUrl = "$FOCUS_WTV_IMAGES/stream_focus.png", pickxId = 1117)
        },
        website("wtv", "WTV", "https://focus-wtv.be/wtv-live", ".Livestream-item iframe").copy(logoUrl = "$FOCUS_WTV_IMAGES/stream_wtv.png", pickxId = 1124),
        app(Service.RAKUTEN, "Gratis zenders en films, ook huurfilms"),
        app(Service.PLEX, "Gratis films, series en zenders"),
        app(Service.DAZN, "Sport, met een DAZN-abonnement"),
    )

    val guideIds: Set<String> = all.flatMap { it.guideIds }.toSet()

    private fun channel(id: String, name: String, service: Service, slug: String, vararg guideIds: String) =
        Channel(id, name, service, listOf(LivePage(slug)), guideIds.toList())

    /** A streaming service with its own channels; it opens on its start screen. */
    private fun app(service: Service, info: String) =
        Channel(service.name.lowercase(), service.appName, service, listOf(LivePage("")), emptyList(), info)

    private fun website(id: String, name: String, url: String, player: String?, vararg guideIds: String) =
        Channel(id, name, Service.WEBSITE, listOf(LivePage(url, player = player)), guideIds.toList())
}
