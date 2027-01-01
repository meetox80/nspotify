package me.kotwicha.nspotify.bridge

import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.model.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SeekHoldTest {
    private var clock = 1000L
    private val hold = SeekHold { clock }

    private fun track(uri: String) = Item(
        type = ItemType.Track,
        uri = uri,
        uid = null,
        title = "",
        subtitle = "",
        image = null,
        duration = 0,
        albumUri = null,
        artists = emptyList(),
        liked = false,
        mix = false,
        pinned = false,
        added = false,
        owned = false,
        plays = 0,
        explicit = false,
    )

    private fun player(uri: String = "a", position: Long = 0, playing: Boolean = true, duration: Long = 200000) = Player(
        track = track(uri),
        playing = playing,
        position = position,
        duration = duration,
        shuffle = false,
        repeat = Repeat.Off,
        context = null,
        queue = emptyList(),
        device = null,
        local = true,
        devices = emptyList(),
        receivedAt = 0,
    )

    @Test
    fun beginMovesThePlayerToTheRequestedPosition() {
        val moved = hold.begin(player(position = 10), 50000)
        assertEquals(50000L, moved.position)
        assertEquals(1000L, moved.receivedAt)
    }

    @Test
    fun beginClampsToTheTrackLength() {
        assertEquals(200000L, hold.begin(player(), 999999).position)
        assertEquals(0L, hold.begin(player(), -5).position)
    }

    @Test
    fun aStaleUpdateIsReplacedByTheExpectedPosition() {
        hold.begin(player(), 50000)
        clock += 500
        assertEquals(50500L, hold.apply(player(position = 3000)).position)
    }

    @Test
    fun aPausedStaleUpdateStaysAtTheTarget() {
        hold.begin(player(), 50000)
        clock += 500
        assertEquals(50000L, hold.apply(player(position = 3000, playing = false)).position)
    }

    @Test
    fun anUpdateNearTheTargetIsAcceptedAndReleasesTheHold() {
        hold.begin(player(), 50000)
        clock += 500
        val near = player(position = 51000)
        assertSame(near, hold.apply(near))
        val later = player(position = 3000)
        assertSame(later, hold.apply(later))
    }

    @Test
    fun theHoldExpiresAfterThreeSeconds() {
        hold.begin(player(), 50000)
        clock += 3001
        val stale = player(position = 3000)
        assertSame(stale, hold.apply(stale))
    }

    @Test
    fun theHoldLastsExactlyThreeSeconds() {
        hold.begin(player(), 50000)
        clock += 3000
        assertEquals(53000L, hold.apply(player(position = 3000)).position)
    }

    @Test
    fun aDifferentTrackReleasesTheHold() {
        hold.begin(player("a"), 50000)
        clock += 100
        val other = player("b", position = 0)
        assertSame(other, hold.apply(other))
    }

    @Test
    fun withoutASeekUpdatesPassThrough() {
        val next = player(position = 1234)
        assertSame(next, hold.apply(next))
    }

    @Test
    fun theToleranceBoundaryIsExclusive() {
        hold.begin(player(), 50000)
        clock += 0
        assertEquals(50000L, hold.apply(player(position = 52000)).position)
        hold.begin(player(), 50000)
        val inside = player(position = 51999)
        assertSame(inside, hold.apply(inside))
    }
}
