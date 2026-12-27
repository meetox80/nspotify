package me.kotwicha.nspotify

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONArray

private class Stream(val index: Int, val sink: Int, val volume: Float)

private fun owned(pid: Long): Boolean =
    generateSequence(ProcessHandle.of(pid).orElse(null)) { it.parent().orElse(null) }.any { it.pid() == ProcessHandle.current().pid() }

private fun run(vararg command: String): String? = runCatching {
    val builder = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD)
    builder.environment()["LC_ALL"] = "C.UTF-8"
    val process = builder.start()
    val output = process.inputStream.bufferedReader().readText()
    output.takeIf { process.waitFor() == 0 }
}.getOrNull()

object Mixer {
    private val saved = File(Paths.data, "volume")
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "mixer").apply { isDaemon = true } }
    private val syncing = AtomicBoolean()
    private val applying = AtomicBoolean()
    private val known = mutableSetOf<Int>()
    private var headphones = setOf<String>()

    @Volatile
    private var target: Float? = null

    var volume by mutableStateOf(1f)
        private set

    fun start() {
        target = runCatching { saved.readText().toFloat().coerceIn(0f, 1f) }.getOrNull()
        volume = target ?: 1f
        val process = runCatching {
            ProcessBuilder("pactl", "subscribe").apply { environment()["LC_ALL"] = "C.UTF-8" }.start()
        }.getOrNull() ?: return
        Runtime.getRuntime().addShutdownHook(Thread { process.destroy() })
        thread(isDaemon = true, name = "pactl") {
            process.inputStream.bufferedReader().forEachLine { line ->
                if ("on sink-input #" in line || "'new' on sink #" in line || "'remove' on sink #" in line) sync()
            }
        }
        sync()
    }

    fun change(value: Float) {
        volume = value.coerceIn(0f, 1f)
        target = volume
        if (!applying.compareAndSet(false, true)) return
        worker.execute {
            applying.set(false)
            val wanted = target ?: return@execute
            streams().forEach { setVolume(it.index, wanted) }
            saved.writeText(wanted.toString())
        }
    }

    fun sync() {
        if (!syncing.compareAndSet(false, true)) return
        worker.execute {
            syncing.set(false)
            val found = streams()
            val sinks = sinks()
            val equalized = sinks.entries.firstOrNull { it.value == Equalizer.SINK }?.key
            val connected = sinks.values.filter { it.startsWith("bluez_output") }.toSet()
            if (Equalizer.enabled && Preferences.bluetoothPause && (headphones - connected).isNotEmpty()) {
                SwingUtilities.invokeLater { Playback.pause() }
            }
            headphones = connected
            found.forEach { stream ->
                if (Equalizer.enabled && equalized != null && stream.sink != equalized) {
                    run("pactl", "move-sink-input", "${stream.index}", Equalizer.SINK)
                } else if (!Equalizer.enabled && stream.sink == equalized) {
                    run("pactl", "move-sink-input", "${stream.index}", "@DEFAULT_SINK@")
                }
                if (known.add(stream.index)) {
                    target?.let { setVolume(stream.index, it) }
                } else if (!applying.get() && abs(stream.volume - (target ?: volume)) > 0.01f) {
                    target = stream.volume
                    saved.writeText(stream.volume.toString())
                    SwingUtilities.invokeLater { volume = stream.volume.coerceIn(0f, 1f) }
                }
            }
            known.retainAll(found.map { it.index }.toSet())
        }
    }

    fun release() {
        worker.submit {
            val equalized = sinks().entries.firstOrNull { it.value == Equalizer.SINK }?.key
            streams().filter { it.sink == equalized }.forEach { run("pactl", "move-sink-input", "${it.index}", "@DEFAULT_SINK@") }
        }.get()
    }

    private fun setVolume(index: Int, value: Float) {
        run("pactl", "set-sink-input-volume", "$index", "${(value * 100).roundToInt()}%")
    }

    private fun sinks(): Map<Int, String> = run("pactl", "list", "short", "sinks").orEmpty().lines()
        .map { it.split('\t') }.filter { it.size > 1 }.associate { it[0].toInt() to it[1] }

    private fun streams(): List<Stream> {
        val json = run("pactl", "-f", "json", "list", "sink-inputs") ?: return emptyList()
        val array = JSONArray(json)
        return (0 until array.length()).map(array::getJSONObject)
            .filter { entry -> entry.optJSONObject("properties")?.optString("application.process.id")?.toLongOrNull()?.let(::owned) == true }
            .map { entry ->
                val channels = entry.getJSONObject("volume")
                val first = channels.getJSONObject(channels.keys().next())
                Stream(entry.getInt("index"), entry.getInt("sink"), first.getString("value_percent").trim().removeSuffix("%").toInt() / 100f)
            }
    }
}
