package be.zapper.tv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import be.zapper.core.Channels
import be.zapper.core.Service
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val Background = Color(0xFF0B0E14)
val Panel = Color(0xFF161B26)
val Focused = Color(0xFFF2F4F8)
val OnFocused = Color(0xFF0B0E14)
val Bright = Color(0xFFF2F4F8)
val Muted = Color(0xFFA9B2C3)
val MutedOnFocused = Color(0xFF465064)
val Accent = Color(0xFFAE97FF)

/** The three bars of the app's icon, from top to bottom. */
val LogoBars = listOf(Color(0xFF1E64C8), Color(0xFFD5122E), Color(0xFF6B3FD4))

/** The same three colours, lighter so that text in them is readable on the dark background. */
val LogoText = listOf(Color(0xFF5B9BFF), Color(0xFFFF5C74), Color(0xFFAE8CFF))
val Track = Color(0xFF39425A)

val Heading = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
val RowTitle = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
val Body = TextStyle(fontSize = 16.sp, lineHeight = 22.sp)
val Small = TextStyle(fontSize = 15.sp, lineHeight = 19.sp)

val Service.color: Color
    get() = when (this) {
        Service.VRT_MAX -> Color(0xFF1E64C8)
        Service.VTM_GO -> Color(0xFFD5122E)
        Service.PLAY -> Color(0xFF6B3FD4)
        Service.RAKUTEN -> Color(0xFFBF0000)
        Service.PLEX -> Color(0xFF8A5A00)
        Service.DAZN -> Color(0xFF242D34)
        Service.WEBSITE -> Color(0xFF00806B)
    }

private val LIGHT_LOGOS = setOf("ketnet", "vtm4", "plattelandstv", "dobbit", "ment", "sportmaxx", "foodchannel", "themax")

val FILLING_LOGOS = setOf("focus", "wtv", "ring", "bruzz")

/** Most logos are drawn for a white background, but these are white or yellow themselves. */
fun logoTile(channelId: String, url: String?): Color =
    if (channelId in LIGHT_LOGOS || url?.startsWith(Channels.PLAY_IMAGES) == true) Color(0xFF252C3D) else Color.White

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

private val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("nl-BE"))

fun date(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DATE)

fun clock(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(CLOCK)
