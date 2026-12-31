package me.kotwicha.nspotify

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

private const val SEEK_HOLD_MILLIS = 3000L
private const val SEEK_TOLERANCE_MILLIS = 2000L

class SpotifyError(message: String) : Exception(message)

object Spotify {
    private val scope = MainScope()
    private var port: WebExtension.Port? = null
    private var nextId = 0
    private val pending = mutableMapOf<Int, (JSONObject) -> Unit>()
    private val waiting = mutableListOf<() -> Unit>()

    private var seekTarget = 0L
    private var seekUri: String? = null
    private var seekAt = 0L

    var signedIn by mutableStateOf<Boolean?>(null)
        private set
    var player by mutableStateOf<Player?>(null)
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
        seekTarget = position.coerceIn(0, current.duration.coerceAtLeast(0))
        seekUri = current.track?.uri
        seekAt = SystemClock.elapsedRealtime()
        player = current.copy(position = seekTarget, receivedAt = seekAt)
        send("seek", JSONObject().put("position", position))
    }

    private fun held(next: Player): Player {
        val waited = SystemClock.elapsedRealtime() - seekAt
        if (seekUri == null || next.track?.uri != seekUri || waited > SEEK_HOLD_MILLIS) {
            seekUri = null
            return next
        }
        val expected = seekTarget + if (next.playing) waited else 0
        if (kotlin.math.abs(next.position - expected) < SEEK_TOLERANCE_MILLIS) {
            seekUri = null
            return next
        }
        return next.copy(position = expected)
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
        suspendCancellableCoroutine { continuation ->
            val id = ++nextId
            val post: () -> Unit = {
                port?.postMessage(JSONObject().put("id", id).put("method", method).put("params", parameters))
            }
            pending[id] = { answer ->
                if (answer.has("error")) {
                    continuation.resumeWithException(SpotifyError(answer.getString("error")))
                } else {
                    continuation.resume(answer.optJSONObject("result") ?: JSONObject())
                }
            }
            continuation.invokeOnCancellation {
                pending.remove(id)
                waiting.remove(post)
            }
            if (port == null) waiting.add(post) else post()
        }

    fun attach(extension: WebExtension) {
        extension.setMessageDelegate(
            object : WebExtension.MessageDelegate {
                override fun onConnect(connected: WebExtension.Port) {
                    port = connected
                    connected.setDelegate(portDelegate)
                    waiting.toList().also { waiting.clear() }.forEach { it() }
                }
            },
            "bridge",
        )
    }

    fun pagesChanged() {
        scope.launch { foreignPage = Browser.foreignPage }
    }

    private val portDelegate = object : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, source: WebExtension.Port) {
            val json = message as? JSONObject ?: return
            when (json.optString("event")) {
                "" -> pending.remove(json.optInt("id"))?.invoke(json)
                "session" -> onSession(json.getBoolean("signedIn"))
                "player" -> onPlayer(held(parsePlayer(json)))
                "blocked" -> blocked = json.optJSONArray("uris").strings().toSet()
                "form" -> form = if (json.optBoolean("gone")) null else parseForm(json)
                "expired" -> Browser.reload()
                "ready" -> ready = true
            }
        }

        override fun onDisconnect(source: WebExtension.Port) {
            if (port !== source) return
            port = null
            val failure = JSONObject().put("error", "Lost the connection to Spotify")
            pending.values.toList().also { pending.clear() }.forEach { it(failure) }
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
            likes.clear()
            blocked = emptySet()
            Browser.signIn()
        }
    }
}
