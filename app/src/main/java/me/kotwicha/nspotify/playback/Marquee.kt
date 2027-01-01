package me.kotwicha.nspotify.playback

import java.text.BreakIterator

private const val GAP = 3

class Marquee(text: String, private val width: Int) {
    private val strip: List<String>
    val scrolls: Boolean
    val steps: Int

    init {
        val cells = cellsOf(text.trim())
        scrolls = cells.size > width
        strip = if (scrolls) cells + List(GAP) { " " } else cells
        steps = if (scrolls) strip.size else 1
    }

    fun frame(step: Int): String {
        if (!scrolls) return strip.joinToString("")
        return buildString {
            repeat(width) { append(strip[Math.floorMod(step + it, strip.size)]) }
        }
    }
}

private fun cellsOf(text: String): List<String> {
    val iterator = BreakIterator.getCharacterInstance().apply { setText(text) }
    val cells = mutableListOf<String>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        cells += text.substring(start, end)
        start = end
        end = iterator.next()
    }
    return cells
}
