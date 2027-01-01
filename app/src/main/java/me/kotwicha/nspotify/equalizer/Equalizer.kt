package me.kotwicha.nspotify.equalizer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object Equalizer {
    const val LIMIT = 12f
    const val RATE = 48000.0
    const val MIN_FREQUENCY = 20.0
    const val MAX_FREQUENCY = 20000.0
    const val MIN_Q = 0.1f
    const val MAX_Q = 18f
    const val MAX_BANDS = 24
    const val CURVE_STEPS = 480

    enum class Kind(val label: Int, val gain: Boolean, val q: Boolean) {
        Bell(R.string.eq_bell, true, true),
        LowShelf(R.string.eq_low_shelf, true, false),
        HighShelf(R.string.eq_high_shelf, true, false),
        LowCut(R.string.eq_low_cut, false, true),
        HighCut(R.string.eq_high_cut, false, true),
        Notch(R.string.eq_notch, false, true),
    }

    data class Band(val id: Int, val kind: Kind, val frequency: Double, val gain: Float, val q: Float, val on: Boolean)

    private val STANDARD = listOf(31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

    private fun defaults() = STANDARD.mapIndexed { id, frequency ->
        val kind = when (id) {
            0 -> Kind.LowShelf
            STANDARD.lastIndex -> Kind.HighShelf
            else -> Kind.Bell
        }
        Band(id, kind, frequency, 0f, if (kind == Kind.Bell) 1.41f else 0.9f, true)
    }

    var enabled by mutableStateOf(false)
        private set
    var bands by mutableStateOf(defaults())
        private set
    var selected: Int? by mutableStateOf(null)

    fun enable(value: Boolean) {
        if (enabled == value) return
        enabled = value
        publish()
    }

    fun add(frequency: Double, gain: Float): Int? {
        if (bands.size >= MAX_BANDS) return null
        val id = (bands.maxOfOrNull { it.id } ?: -1) + 1
        commit(bands + Band(id, Kind.Bell, frequency, gain, 1.41f, true).normalized())
        selected = id
        return id
    }

    fun edit(id: Int, change: (Band) -> Band) = commit(bands.map { if (it.id == id) change(it).normalized() else it })

    fun remove(id: Int) = commit(bands.filterNot { it.id == id })

    suspend fun refresh() {
        runCatching {
            val state = Spotify.call("equalizerState")
            state.optJSONArray("bands")?.let { array ->
                bands = List(array.length()) { parse(array.getJSONObject(it)) }.distinctBy { it.id }.take(MAX_BANDS)
            }
            enabled = state.optBoolean("enabled", enabled)
        }
    }

    fun frequencyAt(step: Int): Double = MIN_FREQUENCY * (MAX_FREQUENCY / MIN_FREQUENCY).pow(step.toDouble() / CURVE_STEPS)

    fun decibels(active: List<Band>, frequency: Double): Double = active.sumOf { response(it, frequency) }

    private fun headroom(active: List<Band>): Double {
        val peak = (0..CURVE_STEPS).maxOf { decibels(active, frequencyAt(it)) }
        return 10.0.pow(-max(0.0, peak) / 20.0)
    }

    private fun commit(next: List<Band>) {
        if (next == bands) return
        bands = next
        publish()
    }

    private fun publish() {
        val array = JSONArray(
            bands.map { band ->
                JSONObject()
                    .put("id", band.id)
                    .put("kind", band.kind.name)
                    .put("frequency", band.frequency)
                    .put("gain", band.gain.toDouble())
                    .put("q", band.q.toDouble())
                    .put("on", band.on)
            },
        )
        val state = JSONObject()
            .put("enabled", enabled)
            .put("headroom", headroom(bands.filter { it.on }))
            .put("bands", array)
        Spotify.send("equalizer", state)
    }

    private fun Band.normalized() = copy(
        frequency = frequency.coerceIn(MIN_FREQUENCY, MAX_FREQUENCY),
        gain = (gain.coerceIn(-LIMIT, LIMIT) * 10).roundToInt() / 10f,
        q = q.coerceIn(MIN_Q, MAX_Q),
    )

    private fun parse(entry: JSONObject) = Band(
        entry.getInt("id"),
        Kind.valueOf(entry.getString("kind")),
        entry.getDouble("frequency").coerceIn(MIN_FREQUENCY, MAX_FREQUENCY),
        entry.getDouble("gain").toFloat().coerceIn(-LIMIT, LIMIT),
        entry.getDouble("q").toFloat().coerceIn(MIN_Q, MAX_Q),
        entry.getBoolean("on"),
    )

    private fun response(band: Band, frequency: Double): Double {
        if (band.kind.gain && band.gain == 0f) return 0.0
        val gain = band.gain.toDouble()
        val q = band.q.toDouble()
        val a = 10.0.pow(gain / 40.0)
        val centre = 2 * PI * band.frequency / RATE
        val c = cos(centre)
        val alpha = if (band.kind.q) sin(centre) / (2 * q) else sin(centre) / 2 * sqrt(2.0)
        val shelf = 2 * sqrt(a) * alpha
        val (numerator, denominator) = when (band.kind) {
            Kind.Bell -> doubleArrayOf(1 + alpha * a, -2 * c, 1 - alpha * a) to doubleArrayOf(1 + alpha / a, -2 * c, 1 - alpha / a)
            Kind.LowShelf -> doubleArrayOf(
                a * (a + 1 - (a - 1) * c + shelf),
                2 * a * (a - 1 - (a + 1) * c),
                a * (a + 1 - (a - 1) * c - shelf),
            ) to doubleArrayOf(a + 1 + (a - 1) * c + shelf, -2 * (a - 1 + (a + 1) * c), a + 1 + (a - 1) * c - shelf)
            Kind.HighShelf -> doubleArrayOf(
                a * (a + 1 + (a - 1) * c + shelf),
                -2 * a * (a - 1 + (a + 1) * c),
                a * (a + 1 + (a - 1) * c - shelf),
            ) to doubleArrayOf(a + 1 - (a - 1) * c + shelf, 2 * (a - 1 - (a + 1) * c), a + 1 - (a - 1) * c - shelf)
            Kind.LowCut -> doubleArrayOf((1 + c) / 2, -(1 + c), (1 + c) / 2) to doubleArrayOf(1 + alpha, -2 * c, 1 - alpha)
            Kind.HighCut -> doubleArrayOf((1 - c) / 2, 1 - c, (1 - c) / 2) to doubleArrayOf(1 + alpha, -2 * c, 1 - alpha)
            Kind.Notch -> doubleArrayOf(1.0, -2 * c, 1.0) to doubleArrayOf(1 + alpha, -2 * c, 1 - alpha)
        }
        val w = 2 * PI * frequency / RATE
        fun power(k: DoubleArray): Double {
            val real = k[0] + k[1] * cos(w) + k[2] * cos(2 * w)
            val imaginary = k[1] * sin(w) + k[2] * sin(2 * w)
            return real * real + imaginary * imaginary
        }
        return 10 * log10(power(numerator) / power(denominator))
    }
}
