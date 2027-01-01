package me.kotwicha.nspotify.lyrics

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionsTest {
    private fun line(time: Long, words: String) = LyricLine(time, words)

    @Test
    fun `short words share a chunk up to seven symbols`() {
        assertEquals(listOf("I am so", "alone"), chunksOf("I am so alone"))
        assertEquals(listOf("adrift"), chunksOf("adrift"))
        assertEquals(listOf("a b c d", "e"), chunksOf("a b c d e"))
    }

    @Test
    fun `extra whitespace never produces empty chunks`() {
        assertEquals(listOf("hello", "world"), chunksOf("  hello \t  world\n"))
        assertTrue(chunksOf("").isEmpty())
        assertTrue(chunksOf("   ").isEmpty())
    }

    @Test
    fun `a long word is split into balanced pieces`() {
        assertEquals(listOf("unbeli", "evable"), chunksOf("unbelievable"))
        assertEquals(listOf("abcdefg"), chunksOf("abcdefg"))
        assertEquals(listOf("abcd", "efgh"), chunksOf("abcdefgh"))
    }

    @Test
    fun `text without spaces is split by symbol`() {
        assertEquals(listOf("私は宇宙を", "漂っている"), chunksOf("私は宇宙を漂っている"))
        assertEquals(listOf("私は宇宙を漂う"), chunksOf("私は宇宙を漂う"))
    }

    @Test
    fun `surrogate pairs are never cut in half`() {
        val pieces = chunksOf("😀😀😀😀😀😀😀😀")
        assertEquals(listOf("😀😀😀😀", "😀😀😀😀"), pieces)
    }

    @Test
    fun `a line is paced across the time before the next line`() {
        val captions = Captions.of(listOf(line(1000, "I am so alone"), line(5000, "again")))
        assertEquals(Caption(1000, 3250, "I am so", "I am so alone"), captions.at(1000))
        assertEquals(Caption(3250, 5000, "alone", "I am so alone"), captions.at(3250))
        assertEquals(Caption(5000, 11000, "again", "again"), captions.at(5000))
    }

    @Test
    fun `nothing is shown before the first line or after the last`() {
        val captions = Captions.of(listOf(line(1000, "hello")))
        assertNull(captions.at(0))
        assertNull(captions.at(999))
        assertEquals("hello", captions.at(1000)?.text)
        assertEquals("hello", captions.at(6999)?.text)
        assertNull(captions.at(7000))
    }

    @Test
    fun `a long instrumental gap is left blank after the line has been shown`() {
        val captions = Captions.of(listOf(line(0, "hello"), line(20_000, "again")))
        assertEquals("hello", captions.at(5999)?.text)
        assertNull(captions.at(6000))
        assertNull(captions.at(19_999))
        assertEquals("again", captions.at(20_000)?.text)
    }

    @Test
    fun `next change points at the end of the caption or the start of the next one`() {
        val captions = Captions.of(listOf(line(1000, "hello"), line(20_000, "again")))
        assertEquals(1000L, captions.nextChange(0))
        assertEquals(7000L, captions.nextChange(1000))
        assertEquals(7000L, captions.nextChange(6999))
        assertEquals(20_000L, captions.nextChange(7000))
        assertEquals(20_000L, captions.nextChange(19_999))
        assertEquals(26_000L, captions.nextChange(20_000))
        assertNull(captions.nextChange(26_000))
        assertNull(captions.nextChange(90_000))
    }

    @Test
    fun `captions are contiguous within a line`() {
        val captions = Captions.of(listOf(line(0, "one two three four five six seven eight"), line(4000, "end")))
        var position = 0L
        val texts = mutableListOf<String>()
        while (position < 4000) {
            val caption = captions.at(position)!!
            assertEquals(position, caption.start)
            texts += caption.text
            position = caption.end
        }
        assertEquals(4000L, position)
        assertEquals("one two three four five six seven eight", texts.joinToString(" "))
    }

    @Test
    fun `a tight window never yields an empty caption`() {
        val captions = Captions.of(listOf(line(0, "aaa bbb ccc ddd eee"), line(2, "x")))
        assertTrue(captions.entries.all { it.end > it.start })
        assertEquals(listOf("ccc ddd", "eee", "x"), captions.entries.map { it.text })
        assertEquals("ccc ddd", captions.at(0)?.text)
        assertEquals("eee", captions.at(1)?.text)
    }

    @Test
    fun `unordered input is sorted and duplicate times keep the later line`() {
        val captions = Captions.of(listOf(line(5000, "second"), line(1000, "first"), line(1000, "also first")))
        assertEquals("also first", captions.at(1000)?.line)
        assertEquals("second", captions.at(5000)?.text)
    }

    @Test
    fun `lines without words produce no captions`() {
        assertTrue(Captions.of(emptyList()).isEmpty)
        assertTrue(Captions.of(listOf(line(0, ""), line(1000, "  "))).isEmpty)
        assertNull(Captions.None.at(0))
        assertNull(Captions.None.nextChange(0))
    }

    @Test
    fun `only line synced lyrics are parsed`() {
        val synced = JSONObject("""{"synced":true,"lines":[{"time":1200,"words":"hello"},{"time":3400,"words":"world"}]}""")
        assertEquals(listOf(line(1200, "hello"), line(3400, "world")), parseLyricLines(synced))
        val plain = JSONObject("""{"synced":false,"lines":[{"time":0,"words":"hello"}]}""")
        assertTrue(parseLyricLines(plain).isEmpty())
        assertTrue(parseLyricLines(JSONObject()).isEmpty())
    }
}
