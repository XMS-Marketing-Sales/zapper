package be.zapper.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import be.zapper.core.ChannelGuide
import java.time.ZoneId

/** One channel's programmes: right goes to tomorrow, left goes back to today and then to the channels. */
@Composable
fun GuideScreen(name: String, guide: ChannelGuide, now: Long, onOpen: () -> Unit, onClose: () -> Unit) {
    var day by rememberSaveable { mutableIntStateOf(0) }
    val programmes = remember(guide, day, now / 60_000) { guide.day(now, day, ZoneId.systemDefault()) }
    val start = if (day == 0) programmes.indexOfFirst { it.stop > now }.coerceAtLeast(0) else 0
    val focus = remember { FocusRequester() }

    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.key != Key.DirectionLeft && event.key != Key.DirectionRight) return@onPreviewKeyEvent false
            if (event.type == KeyEventType.KeyDown) {
                if (event.key == Key.DirectionRight) day = 1 else if (day == 1) day = 0 else onClose()
            }
            true
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = Heading, color = Bright)
            Spacer(Modifier.width(32.dp))
            Text("Vandaag", style = RowTitle, color = if (day == 0) Accent else Muted)
            Spacer(Modifier.width(20.dp))
            Text("Morgen", style = RowTitle, color = if (day == 1) Accent else Muted)
            Spacer(Modifier.weight(1f))
            Text(clock(now), style = Heading, color = Bright)
        }
        Spacer(Modifier.height(12.dp))
        if (programmes.isEmpty()) {
            FocusCard(onClick = onOpen, modifier = Modifier.fillMaxWidth().focusRequester(focus)) {
                Text("Geen programma-informatie voor deze dag. Druk op OK om te kijken.", style = Body, modifier = Modifier.padding(18.dp))
            }
            LaunchedEffect(day) { runCatching { focus.requestFocus() } }
        } else {
            val list = rememberLazyListState()
            LaunchedEffect(day) {
                list.scrollToItem((start - 1).coerceAtLeast(0))
                withFrameNanos { }
                runCatching { focus.requestFocus() }
            }
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                itemsIndexed(programmes, key = { _, p -> p.start }) { index, programme ->
                    val live = programme.isOnAt(now)
                    FocusCard(
                        onClick = onOpen,
                        modifier = if (index == start) Modifier.fillMaxWidth().focusRequester(focus) else Modifier.fillMaxWidth(),
                    ) { focused ->
                        Row(Modifier.padding(horizontal = 18.dp, vertical = 11.dp)) {
                            Text(
                                clock(programme.start),
                                style = RowTitle,
                                color = if (focused) OnFocused else if (live) Accent else Bright,
                                modifier = Modifier.width(76.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (live) "${programme.title}  (nu)" else programme.title,
                                    style = RowTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (programme.description.isNotEmpty()) {
                                    Text(
                                        programme.description,
                                        style = Small,
                                        color = if (focused) MutedOnFocused else Muted,
                                        maxLines = if (focused) 4 else 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Links/rechts: vandaag of morgen    OK: deze zender nu bekijken    Terug: zenders", style = Small, color = Muted)
    }
}
