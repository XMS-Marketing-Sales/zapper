package be.zapper.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import be.zapper.core.Channel
import be.zapper.core.ChannelGuide
import be.zapper.core.Channels
import be.zapper.core.LivePage
import be.zapper.core.Programme
import be.zapper.tv.GuideState
import be.zapper.tv.Update
import be.zapper.tv.appBanner
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun ChannelsScreen(
    state: GuideState,
    now: Long,
    version: String,
    update: Update?,
    updating: Boolean,
    onUpdate: () -> Unit,
    selected: Int,
    onSelect: (Int) -> Unit,
    onOpen: (Channel) -> Unit,
    onGuide: () -> Unit,
    onSettings: () -> Unit,
    onApps: () -> Unit,
    onFilms: () -> Unit,
) {
    val channels = Channels.all
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 2).coerceAtLeast(0))
    val focus = remember { List(channels.size) { FocusRequester() } }
    val updateRow = remember { FocusRequester() }
    val films = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    suspend fun jumpTo(index: Int) {
        list.scrollToItem((index - 2).coerceAtLeast(0))
        withFrameNanos { }
        runCatching { focus[index].requestFocus() }
    }
    LaunchedEffect(Unit) { jumpTo(selected) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Brand()
            Spacer(Modifier.width(10.dp))
            Text("versie $version", style = Small, color = Muted)
            Spacer(Modifier.width(24.dp))
            Text(status(state), style = Small, color = Muted, modifier = Modifier.weight(1f))
            Text(date(now), style = RowTitle, color = Muted)
            Spacer(Modifier.width(14.dp))
            Text(clock(now), style = Heading, color = Bright)
        }
        Spacer(Modifier.height(12.dp))
        if (update != null) {
            FocusCard(
                onClick = onUpdate,
                modifier = Modifier.fillMaxWidth().focusRequester(updateRow).onPreviewKeyEvent { event ->
                    if (event.key != Key.DirectionUp && event.key != Key.DirectionDown) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) {
                        if (event.key == Key.DirectionDown) films.requestFocus() else scope.launch { jumpTo(channels.lastIndex) }
                    }
                    true
                },
            ) {
                Text(
                    if (updating) "Nieuwe versie wordt opgehaald…" else "Nieuwe versie ${update.name} van Zapper: druk hier op OK om bij te werken",
                    style = RowTitle,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        FocusCard(
            onClick = onFilms,
            modifier = Modifier.fillMaxWidth().focusRequester(films).onPreviewKeyEvent { event ->
                if (event.key == Key.DirectionUp && update != null) {
                    if (event.type == KeyEventType.KeyDown) updateRow.requestFocus()
                    return@onPreviewKeyEvent true
                }
                val to = when (event.key) {
                    Key.DirectionUp -> channels.lastIndex
                    Key.DirectionDown -> 0
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) scope.launch { jumpTo(to) }
                true
            },
        ) {
            Text("★  Films en nieuwe series op tv", style = RowTitle, modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.weight(1f)) {
            LazyColumn(
                state = list,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                itemsIndexed(channels, key = { _, c -> c.id }) { index, channel ->
                    ChannelRow(
                        number = index + 1,
                        page = state.livePage(channel),
                        channel = channel,
                        guide = state.guide[channel],
                        now = now,
                        onClick = { onOpen(channel) },
                        onLongClick = onSettings,
                        modifier = Modifier
                            .focusRequester(focus[index])
                            .onFocusChanged { if (it.isFocused) onSelect(index) }
                            .onPreviewKeyEvent { event ->
                                val wrapTo = when {
                                    event.key == Key.DirectionUp && index == 0 -> {
                                        if (event.type == KeyEventType.KeyDown) films.requestFocus()
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionDown && index == channels.lastIndex -> 0
                                    event.key == Key.DirectionLeft -> {
                                        if (event.type == KeyEventType.KeyDown) onApps()
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionRight -> {
                                        if (event.type == KeyEventType.KeyDown) onGuide()
                                        return@onPreviewKeyEvent true
                                    }
                                    else -> return@onPreviewKeyEvent false
                                }
                                if (event.type == KeyEventType.KeyDown) scope.launch { jumpTo(wrapTo) }
                                true
                            },
                    )
                }
            }
            Spacer(Modifier.width(28.dp))
            Details(state.guide[channels[selected]].now(now), Modifier.width(290.dp).fillMaxHeight())
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "OK: kijken    Links: apps en instellingen    Rechts: programmagids",
            style = Small,
            color = Muted,
        )
    }
}

/** The logo and the name in its colours. */
@Composable
private fun Brand() {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        LogoBars.forEachIndexed { index, color ->
            Box(Modifier.size(width = (26 - 6 * index).dp, height = 6.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
    Spacer(Modifier.width(10.dp))
    Text(buildAnnotatedString { withStyle(SpanStyle(brush = Brush.horizontalGradient(LogoText))) { append("Zapper") } }, style = Heading)
}

private fun status(state: GuideState): String = when {
    state.loading && state.guide.channels.isEmpty() -> "Programmagids wordt opgehaald…"
    state.failed && state.checkedAt == 0L -> "Programmagids niet bereikbaar. Zenders openen werkt wel."
    state.failed -> "Programmagids niet bereikbaar, laatste versie van ${clock(state.checkedAt)}"
    state.checkedAt > 0 -> "Programmagids gecontroleerd om ${clock(state.checkedAt)}"
    else -> ""
}

@Composable
private fun ChannelRow(
    number: Int,
    page: LivePage,
    channel: Channel,
    guide: ChannelGuide,
    now: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
) {
    val name = page.name ?: channel.name
    val current = guide.now(now)
    val next = guide.next(now)
    FocusCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier.fillMaxWidth().height(78.dp)) { focused ->
        val muted = if (focused) MutedOnFocused else Muted
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$number", style = RowTitle, color = muted, textAlign = TextAlign.End, modifier = Modifier.width(26.dp))
            Spacer(Modifier.width(14.dp))
            Logo(name, page.logoUrl ?: (channel.logoUrl ?: guide.logoUrl).takeIf { page.name == null }, channel)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        current?.title ?: name,
                        style = RowTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (current != null) {
                        Spacer(Modifier.width(10.dp))
                        Text("${clock(current.start)} - ${clock(current.stop)}", style = Small, color = muted)
                    }
                }
                Spacer(Modifier.height(4.dp))
                if (current != null) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (focused) Color(0xFFC3CAD8) else Track)) {
                        Box(Modifier.fillMaxWidth(current.progressAt(now)).height(4.dp).background(channel.service.color))
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    next?.let { "Daarna ${clock(it.start)}  ${it.title}" } ?: channel.info ?: "Geen programma-informatie",
                    style = Small,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The channel logo from the guide, on a tile it stands out on; the channel name when there is no logo. */
@Composable
private fun Logo(name: String, url: String?, channel: Channel) {
    val context = LocalContext.current
    // These rows are a whole app, which has its own banner on this TV.
    val isApp = channel.id == channel.service.name.lowercase()
    val image: Any? = remember(url, channel) {
        if (isApp) appBanner(context, channel.service.packageName) else url
    }
    // A logo with its own coloured background covers the whole tile.
    val fills = isApp || channel.id in FILLING_LOGOS
    var loaded by remember(image) { mutableStateOf(false) }
    Box(
        Modifier.size(width = 84.dp, height = 52.dp).clip(RoundedCornerShape(6.dp))
            .background(if (loaded) logoTile(channel.id, url) else channel.service.color),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(name, style = Small, color = Color.White, textAlign = TextAlign.Center, maxLines = 2)
        }
        if (image != null) {
            AsyncImage(
                model = image,
                contentDescription = name,
                contentScale = if (fills) ContentScale.Crop else ContentScale.Fit,
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize().padding(if (fills) 0.dp else 5.dp),
            )
        }
    }
}

@Composable
fun Details(programme: Programme?, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(Panel)) {
        if (programme == null) {
            Text(
                "Er is nu geen programma-informatie.",
                style = Body,
                color = Muted,
                modifier = Modifier.padding(18.dp),
            )
            return@Column
        }
        if (programme.imageUrl != null) {
            AsyncImage(
                model = programme.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
        }
        Column(Modifier.padding(18.dp)) {
            Text(programme.title, style = RowTitle, color = Bright, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text("${clock(programme.start)} - ${clock(programme.stop)}", style = Small, color = Accent)
            Spacer(Modifier.height(8.dp))
            Text(programme.description, style = Body, color = Muted, overflow = TextOverflow.Ellipsis)
        }
    }
}
