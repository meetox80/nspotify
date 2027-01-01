package me.kotwicha.nspotify.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.playback.Offline

object Network {
    var online by mutableStateOf(true)
        private set
    private var started = false
    private val networks = mutableSetOf<android.net.Network>()

    fun start(context: Context) {
        if (started) return
        started = true
        val manager = context.getSystemService(ConnectivityManager::class.java)
        online = manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val main = Handler(Looper.getMainLooper())
        manager.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    main.post {
                        networks.add(network)
                        change(true)
                    }
                }

                override fun onLost(network: android.net.Network) {
                    main.post {
                        networks.remove(network)
                        change(networks.isNotEmpty())
                    }
                }
            },
        )
    }

    private fun change(value: Boolean) {
        if (online == value) return
        online = value
        if (value) {
            Offline.stop()
            Browser.ensureUblock()
            if (Spotify.signedIn != true) Browser.reload()
            Downloads.resume()
        } else {
            Playback.pause()
        }
    }
}
