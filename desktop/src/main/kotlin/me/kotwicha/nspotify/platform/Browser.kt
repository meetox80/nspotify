package me.kotwicha.nspotify.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.engine.Bridge
import me.kotwicha.nspotify.engine.Firefox
import me.kotwicha.nspotify.engine.UBLOCK_UUID
import me.kotwicha.nspotify.engine.Ublock
import me.kotwicha.nspotify.host.Stage
import me.kotwicha.nspotify.host.Startup
import org.java_websocket.WebSocket
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension
import java.io.File
import java.net.URI
import java.util.concurrent.Executors
import javax.swing.SwingUtilities

private const val HOME = "https://open.spotify.com/"
private const val LOGIN = "https://accounts.spotify.com/en/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
private const val LOGOUT = "https://accounts.spotify.com/logout"
private const val UBLOCK_SETTINGS = "moz-extension://$UBLOCK_UUID/dashboard.html"
private val OWN_HOSTS = setOf("open.spotify.com", "accounts.spotify.com", "challenge.spotify.com")

object Browser {
    var windowOpen by mutableStateOf(false)
        private set
    private var ublockOpen by mutableStateOf(false)
    private var latched by mutableStateOf(false)

    private val scope = MainScope()
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "firefox").apply { isDaemon = true } }
    private val extension = WebExtension()
    private var socket: WebSocket? = null
    private var port: WebExtension.Port? = null
    private var urls = listOf<String>()
    private var address = HOME
    private var silenced = false
    private var started = false
    private lateinit var relay: File

    @Volatile
    private var firefox: Firefox? = null

    val foreignPage: Boolean
        get() = urls.any(::isForeign)

    private fun isForeign(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        return runCatching { URI(url).host }.getOrNull() !in OWN_HOSTS
    }

    fun start() {
        if (started) return
        started = true
        Spotify.attach(extension)
        val bridge = Bridge(::connected, ::received, ::disconnected)
        relay = bridge.extension()
        Runtime.getRuntime().addShutdownHook(Thread { firefox?.stop() })
        launch(headless = true)
        scope.launch {
            snapshotFlow { wanted() }.collect { wanted ->
                if (wanted == windowOpen) return@collect
                windowOpen = wanted
                launch(headless = !wanted)
            }
        }
        scope.launch {
            snapshotFlow { Spotify.signedIn to (Spotify.form?.captcha == true) }.collect { (signedIn, captcha) ->
                if (captcha && signedIn != true) latched = true
                if (signedIn == true) latched = false
            }
        }
    }

    private fun wanted(): Boolean =
        Network.online && (Spotify.foreignPage || Spotify.webRequested || ublockOpen || latched)

    private fun launch(headless: Boolean) {
        val target = if (ublockOpen) UBLOCK_SETTINGS else address
        worker.execute {
            firefox?.stop()
            firefox = null
            SwingUtilities.invokeLater { reset() }
            runCatching {
                Startup.failure = null
                Startup.fraction = 0f
                Startup.stage = Stage.Checking
                val ublock = Ublock.prepare {
                    Startup.stage = Stage.Downloading
                    Startup.fraction = it
                }
                Startup.fraction = 0f
                Startup.stage = Stage.Firefox
                Firefox(headless, listOfNotNull(ublock, relay)) { Startup.stage = Stage.Extensions }
            }
                .onSuccess { next ->
                    firefox = next
                    Startup.stage = Stage.Spotify
                    SwingUtilities.invokeLater { address = target }
                    if (!headless) next.onExit { SwingUtilities.invokeLater { if (firefox === next) closeWindow() } }
                }
                .onFailure { error ->
                    error.printStackTrace()
                    SwingUtilities.invokeLater {
                        Startup.failure = error.message
                        Spotify.error = error.message
                    }
                }
        }
    }

    fun retry() = launch(headless = !windowOpen)

    fun closeWindow() {
        ublockOpen = false
        latched = false
        Spotify.webRequested = false
        urls = emptyList()
        address = HOME
        Spotify.pagesChanged()
    }

    private fun reset() {
        socket = null
        port = null
        urls = emptyList()
        Spotify.ready = false
        Spotify.pagesChanged()
    }

    private fun connected(next: WebSocket) {
        socket = next
        val opened = WebExtension.Port { next.send(it.toString()) }
        port = opened
        extension.messageDelegate?.onConnect(opened)
        if (address == UBLOCK_SETTINGS) navigate("open", address) else navigate("load", address)
    }

    private fun received(from: WebSocket, message: JSONObject) {
        if (from !== socket) return
        if (message.optString("event") == "pages") {
            val found = message.getJSONArray("urls")
            urls = (0 until found.length()).map(found::getString)
            Spotify.pagesChanged()
            return
        }
        val current = port ?: return
        current.delegate?.onPortMessage(message, current)
    }

    private fun disconnected(from: WebSocket) {
        if (from !== socket) return
        val current = port ?: return
        socket = null
        port = null
        current.delegate?.onDisconnect(current)
    }

    private fun navigate(action: String, url: String? = null) {
        val current = socket?.takeIf { it.isOpen } ?: return
        current.send(JSONObject().put("nav", action).put("url", url).toString())
    }

    private fun load(url: String) {
        address = url
        navigate("load", url)
    }

    fun signIn() = load(LOGIN)

    fun signOut() = load(LOGOUT)

    fun reload() {
        Spotify.ready = false
        navigate("reload")
    }

    fun silence() {
        silenced = true
        navigate("load", "about:blank")
    }

    fun restore() {
        if (!Ublock.available) {
            silenced = false
            address = HOME
            retry()
        } else if (silenced) {
            silenced = false
            load(HOME)
        } else if (Spotify.signedIn != true) {
            reload()
        }
    }

    fun openUblockSettings() {
        ublockOpen = true
    }
}
