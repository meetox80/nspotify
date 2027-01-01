package me.kotwicha.nspotify.bridge

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import me.kotwicha.nspotify.model.Form
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.Now
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.platform.Browser
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

object Spotify {
    private val scope = MainScope()
    private val transport = Transport(::onEvent)
    private val seekHold = SeekHold(SystemClock::elapsedRealtime)

    var signedIn by mutableStateOf<Boolean?>(null)
        private set
    var player by mutableStateOf<Player?>(null)
        private set
    var now by mutableStateOf<Now?>(null)
        private set
    var form by mutableStateOf<Form?>(null)
        private set
    var foreignPage by mutableStateOf(false)
        private set
    var webRequested by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var ready by mutableStateOf(false)

    private val likes = mutableStateMapOf<String, Boolean>()

    fun isLiked(uri: String, fallback: Boolean): Boolean = likes[uri] ?: fallback

    fun isLiked(item: Item): Boolean = isLiked(item.uri, item.liked)

    fun toggleLike(item: Item) = setLiked(item.uri, !isLiked(item))

    fun setLiked(uri: String, liked: Boolean, onSaved: () -> Unit = {}) {
        val previous = likes.put(uri, liked)
        launch {
            try {
                call("like", JSONObject().put("uri", uri).put("on", liked))
                onSaved()
            } catch (failure: SpotifyError) {
                if (previous == null) likes.remove(uri) else likes[uri] = previous
                throw failure
            }
        }
    }

    var blocked by mutableStateOf(emptySet<String>())
        private set

    fun setBlocked(uri: String, on: Boolean, onSaved: () -> Unit = {}) {
        blocked = if (on) blocked + uri else blocked - uri
        launch {
            try {
                call("block", JSONObject().put("uri", uri).put("on", on))
                if (on && uri.startsWith("spotify:artist:")) likes[uri] = false
                onSaved()
            } catch (failure: SpotifyError) {
                blocked = if (on) blocked - uri else blocked + uri
                throw failure
            }
        }
    }

    fun seek(position: Long) {
        val current = player ?: return
        player = seekHold.begin(current, position)
        send("seek", JSONObject().put("position", position))
    }

    fun launch(block: suspend Spotify.() -> Unit) {
        scope.launch {
            try {
                block()
            } catch (failure: SpotifyError) {
                error = failure.message
            }
        }
    }

    fun send(method: String, parameters: JSONObject = JSONObject()) = launch { call(method, parameters) }

    suspend fun call(method: String, parameters: JSONObject = JSONObject()): JSONObject =
        transport.call(method, parameters)

    fun attach(extension: WebExtension) = transport.attach(extension)

    fun pagesChanged() {
        scope.launch { foreignPage = Browser.foreignPage }
    }

    private fun onEvent(json: JSONObject) {
        when (json.optString("event")) {
            "session" -> onSession(json.getBoolean("signedIn"))
            "now" -> now = parseNow(json)
            "player" -> onPlayer(seekHold.apply(parsePlayer(json)))
            "blocked" -> blocked = json.optJSONArray("uris").strings().toSet()
            "form" -> form = if (json.optBoolean("gone")) null else parseForm(json)
            "expired" -> Browser.reload()
            "ready" -> ready = true
        }
    }

    private fun onPlayer(next: Player) {
        player = next
        next.track?.let { likes[it.uri] = it.liked }
    }

    private fun onSession(value: Boolean) {
        val previous = signedIn
        signedIn = value
        if (value) {
            form = null
            if (previous == false) webRequested = false
        } else {
            player = null
            now = null
            likes.clear()
            blocked = emptySet()
            Browser.signIn()
        }
    }
}
