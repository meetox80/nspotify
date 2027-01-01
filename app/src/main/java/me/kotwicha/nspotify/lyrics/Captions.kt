package me.kotwicha.nspotify.lyrics

private const val MAX_SYMBOLS = 7
private const val MAX_LINE_MILLIS = 6_000L
private const val MIN_WEIGHT = 2

data class Caption(val start: Long, val end: Long, val text: String, val line: String)

class Captions private constructor(val entries: List<Caption>) {
    val isEmpty get() = entries.isEmpty()

    fun at(position: Long): Caption? = indexAt(position)?.let(entries::get)?.takeIf { position < it.end }

    fun nextChange(position: Long): Long? {
        val active = at(position)
        if (active != null) return active.end
        val next = (indexAt(position) ?: -1) + 1
        return entries.getOrNull(next)?.start
    }

    private fun indexAt(position: Long): Int? {
        val found = entries.binarySearch { it.start.compareTo(position) }
        val index = if (found >= 0) found else -found - 2
        return index.takeIf { it >= 0 }
    }

    companion object {
        val None = Captions(emptyList())

        fun of(lines: List<LyricLine>): Captions {
            val ordered = lines.sortedBy { it.time }
            val entries = buildList {
                ordered.forEachIndexed { index, line ->
                    val limit = ordered.getOrNull(index + 1)?.time ?: (line.time + MAX_LINE_MILLIS)
                    addAll(captionsOf(line, minOf(limit - line.time, MAX_LINE_MILLIS)))
                }
            }
            return if (entries.isEmpty()) None else Captions(entries)
        }
    }
}

private fun captionsOf(line: LyricLine, window: Long): List<Caption> {
    val chunks = chunksOf(line.words)
    if (chunks.isEmpty() || window <= 0) return emptyList()
    val weights = chunks.map { it.symbols + MIN_WEIGHT }
    val total = weights.sum()
    var cursor = line.time
    var used = 0
    return buildList {
        chunks.forEachIndexed { index, chunk ->
            used += weights[index]
            val end = line.time + window * used / total
            if (end > cursor) add(Caption(cursor, end, chunk, line.words))
            cursor = maxOf(cursor, end)
        }
    }
}

internal fun chunksOf(words: String): List<String> {
    val chunks = mutableListOf<String>()
    var current = ""
    for (piece in words.trim().split(Regex("\\s+")).flatMap(::pieces)) {
        current = when {
            current.isEmpty() -> piece
            current.symbols + 1 + piece.symbols <= MAX_SYMBOLS -> "$current $piece"
            else -> piece.also { chunks += current }
        }
    }
    if (current.isNotEmpty()) chunks += current
    return chunks
}

private fun pieces(word: String): List<String> {
    val count = word.symbols
    if (count <= MAX_SYMBOLS) return listOf(word).filter(String::isNotEmpty)
    val parts = (count + MAX_SYMBOLS - 1) / MAX_SYMBOLS
    val size = (count + parts - 1) / parts
    return (0 until parts).map { part ->
        val from = word.offsetByCodePoints(0, part * size)
        val to = word.offsetByCodePoints(from, minOf(size, count - part * size))
        word.substring(from, to)
    }
}

private val String.symbols get() = codePointCount(0, length)
