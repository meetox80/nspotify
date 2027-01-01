package me.kotwicha.nspotify

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.host.Desktop
import me.kotwicha.nspotify.host.Images
import me.kotwicha.nspotify.host.Instance
import me.kotwicha.nspotify.host.Paths
import me.kotwicha.nspotify.host.Preferences
import me.kotwicha.nspotify.host.Windowing
import me.kotwicha.nspotify.platform.Browser
import me.kotwicha.nspotify.platform.Network
import me.kotwicha.nspotify.platform.Playback
import me.kotwicha.nspotify.playback.Offline
import me.kotwicha.nspotify.system.Mixer
import me.kotwicha.nspotify.ui.desktop.Selection
import me.kotwicha.nspotify.ui.desktop.SettingsScreen
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.screen.App
import me.kotwicha.nspotify.ui.screen.Panel
import me.kotwicha.nspotify.ui.screen.Side
import org.jetbrains.compose.resources.decodeToSvgPainter
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Dimension
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import java.net.URI

private val LINKABLE = setOf("track", "album", "artist", "playlist", "show", "episode")

private fun spotifyUri(link: String): String? {
    if (link.startsWith("spotify:")) return link
    val address = runCatching { URI(link) }.getOrNull() ?: return null
    if (address.host != "open.spotify.com") return null
    val parts = address.path.split('/').filter { it.isNotEmpty() && !it.startsWith("intl-") }
    if (parts.size < 2 || parts[0] !in LINKABLE) return null
    return "spotify:${parts[0]}:${parts[1]}"
}

private fun back() {
    when {
        Browser.windowOpen -> Unit
        Nav.picture != null -> Nav.picture = null
        SettingsScreen.open -> SettingsScreen.open = false
        Nav.menu != null -> Nav.menu = null
        Nav.collection != null -> Nav.collection = null
        Nav.picker != null -> Nav.picker = null
        Nav.editor != null -> Nav.editor = null
        Nav.credits != null -> Nav.credits = null
        Nav.devices -> Nav.devices = false
        Nav.sleep -> Nav.sleep = false
        Panel.side != null -> Panel.side = null
        else -> Nav.back()
    }
}

private fun escapeClosesOverlays() {
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher { event ->
        val escape = event.id == KeyEvent.KEY_PRESSED && event.keyCode == KeyEvent.VK_ESCAPE
        if (escape) back()
        escape
    }
}

private fun unqueueSelected(): Boolean {
    if (Panel.side != Side.Queue) return false
    val chosen = Spotify.player?.queue.orEmpty().filter(Selection::holds)
    if (chosen.isEmpty()) return false
    val items = JSONArray(chosen.map { JSONObject().put("uri", it.uri).put("uid", it.uid) })
    Spotify.send("unqueueMany", JSONObject().put("items", items))
    Selection.clear()
    return true
}

@OptIn(InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
fun main(arguments: Array<String>) {
    val link = arguments.firstOrNull().orEmpty()
    if (!Instance.claim()) {
        Instance.forward(link)
        return
    }
    Windowing.prepare()
    Paths.prepare()
    Desktop.start()
    Images.setup()
    Preferences.start()
    Mixer.start()
    val icon = Thread.currentThread().contextClassLoader.getResourceAsStream("icon.svg")!!.use { it.readBytes() }
    escapeClosesOverlays()

    application {
        val state = rememberWindowState(size = DpSize(1320.dp, 860.dp))
        var raised by remember { mutableIntStateOf(0) }
        var closing by remember { mutableStateOf(false) }
        val quit = {
            if (!closing) {
                closing = true
                Playback.close {
                    Offline.stop()
                    exitApplication()
                }
            }
        }

        fun open(value: String) {
            spotifyUri(value)?.let(Nav::link)
            raised++
        }

        LaunchedEffect(Unit) {
            Instance.listen(::open)
            Playback.init(raise = { raised++ }, quit = quit, open = ::open)
            Downloads.start(Context(Paths.data, Paths.payload))
            Network.start()
            Browser.start()
            spotifyUri(link)?.let(Nav::link)
        }

        Window(
            onCloseRequest = quit,
            state = state,
            title = "nspotify",
            icon = icon.decodeToSvgPainter(androidx.compose.ui.unit.Density(1f)),
            onKeyEvent = { event ->
                val pressed = event.type == KeyEventType.KeyDown
                if (pressed && event.key == Key.Delete && unqueueSelected()) return@Window true
                val backward = event.isAltPressed && event.key == Key.DirectionLeft
                if (pressed && backward) back()
                pressed && backward
            },
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(360, 600) }
            LaunchedEffect(raised) {
                if (raised > 0) {
                    state.isMinimized = false
                    window.toFront()
                    window.requestFocus()
                }
            }
            CompositionLocalProvider(LocalSystemTheme provides if (Desktop.dark) SystemTheme.Dark else SystemTheme.Light) {
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press) {
                                    Selection.extend = event.keyboardModifiers.isShiftPressed
                                    Selection.add = event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
                                }
                                if (event.type == PointerEventType.Press && event.button == PointerButton.Back) back()
                            }
                        }
                    },
                ) { App() }
            }
        }
    }
}
