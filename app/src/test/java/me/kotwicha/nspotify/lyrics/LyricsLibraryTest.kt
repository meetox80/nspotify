package me.kotwicha.nspotify.lyrics

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsLibraryTest {
    private fun answer(word: String) = JSONObject("""{"synced":true,"lines":[{"time":0,"words":"$word"}]}""")

    private class Counting(private val reply: (String) -> JSONObject) {
        val asked = mutableListOf<String>()

        suspend fun fetch(uri: String): JSONObject {
            asked += uri
            delay(5)
            return reply(uri)
        }
    }

    @Test
    fun `fetches once and serves the rest from memory`() = runBlocking {
        val source = Counting { answer("hello") }
        val library = LyricsLibrary(fetch = source::fetch)
        assertEquals(listOf(LyricLine(0, "hello")), library.linesOf("spotify:track:a"))
        assertEquals(listOf(LyricLine(0, "hello")), library.linesOf("spotify:track:a"))
        assertEquals(listOf("spotify:track:a"), source.asked)
        assertEquals(listOf(LyricLine(0, "hello")), library.cached("spotify:track:a"))
    }

    @Test
    fun `only tracks have lyrics`() = runBlocking {
        val source = Counting { answer("hello") }
        val library = LyricsLibrary(fetch = source::fetch)
        assertTrue(library.linesOf("spotify:episode:a").isEmpty())
        assertTrue(library.linesOf("local:file").isEmpty())
        assertTrue(source.asked.isEmpty())
    }

    @Test
    fun `tracks without synced lyrics are remembered as empty`() = runBlocking {
        val source = Counting { JSONObject("""{"synced":false,"lines":[]}""") }
        val library = LyricsLibrary(fetch = source::fetch)
        assertTrue(library.linesOf("spotify:track:a").isEmpty())
        assertTrue(library.linesOf("spotify:track:a").isEmpty())
        assertEquals(1, source.asked.size)
    }

    @Test
    fun `a failed fetch is not remembered`() = runBlocking {
        var failing = true
        val source = Counting { if (failing) throw IllegalStateException("offline") else answer("back") }
        val library = LyricsLibrary(fetch = source::fetch)
        try {
            library.linesOf("spotify:track:a")
            throw AssertionError("expected the failure")
        } catch (expected: IllegalStateException) {
            assertNull(library.cached("spotify:track:a"))
        }
        failing = false
        assertEquals(listOf(LyricLine(0, "back")), library.linesOf("spotify:track:a"))
        assertEquals(2, source.asked.size)
    }

    @Test
    fun `concurrent requests for one track share a fetch`() = runBlocking {
        val source = Counting { answer("hello") }
        val library = LyricsLibrary(fetch = source::fetch)
        val results = (1..4).map { async { library.linesOf("spotify:track:a") } }.awaitAll()
        assertEquals(4, results.size)
        assertEquals(1, source.asked.size)
    }

    @Test
    fun `the least recently used track is forgotten first`() = runBlocking {
        val source = Counting { uri -> answer(uri.takeLast(1)) }
        val library = LyricsLibrary(capacity = 2, fetch = source::fetch)
        library.linesOf("spotify:track:a")
        library.linesOf("spotify:track:b")
        library.linesOf("spotify:track:a")
        library.linesOf("spotify:track:c")
        assertNull(library.cached("spotify:track:b"))
        assertEquals(listOf(LyricLine(0, "a")), library.cached("spotify:track:a"))
        assertEquals(listOf(LyricLine(0, "c")), library.cached("spotify:track:c"))
    }

    @Test
    fun `only line synced lyrics are parsed`() {
        val synced = JSONObject("""{"synced":true,"lines":[{"time":1200,"words":"hello"},{"time":3400,"words":"world"}]}""")
        assertEquals(listOf(LyricLine(1200, "hello"), LyricLine(3400, "world")), parseLyricLines(synced))
        val plain = JSONObject("""{"synced":false,"lines":[{"time":0,"words":"hello"}]}""")
        assertTrue(parseLyricLines(plain).isEmpty())
        assertTrue(parseLyricLines(JSONObject()).isEmpty())
    }
}
