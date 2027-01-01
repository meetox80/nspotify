package me.kotwicha.nspotify.model

import android.os.SystemClock

enum class Repeat(val wire: String) {
    Off("off"),
    Context("context"),
    Track("track");

    fun next(): Repeat = when (this) {
        Off -> Context
        Context -> Track
        Track -> Off
    }

    companion object {
        fun of(wire: String): Repeat = entries.firstOrNull { it.wire == wire } ?: Off
    }
}

enum class DeviceKind(val wire: String) {
    Computer("computer"),
    Smartphone("smartphone"),
    Speaker("speaker"),
    Tv("tv"),
    Other("");

    companion object {
        fun of(wire: String): DeviceKind = entries.firstOrNull { it.wire == wire } ?: Other
    }
}

data class Device(
    val id: String,
    val name: String,
    val kind: DeviceKind,
    val active: Boolean,
    val here: Boolean,
    val volume: Float,
    val adjustable: Boolean,
)

data class Now(
    val uri: String?,
    val playing: Boolean,
    val position: Long,
    val duration: Long,
    val receivedAt: Long,
) {
    fun positionNow(): Long = projectedPosition(position, duration, playing, receivedAt)
}

data class Player(
    val track: Item?,
    val playing: Boolean,
    val position: Long,
    val duration: Long,
    val shuffle: Boolean,
    val repeat: Repeat,
    val context: String?,
    val queue: List<Item>,
    val device: String?,
    val local: Boolean,
    val devices: List<Device>,
    val receivedAt: Long,
) {
    fun positionNow(): Long = projectedPosition(position, duration, playing, receivedAt)
}

private fun projectedPosition(position: Long, duration: Long, playing: Boolean, receivedAt: Long): Long {
    val elapsed = if (playing) SystemClock.elapsedRealtime() - receivedAt else 0
    return (position + elapsed).coerceIn(0, duration.coerceAtLeast(0))
}
