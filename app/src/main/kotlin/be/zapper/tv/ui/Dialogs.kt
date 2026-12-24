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

/** Lets the user try each link of an app; the last one tried is used for all channels of that app. */
@Composable
fun LinksScreen(channel: Channel, version: String, options: List<LinkOption>, preferred: String?, returnEnabled: Boolean, onTry: (LinkOption) -> Unit, onReturnSetup: () -> Unit) {
    var current by remember { mutableStateOf(preferred ?: options.firstOrNull()?.id) }
    Choices(
        title = "Hoe opent ${if (options.isEmpty()) channel.name else channel.service.appName}?",
        text = (if (options.isEmpty()) "${channel.name} heeft geen tv-app en opent op de eigen website, binnen Zapper. "
        else "Probeer een link met ${channel.name}. De laatste keuze geldt voor alle zenders van ${channel.service.appName}. ") +
            "Met Snel terug kom je vanuit elke app terug naar Zapper door de knop Terug ingedrukt te houden. Dit is Zapper versie $version.",
        choices = options.map { option ->
            (if (option.id == current) "✓  ${option.label}" else option.label) to {
                current = option.id
                onTry(option)
            }
        } + ((if (returnEnabled) "✓  Snel terug staat aan" else "Snel terug instellen") to onReturnSetup),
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
