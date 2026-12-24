package be.zapper.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import be.zapper.core.Kind
import be.zapper.core.Pick
import be.zapper.tv.GuideState
import be.zapper.tv.StreamTitle
import be.zapper.tv.StreamTitles
import java.time.ZoneId

/** Films and new series on all channels, from what is on now to the end of tomorrow. */
@Composable
fun FilmsScreen(
    state: GuideState,
    now: Long,
    onOpen: (Pick) -> Unit,
    onOpenTitle: (StreamTitle) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val titles by produceState(emptyList<StreamTitle>()) { value = StreamTitles(context).load() }
    val zone = ZoneId.systemDefault()
    val picks = remember(state.guide, now / 60_000) { state.guide.picks(now, zone) }
    var focused by rememberSaveable { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth()) {
            Text("Films en nieuwe series", style = Heading, color = Accent, modifier = Modifier.weight(1f))
            Text(clock(now), style = Heading, color = Bright)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.weight(1f)) {
            if (picks.isEmpty()) {
                FocusCard(onClick = onClose, modifier = Modifier.weight(1f).focusRequester(focus)) {
                    Text("Geen films gevonden in de programmagids. Terug naar de zenders.", style = Body, modifier = Modifier.padding(18.dp))
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (titles.isNotEmpty()) {
                    item(key = "streaming") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(titles, key = { "${it.service} ${it.title}" }) { title ->
                                FocusCard(
                                    onClick = { onOpenTitle(title) },
                                    modifier = Modifier.width(220.dp).onFocusChanged { if (it.isFocused) focused = -1 },
                                ) { active ->
                                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(title.title, style = RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            title.note,
                                            style = Small,
                                            color = if (active) MutedOnFocused else Muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                itemsIndexed(picks, key = { _, p -> "${p.channel.id} ${p.programme.start}" }) { index, pick ->
                    val programme = pick.programme
                    val live = programme.isOnAt(now)
                    FocusCard(
                        onClick = { onOpen(pick) },
                        modifier = Modifier.fillMaxWidth()
                            .then(if (index == 0) Modifier.focusRequester(focus) else Modifier)
                            .onFocusChanged { if (it.isFocused) focused = index },
                    ) { active ->
                        Row(Modifier.padding(horizontal = 18.dp, vertical = 11.dp)) {
                            Column(Modifier.width(96.dp)) {
                                Text(
                                    if (live) "Nu" else clock(programme.start),
                                    style = RowTitle,
                                    color = if (active) OnFocused else if (live) Accent else Bright,
                                )
                                Text(
                                    if (pick.tomorrow) "morgen" else "vandaag",
                                    style = Small,
                                    color = if (active) MutedOnFocused else Muted,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(programme.title, style = RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(
                                        state.livePage(pick.channel).name ?: pick.channel.name,
                                        if (programme.kind == Kind.NEW_SERIES) "nieuwe reeks" else "film",
                                        programme.year?.toString(),
                                    ).joinToString("  ·  "),
                                    style = Small,
                                    color = if (active) MutedOnFocused else Muted,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(28.dp))
            Details(picks.getOrNull(focused)?.programme, Modifier.width(290.dp).fillMaxHeight())
        }
        Spacer(Modifier.height(10.dp))
        Text("OK: deze zender bekijken    Terug: zenders", style = Small, color = Muted)
    }
}
