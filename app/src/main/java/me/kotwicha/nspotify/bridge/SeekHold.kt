package me.kotwicha.nspotify.bridge

import me.kotwicha.nspotify.model.Player
import kotlin.math.abs

private const val HOLD_MILLIS = 3000L
private const val TOLERANCE_MILLIS = 2000L

class SeekHold(private val clock: () -> Long) {
    private var target = 0L
    private var uri: String? = null
    private var startedAt = 0L

    fun begin(current: Player, position: Long): Player {
        target = position.coerceIn(0, current.duration.coerceAtLeast(0))
        uri = current.track?.uri
        startedAt = clock()
        return current.copy(position = target, receivedAt = startedAt)
    }

    fun apply(next: Player): Player {
        val waited = clock() - startedAt
        if (uri == null || next.track?.uri != uri || waited > HOLD_MILLIS) {
            uri = null
            return next
        }
        val expected = target + if (next.playing) waited else 0
        if (abs(next.position - expected) < TOLERANCE_MILLIS) {
            uri = null
            return next
        }
        return next.copy(position = expected)
    }
}
