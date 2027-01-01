package me.kotwicha.nspotify.platform

import android.graphics.Bitmap
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.playback.Offline
import me.kotwicha.nspotify.system.Controls
import me.kotwicha.nspotify.system.GnomeLyrics
import me.kotwicha.nspotify.system.Mpris
import me.kotwicha.nspotify.system.NowPlayingInfo
import javax.swing.SwingUtilities

private const val STARTUP = 30_000L
private const val CLOSING = 1_500L
private const val SETTLE = 1_500L
private const val ATTEMPTS = 3

object Playback {
    private val scope = MainScope()
    private var mpris: Mpris? = null
    private var local: NowPlayingInfo? = null
    private var holding: Job? = null

    fun init(raise: () -> Unit, quit: () -> Unit, open: (String) -> Unit) {
        mpris = Mpris.start(
            object : Controls {
                override fun play() = main { this@Playback.play() }
                override fun pause() = main { this@Playback.pause() }
                override fun toggle() = main { if (playing()) this@Playback.pause() else this@Playback.play() }
                override fun next() = main { if (local != null) Offline.next() else Spotify.send("next") }
                override fun previous() = main { if (local != null) Offline.previous() else Spotify.send("previous") }
                override fun seekTo(micros: Long) = main { this@Playback.seek(micros / 1000) }
                override fun raise() = main { raise() }
                override fun quit() = main { quit() }
                override fun open(uri: String) = main { open(uri) }
            },
        )
        holding = scope.launch {
            val started = withTimeoutOrNull(STARTUP) {
                snapshotFlow { Spotify.player }.first { it != null && it.local && it.playing }
            }
            if (started != null) {
                repeat(ATTEMPTS) {
                    if (Spotify.player?.playing == true) runCatching { Spotify.call("pause") }
                    delay(SETTLE)
                }
            }
        }
        scope.launch {
            snapshotFlow { Spotify.player }.collect { if (local == null) publish(remote(it)) }
        }
    }

    private fun publish(info: NowPlayingInfo?) {
        mpris?.publish(info)
        GnomeLyrics.publish(info)
    }

    private fun main(action: () -> Unit) = SwingUtilities.invokeLater(action)

    private fun remote(player: Player?): NowPlayingInfo? {
        val track = player?.track?.takeIf { player.local } ?: return null
        return NowPlayingInfo(
            track.uri,
            track.title,
            track.artists.map { it.name }.ifEmpty { listOf(track.subtitle) },
            track.image,
            player.duration * 1000,
            player.positionNow() * 1000,
            player.playing,
        )
    }

    private fun playing() = local?.playing ?: (Spotify.player?.playing == true)

    fun release() {
        holding?.cancel()
    }

    fun close(done: () -> Unit) {
        release()
        scope.launch {
            pause()
            withTimeoutOrNull(CLOSING) {
                snapshotFlow { Spotify.player }.first { it == null || !it.local || !it.playing }
            }
            GnomeLyrics.close()
            done()
        }
    }

    fun play() {
        release()
        if (local != null) Offline.resume() else Spotify.send("resume")
    }

    fun pause() {
        when {
            local != null -> Offline.pause()
            Spotify.player?.let { it.local && it.playing } != true -> Unit
            Network.online -> Spotify.send("pause")
            else -> Browser.silence()
        }
    }

    private fun seek(millis: Long) {
        if (local != null) Offline.seek(millis) else Spotify.seek(millis)
    }

    fun showLocal(title: String, artist: String, artwork: Bitmap?, duration: Double, position: Double, playing: Boolean) {
        val next = NowPlayingInfo(
            Offline.track?.uri ?: title,
            title,
            listOf(artist),
            artwork?.file?.toURI()?.toString(),
            (duration * 1_000_000).toLong(),
            (position * 1_000_000).toLong(),
            playing,
        )
        local = next
        publish(next)
    }

    fun endLocal() {
        if (local == null) return
        local = null
        publish(remote(Spotify.player))
    }
}
