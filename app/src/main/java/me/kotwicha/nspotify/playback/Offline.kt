package me.kotwicha.nspotify.playback

import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.platform.Network
import me.kotwicha.nspotify.platform.Playback
import java.io.IOException

object Offline {
    private var player: MediaPlayer? = null
    private var queue = listOf<Item>()
    private var index = 0

    var track by mutableStateOf<Item?>(null)
        private set
    var playing by mutableStateOf(false)
        private set

    val active get() = track != null

    fun position(): Long = player?.currentPosition?.toLong() ?: 0

    fun duration(): Long = player?.duration?.toLong()?.coerceAtLeast(0) ?: 0

    fun play(items: List<Item>, start: Int) {
        if (Network.online) return
        Playback.pause()
        queue = items
        open(start)
    }

    fun resume() {
        if (Network.online) return
        val current = player ?: return
        current.start()
        playing = true
        publish()
    }

    fun pause() {
        val current = player ?: return
        current.pause()
        playing = false
        publish()
    }

    fun toggle() = if (playing) pause() else resume()

    fun next() {
        if (index + 1 < queue.size) open(index + 1) else stop()
    }

    fun previous() {
        if (position() > 3000 || index == 0) seek(0) else open(index - 1)
    }

    fun seek(position: Long) {
        player?.seekTo(position.toInt())
    }

    fun removed(uri: String) {
        if (track?.uri == uri) stop()
        val at = queue.indexOfFirst { it.uri == uri }
        if (at < 0) return
        queue = queue.filterNot { it.uri == uri }
        if (at < index) index--
    }

    fun stop() {
        if (player == null && track == null) return
        release()
        track = null
        playing = false
        queue = emptyList()
        Playback.endLocal()
    }

    private fun release() {
        player?.release()
        player = null
    }

    private fun open(at: Int) {
        if (Network.online) return
        val item = queue.getOrNull(at) ?: return stop()
        release()
        index = at
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            next.setDataSource(Downloads.audio(item).path)
            next.prepare()
        } catch (error: IOException) {
            Log.w("nspotify", "Cannot play ${item.title}", error)
            next.release()
            stop()
            return
        }
        next.setOnCompletionListener { this.next() }
        next.setOnSeekCompleteListener { publish() }
        player = next
        track = item
        next.start()
        playing = true
        publish()
    }

    private fun publish() {
        val item = track ?: return
        val cover = Downloads.cover(item)
        Playback.showLocal(
            item.title,
            item.artists.joinToString { it.name }.ifEmpty { item.subtitle },
            cover.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) },
            duration() / 1000.0,
            position() / 1000.0,
            playing,
        )
    }
}
