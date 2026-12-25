package be.zapper.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key as composeKey
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import be.zapper.core.Channel
import be.zapper.core.LinkOption
import be.zapper.tv.QuickReturnState

/** Everything there is to set, in one place that needs only short presses on any remote. */
@Composable
fun SettingsScreen(version: String, links: String?, onSubtitles: () -> Unit, onQuickReturn: () -> Unit, onLinks: () -> Unit, onCheckUpdate: () -> Unit, onBack: () -> Unit) {
    Choices(
        title = "Instellingen",
        text = "Dit is Zapper versie $version.",
        choices = listOfNotNull(
            "Ondertiteling" to onSubtitles,
            "Snel terug" to onQuickReturn,
            links?.let { "Hoe opent $it?" to onLinks },
            "Zoek een nieuwe versie" to onCheckUpdate,
            "Terug naar de zenders" to onBack,
        ),
    )
}

/** Lets the user try each link of an app; the last one tried is used for all channels of that app. */
@Composable
fun LinksScreen(channel: Channel, options: List<LinkOption>, preferred: String?, onTry: (LinkOption) -> Unit, onBack: () -> Unit) {
    var current by remember { mutableStateOf(preferred ?: options.firstOrNull()?.id) }
    Choices(
        title = "Hoe opent ${channel.service.appName}?",
        text = "Probeer een link met ${channel.name}. De laatste keuze geldt voor alle zenders van ${channel.service.appName}.",
        choices = options.map { option ->
            (if (option.id == current) "✓  ${option.label}" else option.label) to {
                current = option.id
                onTry(option)
            }
        } + ("Terug naar de zenders" to onBack),
    )
}

/** Leads through the two steps of quick return: install the small app, then switch it on. */
@Composable
fun QuickReturnScreen(state: QuickReturnState, busy: Boolean, onInstall: () -> Unit, onSettings: () -> Unit, onBack: () -> Unit) {
    val back = "Terug naar de zenders" to onBack
    // A new step is a new screen, so that its first button gets the focus.
    composeKey(state) {
        when (state) {
            QuickReturnState.MISSING -> Choices(
                title = "Snel terug: stap 1 van 2",
                text = "Met Snel terug hou je in eender welke app Terug ingedrukt, of druk je er twee keer snel op, om weer in Zapper te komen. " +
                    "Dat werkt enkel met de afstandsbediening van de Chromecast of Google TV zelf, niet met die van een tv via de HDMI-kabel. " +
                    "Daarvoor is een klein extra appje nodig. Kies Installeren als de tv dat vraagt. Daarna opent vanzelf het scherm om het aan te zetten.",
                choices = listOf((if (busy) "Even geduld…" else "Installeer Snel terug") to onInstall, back),
            )
            QuickReturnState.OUTDATED -> Choices(
                title = "Nieuwe versie van Snel terug",
                text = "Voortaan werkt ook twee keer snel op Terug drukken.",
                choices = listOf((if (busy) "Even geduld…" else "Installeer de nieuwe versie") to onInstall, back),
            )
            QuickReturnState.OFF -> Choices(
                title = "Snel terug: stap 2 van 2",
                text = "Kies in het volgende scherm 'Zapper: snel terug' en zet het aan. Druk daarna op Terug tot je weer hier bent.",
                choices = listOf("Open de instelling" to onSettings, back),
            )
            QuickReturnState.ON -> Choices(
                title = "✓  Snel terug staat aan",
                text = "Hou in eender welke app Terug ingedrukt, of druk er twee keer snel op, om weer in Zapper te komen. " +
                    "Dat werkt enkel met de afstandsbediening van de Chromecast of Google TV zelf, niet met die van een tv via de HDMI-kabel.",
                choices = listOf(back),
            )
        }
    }
}

/** The TV's own subtitle setting. Apps decide themselves whether they follow it, and only the TV can change it. */
@Composable
fun SubtitlesScreen(on: Boolean, onSettings: () -> Unit, onBack: () -> Unit) {
    Choices(
        title = if (on) "✓  Ondertiteling staat aan op deze tv" else "Ondertiteling staat uit op deze tv",
        text = "Dit is de instelling van de tv zelf. Niet elke app volgt ze: lukt het in een app niet, zet de ondertiteling dan in die app aan of uit.",
        choices = listOf((if (on) "Zet uit" else "Zet aan") + " in de instellingen van de tv" to onSettings, "Terug naar de zenders" to onBack),
    )
}

@Composable
fun InstallScreen(appName: String, onInstall: () -> Unit, onBack: () -> Unit) {
    Choices(
        title = "$appName is nog niet geïnstalleerd",
        text = "Installeer de app uit de Play Store en meld je daar één keer aan. Daarna opent Zapper ze rechtstreeks.",
        choices = listOf("Open de Play Store" to onInstall, "Terug naar de zenders" to onBack),
    )
}

@Composable
private fun Choices(title: String, text: String, choices: List<Pair<String, () -> Unit>>) {
    val focus = remember { FocusRequester() }
    // This screen can open while OK is still held down; ignore that press until it is let go.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.key != Key.DirectionCenter && event.key != Key.Enter) return@onPreviewKeyEvent false
            if (!armed && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) armed = true
            !armed
        },
    ) {
        Text(title, style = Heading, color = Bright)
        Spacer(Modifier.height(10.dp))
        Text(text, style = Body, color = Muted, modifier = Modifier.width(640.dp))
        Spacer(Modifier.height(22.dp))
        choices.forEachIndexed { index, (label, action) ->
            FocusCard(
                onClick = action,
                modifier = Modifier.width(420.dp).then(if (index == 0) Modifier.focusRequester(focus) else Modifier),
            ) {
                Text(label, style = RowTitle, modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
