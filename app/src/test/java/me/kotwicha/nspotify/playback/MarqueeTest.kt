package me.kotwicha.nspotify.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarqueeTest {
    @Test
    fun `text that fits the window stays put`() {
        val short = Marquee("glaive", 7)
        assertFalse(short.scrolls)
        assertEquals(1, short.steps)
        assertEquals("glaive", short.frame(0))
        assertEquals("glaive", short.frame(5))
        assertEquals("abcdefg", Marquee("abcdefg", 7).frame(0))
        assertFalse(Marquee("abcdefg", 7).scrolls)
    }

    @Test
    fun `blank text shows nothing`() {
        assertEquals("", Marquee("", 7).frame(0))
        assertEquals("", Marquee("   ", 7).frame(0))
    }

    @Test
    fun `long text scrolls one symbol at a time`() {
        val marquee = Marquee("Artist - Title", 7)
        assertTrue(marquee.scrolls)
        assertEquals("Artist ", marquee.frame(0))
        assertEquals("rtist -", marquee.frame(1))
        assertEquals("- Title", marquee.frame(7))
        assertEquals(" Title ", marquee.frame(8))
    }

    @Test
    fun `the end is followed by a gap and then the start again`() {
        val marquee = Marquee("Artist - Title", 7)
        assertEquals(17, marquee.steps)
        assertEquals("e   Art", marquee.frame(13))
        assertEquals("   Arti", marquee.frame(14))
        assertEquals(" Artist", marquee.frame(16))
        assertEquals(marquee.frame(0), marquee.frame(marquee.steps))
    }

    @Test
    fun `every frame fills the whole window`() {
        val marquee = Marquee("Some Artist - A Rather Long Song Title", 7)
        for (step in 0 until marquee.steps) assertEquals(7, marquee.frame(step).length)
    }

    @Test
    fun `a frame is never made only of the gap`() {
        val marquee = Marquee("Artist - Title", 7)
        for (step in 0 until marquee.steps) assertTrue(marquee.frame(step).isNotBlank())
    }

    @Test
    fun `surrogate pairs are never cut in half`() {
        val marquee = Marquee("😀".repeat(10), 7)
        for (step in 0 until marquee.steps) {
            val frame = marquee.frame(step)
            assertEquals(7, frame.codePointCount(0, frame.length))
            assertTrue(frame.codePoints().noneMatch { it in 0xD800..0xDFFF })
        }
    }

    @Test
    fun `text without spaces scrolls by symbol`() {
        val marquee = Marquee("私は宇宙を漂っている", 7)
        assertEquals("私は宇宙を漂っ", marquee.frame(0))
        assertEquals("は宇宙を漂って", marquee.frame(1))
    }

    @Test
    fun `surrounding whitespace is ignored`() {
        assertEquals(Marquee("Artist - Title", 7).frame(3), Marquee("  Artist - Title\n", 7).frame(3))
    }
}
