package be.zapper.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import java.util.zip.GZIPOutputStream

class CoreTest {
    private val zone = ZoneId.of("Europe/Brussels")
    private fun at(value: String) = XmltvParser.parseTime(value)!!

    private val xml = """<?xml version="1.0" encoding="UTF-8" ?>
        <tv>
          <channel id="VRT.1.be"><icon src="http://img.example/a.png?w=1&amp;h=2" /><display-name>VRT 1</display-name></channel>
          <channel id="Other.be"><icon src="http://img.example/b.png" /></channel>
          <programme channel="VRT.1.be" start="20261224163000 +0000" stop="20261224170600 +0000">
            <title lang="nl">Bob &amp; Co</title><desc>Eerste
              regel</desc><date>1997</date><category lang="en">Movie</category><icon src="http://img.example/p.jpg" /></programme>
          <programme channel="VRT.1.be" start="20261224170600 +0000" stop="20261224171000 +0000"><title>Het weer</title></programme>
          <programme channel="VRT.1.be" start="20261224170700 +0000" stop="20261224171500 +0000"><title>Overlap</title></programme>
          <programme channel="VRT.1.be" start="20261224233000 +0000" stop="20261225003000 +0000"><title>Nachtfilm</title><category>Movie</category><category>Documentary</category></programme>
          <programme channel="VRT.1.be" start="20261225120000 +0000" stop="20261225130000 +0000"><title>Morgen</title><category>Series</category><category>Crime drama</category><episode-num system="onscreen">S2E1</episode-num></programme>
          <programme channel="Other.be" start="20261224163000 +0000" stop="20261224170600 +0000"><title>Niet van ons</title></programme>
          <programme channel="VTM.be" start="20261224160000 +0100" stop="20261224180000 +0100"><title>Oud id</title></programme>
          <programme channel="VRT.1.be" start="kapot" stop="20261224170600 +0000"><title>Kapot</title></programme>
        </tv>"""

    private fun parse(bytes: ByteArray = xml.toByteArray()) =
        XmltvParser.parse(bytes.inputStream(), at("20261224000000 +0000"), at("20261227000000 +0000"))

    private val vrt1 = Channels.all.first { it.id == "vrt1" }
    private val vtm = Channels.all.first { it.id == "vtm" }

    @Test
    fun `reads only known channels, drops overlaps and broken entries`() {
        val guide = parse()
        assertEquals(setOf("vrt1", "vtm"), guide.channels.keys)
        assertEquals(listOf("Bob & Co", "Het weer", "Nachtfilm", "Morgen"), guide[vrt1].programmes.map { it.title })
        assertEquals("Eerste regel", guide[vrt1].programmes[0].description)
        assertEquals("https://img.example/p.jpg", guide[vrt1].programmes[0].imageUrl)
        assertEquals("https://img.example/a.png?w=1&h=2", guide[vrt1].logoUrl)
    }

    @Test
    fun `reads gzip and honours time offsets`() {
        val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(xml.toByteArray()) } }.toByteArray()
        assertEquals(parse(), parse(zipped))
        assertEquals("Oud id", parse()[vtm].now(at("20261224150000 +0000"))?.title)
    }

    @Test
    fun `now, next and progress`() {
        val guide = parse()[vrt1]
        val now = at("20261224164800 +0000")
        assertEquals("Bob & Co", guide.now(now)?.title)
        assertEquals("Het weer", guide.next(now)?.title)
        assertEquals(0.5f, guide.now(now)!!.progressAt(now), 0.001f)
        assertNull(guide.now(at("20261224200000 +0000")))
    }

    @Test
    fun `late-night shows belong to the evening before`() {
        val guide = parse()[vrt1]
        val evening = at("20261224190000 +0000")
        val afterMidnight = at("20261225010000 +0000")
        val today = listOf("Bob & Co", "Het weer", "Nachtfilm")
        assertEquals(today, guide.day(evening, 0, zone).map { it.title })
        assertEquals(today, guide.day(afterMidnight, 0, zone).map { it.title })
        assertEquals(listOf("Morgen"), guide.day(evening, 1, zone).map { it.title })
    }

    @Test
    fun `picks films and new series, but no documentaries`() {
        val picks = parse().picks(at("20261224164800 +0000"), zone)
        assertEquals(listOf("Bob & Co", "Morgen"), picks.map { it.programme.title })
        assertEquals(listOf(Kind.FILM, Kind.NEW_SERIES), picks.map { it.programme.kind })
        assertEquals(1997, picks[0].programme.year)
        assertEquals(listOf(false, true), picks.map { it.tomorrow })
        assertEquals(listOf("Morgen"), parse().picks(at("20261224180000 +0000"), zone).map { it.programme.title })
    }

    @Test
    fun `backup only fills channels without a current programme`() {
        val now = at("20261224164800 +0000")
        val main = Guide(mapOf("vrt1" to parse()[vrt1]))
        val other = ChannelGuide(null, listOf(Programme(now - 1, now + 1, "Reserve")))
        val merged = main.filledFrom(Guide(mapOf("vrt1" to other, "vtm" to other)), now)
        assertEquals("Bob & Co", merged[vrt1].now(now)?.title)
        assertEquals("Reserve", merged[vtm].now(now)?.title)
    }

    @Test
    fun `stored guide survives a round trip`() {
        val guide = parse()
        assertEquals(guide, GuideCodec.decode(GuideCodec.encode(guide)))
        assertNull(GuideCodec.decode("iets anders"))
        assertNotNull(GuideCodec.decode(GuideCodec.encode(Guide())))
    }

    @Test
    fun `links start with the preferred one and end with the app`() {
        assertEquals(
            "vtmgo://www.vtmgo.be/vtmgo/live-kijken/vtm2",
            LiveLinks.attempts(Service.VTM_GO, "vtm2", null).first().uri,
        )
        val attempts = LiveLinks.attempts(Service.VTM_GO, "vtm2", "web")
        assertEquals("https://www.vtmgo.be/vtmgo/live-kijken/vtm2", attempts.first().uri)
        assertEquals(4, attempts.size)
        assertNull(attempts.last().uri)
        assertEquals(1, LiveLinks.attempts(Service.PLAY, "play", LiveLinks.APP_ONLY).size)
    }

    @Test
    fun `website channels have a secure address and a player to look for`() {
        val pages = Channels.all.filter { it.service == Service.WEBSITE }.flatMap { it.livePages }
        assertTrue(pages.isNotEmpty())
        assertTrue(pages.all { LiveLinks.webPage(Service.WEBSITE, it.slug).startsWith("https://") && !it.player.isNullOrBlank() })
    }

    @Test
    fun `channel ids are unique`() {
        assertEquals(Channels.all.size, Channels.all.map { it.id }.toSet().size)
        assertTrue(Channels.all.all { it.livePages.isNotEmpty() })
    }
}
