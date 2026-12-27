package me.kotwicha.nspotify

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.pow
import org.json.JSONArray
import org.json.JSONObject

private const val OUTPUT = "nspotify_eq_out"

object Equalizer {
    const val SINK = "nspotify_eq"
    const val LIMIT = 12f
    const val RATE = 48000.0
    val FREQUENCIES = listOf(31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
    val PRESETS = listOf(
        R.string.preset_flat to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        R.string.preset_bass to listOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0),
        R.string.preset_treble to listOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6),
        R.string.preset_vocal to listOf(-2, -2, -1, 1, 3, 4, 4, 2, 0, -1),
        R.string.preset_loudness to listOf(5, 4, 1, 0, -1, -1, 0, 1, 4, 5),
        R.string.preset_electronic to listOf(5, 4, 1, 0, -2, 1, 0, 1, 4, 5),
        R.string.preset_rock to listOf(4, 3, 2, 1, -1, -1, 1, 2, 3, 4),
        R.string.preset_acoustic to listOf(3, 3, 2, 1, 2, 1, 2, 3, 2, 1),
    ).map { (name, values) -> name to values.map { it.toFloat() } }

    private val settings = File(Paths.data, "equalizer.json")
    private val config = File(Paths.runtime, "equalizer.conf")
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "equalizer").apply { isDaemon = true } }
    private val pending = AtomicBoolean()
    private var process: Process? = null

    var enabled by mutableStateOf(false)
        private set
    var gains by mutableStateOf(List(FREQUENCIES.size) { 0f })
        private set
    var failed by mutableStateOf(false)
        private set

    fun start() {
        runCatching {
            val json = JSONObject(settings.readText())
            val stored = json.getJSONArray("gains")
            if (stored.length() == FREQUENCIES.size) gains = (0 until stored.length()).map { stored.getDouble(it).toFloat() }
            enabled = json.getBoolean("enabled")
        }
        Runtime.getRuntime().addShutdownHook(Thread { process?.destroy() })
        worker.execute {
            clearStale()
            if (enabled) launch()
        }
    }

    fun enable(value: Boolean) {
        if (enabled == value) return
        enabled = value
        save()
        worker.execute {
            if (value) {
                launch()
                Mixer.sync()
            } else {
                Mixer.release()
                shut()
            }
        }
    }

    fun set(band: Int, gain: Float) {
        update(gains.toMutableList().also { it[band] = gain.coerceIn(-LIMIT, LIMIT) })
    }

    fun update(next: List<Float>) {
        if (next == gains) return
        gains = next
        if (!pending.compareAndSet(false, true)) return
        worker.execute {
            pending.set(false)
            save()
            if (process?.isAlive == true) push()
        }
    }

    fun headroom(values: List<Float>): Double = 10.0.pow(-max(0f, values.max()) / 20.0)

    private fun save() {
        settings.writeText(JSONObject().put("enabled", enabled).put("gains", JSONArray(gains.map { it.toDouble() })).toString())
    }

    private fun label(band: Int) = when (band) {
        0 -> "bq_lowshelf"
        FREQUENCIES.lastIndex -> "bq_highshelf"
        else -> "bq_peaking"
    }

    fun width(band: Int) = if (band == 0 || band == FREQUENCIES.lastIndex) 0.9 else 1.41

    private fun write() {
        val values = gains
        val nodes = buildString {
            append("{ type = builtin name = preamp label = linear control = { Mult = ${headroom(values)} Add = 0.0 } }\n")
            FREQUENCIES.forEachIndexed { band, frequency ->
                append("{ type = builtin name = band$band label = ${label(band)} ")
                append("control = { Freq = $frequency Q = ${width(band)} Gain = ${values[band]} } }\n")
            }
        }
        val chain = listOf("preamp") + FREQUENCIES.indices.map { "band$it" }
        val links = chain.zipWithNext().joinToString("\n") { (from, to) -> "{ output = \"$from:Out\" input = \"$to:In\" }" }
        config.writeText(
            """
            context.spa-libs = {
                audio.convert.* = audioconvert/libspa-audioconvert
                support.* = support/libspa-support
            }
            context.modules = [
                { name = libpipewire-module-rt flags = [ ifexists nofail ] }
                { name = libpipewire-module-protocol-native }
                { name = libpipewire-module-client-node }
                { name = libpipewire-module-adapter }
                { name = libpipewire-module-filter-chain
                    args = {
                        node.description = "nspotify equalizer"
                        media.name = "nspotify equalizer"
                        audio.channels = 2
                        audio.position = [ FL FR ]
                        filter.graph = { nodes = [ $nodes ] links = [ $links ] }
                        capture.props = { node.name = "$SINK" media.class = Audio/Sink priority.session = 1 priority.driver = 1 }
                        playback.props = { node.name = "$OUTPUT" node.passive = true }
                    }
                }
            ]
            """.trimIndent(),
        )
    }

    private fun push() {
        val values = gains
        val params = buildString {
            append("\"preamp:Mult\" ${headroom(values)}")
            values.forEachIndexed { band, gain -> append(" \"band$band:Gain\" $gain") }
        }
        runCatching {
            ProcessBuilder("pw-cli", "set-param", SINK, "Props", "{ params = [ $params ] }")
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
                .start().waitFor(2, TimeUnit.SECONDS)
        }
    }

    private fun launch() {
        shut()
        write()
        process = runCatching {
            ProcessBuilder("pipewire", "-c", config.path)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        }.getOrNull()
        val alive = process?.let { !it.waitFor(500, TimeUnit.MILLISECONDS) } == true
        failed = !alive
    }

    private fun shut() {
        val current = process ?: return
        current.destroy()
        if (!current.waitFor(3, TimeUnit.SECONDS)) current.destroyForcibly()
        process = null
    }

    private fun clearStale() {
        ProcessHandle.allProcesses().filter { handle ->
            runCatching { File("/proc/${handle.pid()}/cmdline").readText().contains(config.path) }.getOrDefault(false)
        }.forEach { it.destroy() }
    }
}
