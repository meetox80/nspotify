package me.kotwicha.nspotify.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

object Preferences {
    private val file = File(Paths.data, "bluetooth-pause")

    var bluetoothPause by mutableStateOf(true)
        private set

    fun start() {
        bluetoothPause = runCatching { file.readText() != "off" }.getOrDefault(true)
    }

    fun allowBluetoothPause(value: Boolean) {
        bluetoothPause = value
        file.writeText(if (value) "on" else "off")
    }
}
