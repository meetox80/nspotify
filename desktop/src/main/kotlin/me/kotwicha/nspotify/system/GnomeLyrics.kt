package me.kotwicha.nspotify.system

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.lyrics.lyricsLibrary
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

private const val ENDPOINT = "http://127.0.0.1:47113/"
private const val ORIGIN = "chrome-extension://nspotify"
private const val BEAT = 2_000L
private const val RETRY = 5_000L

object GnomeLyrics {
    private val scope = MainScope()
    private val client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
    private val loading = mutableSetOf<String>()
    private var current: NowPlayingInfo? = null
    private var beat: Job? = null
    private var shown = false

    fun publish(info: NowPlayingInfo?) {
        current = info
        beat?.cancel()
        beat = scope.launch {
            do {
                send()
                delay(BEAT)
            } while (current?.playing == true)
        }
    }

    fun close() {
        beat?.cancel()
        if (!shown) return
        runCatching { client.send(request("null"), HttpResponse.BodyHandlers.discarding()) }
    }

    private fun request(body: String) = HttpRequest.newBuilder(URI(ENDPOINT))
        .header("Origin", ORIGIN)
        .timeout(Duration.ofSeconds(1))
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .build()

    private fun send() {
        val state = snapshot()
        if (state == null && !shown) return
        shown = state != null
        client.sendAsync(request(state?.toString() ?: "null"), HttpResponse.BodyHandlers.discarding())
    }

    private fun snapshot(): JSONObject? {
        val info = current ?: return null
        load(info.id)
        return JSONObject()
            .put("title", info.title)
            .put("artist", info.artists.joinToString(", "))
            .put("cover", info.art?.substringAfterLast('/').orEmpty())
            .put("playing", info.playing)
            .put("speed", 1)
            .put("position", info.positionNow() / 1000)
            .put("lines", linesOf(info.id))
    }

    private fun linesOf(uri: String): JSONArray {
        val lines = JSONArray()
        lyricsLibrary.cached(uri).orEmpty().forEach { lines.put(JSONArray().put(it.time).put(it.words)) }
        return lines
    }

    private fun load(uri: String) {
        if (!Spotify.ready || lyricsLibrary.cached(uri) != null || !loading.add(uri)) return
        scope.launch {
            try {
                lyricsLibrary.linesOf(uri)
                loading.remove(uri)
                if (current?.id == uri) send()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                delay(RETRY)
                loading.remove(uri)
            }
        }
    }
}
