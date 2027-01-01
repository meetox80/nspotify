package me.kotwicha.nspotify.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.bridge.Spotify

object SleepTimer {
    private val handler = Handler(Looper.getMainLooper())
    private val fire = Runnable {
        until = null
        Spotify.send("pause")
    }

    var until by mutableStateOf<Long?>(null)
        private set

    fun start(minutes: Int) {
        cancel()
        until = SystemClock.elapsedRealtime() + minutes * 60_000L
        handler.postDelayed(fire, minutes * 60_000L)
    }

    fun cancel() {
        handler.removeCallbacks(fire)
        until = null
    }
}
