package be.zapper.tv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.zapper.core.Channel
import be.zapper.core.Channels
import be.zapper.core.LiveLinks
import be.zapper.tv.ChannelOpener
import be.zapper.tv.GuideRepository
import be.zapper.tv.LinkSettings
import be.zapper.tv.OpenResult
import be.zapper.tv.QuickReturn
import be.zapper.tv.StreamTitle
import be.zapper.tv.Updates
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Screen { CHANNELS, GUIDE, LINKS, INSTALL, APPS, FILMS, QUICK_RETURN }

@Composable
fun ZapperUi(repository: GuideRepository, updates: Updates, quickReturn: QuickReturn, settings: LinkSettings, opener: ChannelOpener) {
    val state by repository.state.collectAsStateWithLifecycle()
    val update by updates.available.collectAsStateWithLifecycle()
    val version = remember { updates.installedName }
    val quickReturnState by quickReturn.state.collectAsStateWithLifecycle()
    var updating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000)
        }
    }

    var screen by rememberSaveable { mutableStateOf(Screen.CHANNELS) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var missing by rememberSaveable { mutableStateOf("" to "") }
    val channel = Channels.all[selected]
    val context = LocalContext.current

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    fun install(appName: String, packageName: String) {
        missing = appName to packageName
        screen = Screen.INSTALL
    }

    fun open(title: StreamTitle) {
        when (opener.open(title)) {
            OpenResult.LIVE_LINK -> Unit
            OpenResult.APP_ONLY -> toast("Zoek ${title.title} in de app")
            OpenResult.NOT_INSTALLED -> install(title.service.appName, title.service.packageName)
        }
    }

    fun open(target: Channel) {
        when (opener.open(target, state.livePage(target))) {
            OpenResult.LIVE_LINK -> Unit
            OpenResult.APP_ONLY -> toast("Kies de zender in de app")
            OpenResult.NOT_INSTALLED -> install(target.service.appName, target.service.packageName)
        }
    }

    fun update() {
        if (updating) return
        updating = true
        scope.launch {
            if (!updates.install()) toast("Bijwerken lukt nu niet. Probeer het later opnieuw.")
            updating = false
        }
    }

    fun installQuickReturn() {
        if (updating) return
        updating = true
        scope.launch {
            if (!quickReturn.install()) toast("Ophalen lukt nu niet. Probeer het later opnieuw.")
            updating = false
        }
    }

    BackHandler(enabled = screen != Screen.CHANNELS) { screen = Screen.CHANNELS }

    Box(Modifier.fillMaxSize().background(Background).padding(horizontal = 40.dp, vertical = 24.dp)) {
        when (screen) {
            Screen.CHANNELS -> ChannelsScreen(
                state = state,
                now = now,
                version = version,
                update = update,
                updating = updating,
                onUpdate = ::update,
                selected = selected,
                onSelect = { selected = it },
                onOpen = { open(it) },
                onGuide = { screen = Screen.GUIDE },
                onLinks = { screen = Screen.LINKS },
                onApps = { screen = Screen.APPS },
                onFilms = { screen = Screen.FILMS },
            )
            Screen.FILMS -> FilmsScreen(
                state = state,
                now = now,
                onOpenTitle = { open(it) },
                onOpen = { pick ->
                    selected = Channels.all.indexOf(pick.channel)
                    if (!pick.programme.isOnAt(now)) toast("${pick.programme.title} begint om ${clock(pick.programme.start)}")
                    open(pick.channel)
                },
                onClose = { screen = Screen.CHANNELS },
            )
            Screen.APPS -> AppsScreen(
                onOpen = { app -> if (!opener.startApp(app.packageName)) toast("${app.name} kan niet geopend worden") },
                onClose = { screen = Screen.CHANNELS },
            )
            Screen.GUIDE -> GuideScreen(
                name = state.livePage(channel).name ?: channel.name,
                guide = state.guide[channel],
                now = now,
                onOpen = { open(channel) },
                onClose = { screen = Screen.CHANNELS },
            )
            Screen.LINKS -> LinksScreen(
                channel = channel,
                version = version,
                options = LiveLinks.options(channel.service, state.livePage(channel).slug),
                preferred = settings.preferred(channel.service),
                onTry = { option ->
                    if (!opener.isInstalled(channel.service)) {
                        install(channel.service.appName, channel.service.packageName)
                    } else if (opener.tryOption(channel.service, option)) {
                        settings.prefer(channel.service, option.id)
                        if (option.uri == null) toast("Kies de zender in de app")
                    } else {
                        toast("${channel.service.appName} aanvaardt deze link niet")
                    }
                },
                onCheckUpdate = {
                    scope.launch {
                        val checked = updates.check()
                        when {
                            !checked -> toast("Zoeken lukt nu niet. Probeer het later opnieuw.")
                            updates.available.value == null -> toast("Je hebt de nieuwste versie van Zapper")
                            else -> update()
                        }
                    }
                },
                onQuickReturn = { screen = Screen.QUICK_RETURN },
                onBack = { screen = Screen.CHANNELS },
            )
            Screen.QUICK_RETURN -> QuickReturnScreen(
                state = quickReturnState,
                busy = updating,
                onInstall = ::installQuickReturn,
                onSettings = { if (!quickReturn.openSettings()) toast("De instelling kan niet geopend worden") },
                onBack = { screen = Screen.CHANNELS },
            )
            Screen.INSTALL -> InstallScreen(
                appName = missing.first,
                onInstall = { if (!opener.openStore(missing.second)) toast("De Play Store kan niet geopend worden") },
                onBack = { screen = Screen.CHANNELS },
            )
        }
    }
}
