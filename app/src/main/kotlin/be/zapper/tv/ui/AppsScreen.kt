package be.zapper.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import be.zapper.tv.InstalledApp
import be.zapper.tv.installedApps
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val COLUMNS = 4

/** The settings, and the other TV apps on this device, such as Netflix. Right from the last column goes back to the channels. */
@Composable
fun AppsScreen(onSettings: () -> Unit, onOpen: (InstalledApp) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { installedApps(context) }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(apps) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }

    Column(Modifier.fillMaxSize()) {
        Text("Apps en instellingen", style = Heading, color = Accent)
        Spacer(Modifier.height(12.dp))
        FocusCard(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Text("⚙  Instellingen: ondertiteling, Snel terug, nieuwe versie", style = RowTitle, modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp))
        }
        Spacer(Modifier.height(12.dp))
        val found = apps
        if (found != null && found.isEmpty()) {
            FocusCard(onClick = onClose, modifier = Modifier.focusRequester(focus)) {
                Text("Geen andere tv-apps gevonden. Terug naar de zenders.", style = Body, modifier = Modifier.padding(18.dp))
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(found.orEmpty(), key = { _, app -> app.packageName }) { index, app ->
                val last = index % COLUMNS == COLUMNS - 1 || index == found.orEmpty().lastIndex
                FocusCard(
                    onClick = { onOpen(app) },
                    modifier = Modifier
                        .then(if (index == 0) Modifier.focusRequester(focus) else Modifier)
                        .onPreviewKeyEvent { event ->
                            if (!last || event.key != Key.DirectionRight) return@onPreviewKeyEvent false
                            if (event.type == KeyEventType.KeyDown) onClose()
                            true
                        },
                ) {
                    Column(Modifier.padding(8.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))) {
                            AsyncImage(
                                model = app.image,
                                contentDescription = null,
                                contentScale = if (app.wide) ContentScale.Crop else ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(if (app.wide) 0.dp else 14.dp),
                            )
                        }
                        Text(
                            app.name,
                            style = Body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("OK: app openen    Terug: naar de zenders", style = Small, color = Muted)
    }
}
