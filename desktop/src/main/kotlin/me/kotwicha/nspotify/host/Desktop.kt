package me.kotwicha.nspotify.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

private const val SCHEMA = "org.gnome.desktop.interface"
private const val BRAND = 0xFF5B4BDBL

private val ACCENTS = mapOf(
    "blue" to 0xFF3584E4L,
    "teal" to 0xFF2190A4L,
    "green" to 0xFF3A944AL,
    "yellow" to 0xFFC88800L,
    "orange" to 0xFFED5B00L,
    "red" to 0xFFE62D42L,
    "pink" to 0xFFD56199L,
    "purple" to 0xFF9141ACL,
    "slate" to 0xFF6F8396L,
)

object Desktop {
    var dark by mutableStateOf(true)
        private set
    var accent by mutableLongStateOf(BRAND)
        private set

    fun start() {
        read("color-scheme")?.let { dark = it != "prefer-light" && it != "default" }
        read("accent-color")?.let { accent = ACCENTS[it] ?: BRAND }
        watch()
    }

    private fun read(key: String): String? = runCatching {
        val process = ProcessBuilder("gsettings", "get", SCHEMA, key).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val value = process.inputStream.bufferedReader().readText().trim().trim('\'')
        value.takeIf { process.waitFor() == 0 }
    }.getOrNull()

    private fun watch() {
        val process = runCatching {
            ProcessBuilder("gsettings", "monitor", SCHEMA).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        }.getOrNull() ?: return
        Runtime.getRuntime().addShutdownHook(Thread { process.destroy() })
        thread(isDaemon = true, name = "gsettings") {
            process.inputStream.bufferedReader().forEachLine { line ->
                val key = line.substringBefore(':')
                val value = line.substringAfter(": ").trim().trim('\'')
                SwingUtilities.invokeLater {
                    if (key == "color-scheme") dark = value != "prefer-light" && value != "default"
                    if (key == "accent-color") accent = ACCENTS[value] ?: BRAND
                }
            }
        }
    }
}
