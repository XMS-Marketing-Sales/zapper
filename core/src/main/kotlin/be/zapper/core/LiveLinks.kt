package be.zapper.core

/** One way to open a channel in its official app. [uri] is null when only the app itself is opened. */
data class LinkOption(val id: String, val label: String, val uri: String?)

/** The candidate live links per app. Which ones work can only be seen on a TV, so the user can switch. */
object LiveLinks {
    const val APP_ONLY = "app"

    fun options(service: Service, slug: String): List<LinkOption> = when (service) {
        Service.VRT_MAX -> listOf(
            LinkOption("web", "Weblink vrt.be", webPage(service, slug)),
            LinkOption("scheme", "Applink vrtnu://", "vrtnu://www.vrt.be/vrtmax/livestream/video/$slug/"),
        )
        Service.VTM_GO -> listOf(
            LinkOption("scheme", "Applink vtmgo://", "vtmgo://www.vtmgo.be/vtmgo/live-kijken/$slug"),
            LinkOption("link", "Weblink link.vtmgo.be", "https://link.vtmgo.be/vtmgo/live-kijken/$slug"),
            LinkOption("web", "Weblink vtmgo.be", webPage(service, slug)),
        )
        Service.PLAY -> listOf(
            LinkOption("web", "Weblink play.tv", webPage(service, slug)),
        )
        // These have no known link to a live channel, so they open on their start screen.
        Service.RAKUTEN, Service.PLEX, Service.DAZN, Service.WEBSITE -> emptyList()
    }.let { links -> if (service == Service.WEBSITE) links else links + LinkOption(APP_ONLY, "Alleen de app openen", null) }

    /** The preferred option first, then the others in order, always ending with opening the app. */
    fun attempts(service: Service, slug: String, preferredId: String?): List<LinkOption> {
        val options = options(service, slug)
        val preferred = options.firstOrNull { it.id == preferredId } ?: return options
        if (preferred.uri == null) return listOf(preferred)
        return listOf(preferred) + options.filter { it != preferred }
    }

    /** The public live page, also used to check which seasonal channel is on air. */
    fun webPage(service: Service, slug: String): String = when (service) {
        Service.VRT_MAX -> "https://www.vrt.be/vrtmax/livestream/video/$slug/"
        Service.VTM_GO -> "https://www.vtmgo.be/vtmgo/live-kijken/$slug"
        Service.PLAY -> "https://www.play.tv/live-kijken/$slug"
        Service.RAKUTEN -> "https://www.rakuten.tv/be"
        Service.PLEX -> "https://watch.plex.tv/live-tv"
        Service.DAZN -> "https://www.dazn.com/nl-BE/welcome"
        Service.WEBSITE -> slug
    }
}
