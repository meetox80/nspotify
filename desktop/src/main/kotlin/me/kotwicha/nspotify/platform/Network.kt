package me.kotwicha.nspotify.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.playback.Offline
import java.io.File
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

private const val POLL_MILLIS = 2000L
private const val UP = 0x1L

object Network {
    var online by mutableStateOf(true)
        private set
    private var started = false

    fun start() {
        if (started) return
        started = true
        online = connected()
        thread(isDaemon = true, name = "network") {
            var last = online
            while (true) {
                Thread.sleep(POLL_MILLIS)
                val value = connected()
                if (value != last) {
                    last = value
                    SwingUtilities.invokeLater { change(value) }
                }
            }
        }
    }

    private fun connected(): Boolean = routed4() || routed6()

    private fun routes(path: String) =
        runCatching { File(path).readLines() }.getOrDefault(emptyList()).map { it.trim().split(Regex("\\s+")) }

    private fun routed4() = routes("/proc/net/route").drop(1).any { fields ->
        fields.size > 7 && fields[1] == "00000000" && fields[7] == "00000000" && fields[3].toLong(16) and UP != 0L
    }

    private fun routed6() = routes("/proc/net/ipv6_route").any { fields ->
        fields.size > 9 && fields[0].all { it == '0' } && fields[1] == "00" && fields[9] != "lo" &&
            fields[8].toLong(16) and UP != 0L
    }

    private fun change(value: Boolean) {
        if (online == value) return
        online = value
        if (value) {
            Offline.stop()
            Browser.restore()
            Downloads.resume()
        } else {
            Playback.pause()
        }
    }
}
