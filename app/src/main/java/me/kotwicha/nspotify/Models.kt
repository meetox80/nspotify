package me.kotwicha.nspotify

import android.os.SystemClock

data class Ref(val uri: String, val name: String)

data class Item(
    val type: String,
    val uri: String,
    val uid: String?,
    val title: String,
    val subtitle: String,
    val image: String?,
    val duration: Long,
    val albumUri: String?,
    val artists: List<Ref>,
    val liked: Boolean,
    val mix: Boolean,
    val pinned: Boolean,
    val added: Boolean,
    val owned: Boolean,
    val plays: Long,
    val explicit: Boolean,
)

data class Section(val title: String, val items: List<Item>)

data class Device(
    val id: String,
    val name: String,
    val kind: String,
    val active: Boolean,
    val here: Boolean,
    val volume: Float,
    val adjustable: Boolean,
)

data class Player(
    val track: Item?,
    val playing: Boolean,
    val position: Long,
    val duration: Long,
    val shuffle: Boolean,
    val repeat: String,
    val context: String?,
    val queue: List<Item>,
    val device: String?,
    val local: Boolean,
    val devices: List<Device>,
    val receivedAt: Long,
) {
    fun positionNow(): Long {
        val elapsed = if (playing) SystemClock.elapsedRealtime() - receivedAt else 0
        return (position + elapsed).coerceIn(0, duration.coerceAtLeast(0))
    }
}

data class Field(val id: String, val type: String, val label: String, val checked: Boolean, val length: Int)

data class Action(val id: String, val label: String, val primary: Boolean, val minor: Boolean)

data class Form(
    val title: String,
    val text: List<String>,
    val errors: List<String>,
    val fields: List<Field>,
    val actions: List<Action>,
    val captcha: Boolean,
)
