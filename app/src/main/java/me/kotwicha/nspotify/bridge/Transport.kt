package me.kotwicha.nspotify.bridge

import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class SpotifyError(message: String) : Exception(message)

internal class Transport(private val onEvent: (JSONObject) -> Unit) {
    private var port: WebExtension.Port? = null
    private var nextId = 0
    private val pending = mutableMapOf<Int, (JSONObject) -> Unit>()
    private val waiting = mutableListOf<() -> Unit>()

    suspend fun call(method: String, parameters: JSONObject): JSONObject =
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

    private val portDelegate = object : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, source: WebExtension.Port) {
            val json = message as? JSONObject ?: return
            if (json.optString("event").isEmpty()) {
                pending.remove(json.optInt("id"))?.invoke(json)
            } else {
                onEvent(json)
            }
        }

        override fun onDisconnect(source: WebExtension.Port) {
            if (port !== source) return
            port = null
            val failure = JSONObject().put("error", "Lost the connection to Spotify")
            pending.values.toList().also { pending.clear() }.forEach { it(failure) }
        }
    }
}
