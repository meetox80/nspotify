package me.kotwicha.nspotify.lyrics

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.kotwicha.nspotify.bridge.Spotify
import org.json.JSONObject

private const val TRACK_PREFIX = "spotify:track:"
private const val CAPACITY = 24

class LyricsLibrary(private val capacity: Int = CAPACITY, private val fetch: suspend (String) -> JSONObject) {
    private val lock = Mutex()
    private val known = object : LinkedHashMap<String, List<LyricLine>>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LyricLine>>) = size > capacity
    }

    fun cached(uri: String): List<LyricLine>? {
        if (!uri.startsWith(TRACK_PREFIX)) return emptyList()
        return synchronized(known) { known[uri] }
    }

    suspend fun linesOf(uri: String): List<LyricLine> {
        cached(uri)?.let { return it }
        return lock.withLock {
            cached(uri) ?: parseLyricLines(fetch(uri)).also { synchronized(known) { known[uri] = it } }
        }
    }
}

val lyricsLibrary = LyricsLibrary { uri -> Spotify.call("lyrics", JSONObject().put("uri", uri)) }
