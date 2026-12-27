package me.kotwicha.nspotify.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import me.kotwicha.nspotify.Preferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import me.kotwicha.nspotify.Equalizer
import me.kotwicha.nspotify.R

object SettingsScreen {
    var open by mutableStateOf(false)
}

private fun response(band: Int, gain: Float, frequency: Double): Double {
    if (gain == 0f) return 0.0
    val a = 10.0.pow(gain / 40.0)
    val centre = 2 * PI * Equalizer.FREQUENCIES[band] / Equalizer.RATE
    val c = cos(centre)
    val alpha = sin(centre) / (2 * Equalizer.width(band))
    val shelf = 2 * sqrt(a) * alpha
    val numerator: DoubleArray
    val denominator: DoubleArray
    when (band) {
        0 -> {
            numerator = doubleArrayOf(a * (a + 1 - (a - 1) * c + shelf), 2 * a * (a - 1 - (a + 1) * c), a * (a + 1 - (a - 1) * c - shelf))
            denominator = doubleArrayOf(a + 1 + (a - 1) * c + shelf, -2 * (a - 1 + (a + 1) * c), a + 1 + (a - 1) * c - shelf)
        }
        Equalizer.FREQUENCIES.lastIndex -> {
            numerator = doubleArrayOf(a * (a + 1 + (a - 1) * c + shelf), -2 * a * (a - 1 + (a + 1) * c), a * (a + 1 + (a - 1) * c - shelf))
            denominator = doubleArrayOf(a + 1 - (a - 1) * c + shelf, 2 * (a - 1 - (a + 1) * c), a + 1 - (a - 1) * c - shelf)
        }
        else -> {
            numerator = doubleArrayOf(1 + alpha * a, -2 * c, 1 - alpha * a)
            denominator = doubleArrayOf(1 + alpha / a, -2 * c, 1 - alpha / a)
        }
    }
    val w = 2 * PI * frequency / Equalizer.RATE
    fun power(k: DoubleArray): Double {
        val real = k[0] + k[1] * cos(w) + k[2] * cos(2 * w)
        val imaginary = k[1] * sin(w) + k[2] * sin(2 * w)
        return real * real + imaginary * imaginary
    }
    return 10 * log10(power(numerator) / power(denominator))
}

private fun label(frequency: Double): String = when {
    frequency >= 1000 -> "${(frequency / 1000).roundToInt()}k"
    else -> "${frequency.toInt()}"
}

private fun decibels(value: Float): String = if (value > 0) "+${value.roundToInt()}" else "${value.roundToInt()}"

@Composable
private fun Graph() {
    val colors = MaterialTheme.colorScheme
    val gains = Equalizer.gains
    val bands = Equalizer.FREQUENCIES.size
    Canvas(
        Modifier.fillMaxWidth().height(260.dp).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val band = (down.position.x / size.width * bands).toInt().coerceIn(0, bands - 1)
                val inset = 12.dp.toPx()
                fun move(y: Float) {
                    val share = ((y - inset) / (size.height - inset * 2)).coerceIn(0f, 1f)
                    Equalizer.set(band, ((1 - share * 2) * Equalizer.LIMIT).roundToInt().toFloat())
                }
                move(down.position.y)
                drag(down.id) {
                    it.consume()
                    move(it.position.y)
                }
            }
        },
    ) {
        val inset = 12.dp.toPx()
        fun height(value: Double) = (inset + (1 - value / Equalizer.LIMIT) / 2 * (size.height - inset * 2)).toFloat()
        fun column(band: Int) = (band + 0.5f) / bands * size.width
        listOf(-12.0, -6.0, 0.0, 6.0, 12.0).forEach { line ->
            drawLine(
                colors.outlineVariant.copy(alpha = if (line == 0.0) 1f else 0.4f),
                Offset(0f, height(line)),
                Offset(size.width, height(line)),
                1.dp.toPx(),
            )
        }
        repeat(bands) { band ->
            drawLine(colors.outlineVariant.copy(alpha = 0.4f), Offset(column(band), inset), Offset(column(band), size.height - inset), 4.dp.toPx())
        }
        val curve = Path()
        val area = Path()
        area.moveTo(0f, height(0.0))
        val steps = 240
        for (step in 0..steps) {
            val x = step.toFloat() / steps * size.width
            val frequency = Equalizer.FREQUENCIES.first() * 2.0.pow(step.toDouble() / steps * bands - 0.5)
            val total = (0 until bands).sumOf { response(it, gains[it], frequency) }
            val y = height(total.coerceIn(-Equalizer.LIMIT.toDouble(), Equalizer.LIMIT.toDouble()))
            if (step == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
            area.lineTo(x, y)
        }
        area.lineTo(size.width, height(0.0))
        area.close()
        drawPath(area, colors.primary.copy(alpha = 0.18f))
        drawPath(curve, colors.primary, style = Stroke(3.dp.toPx()))
        repeat(bands) { band ->
            val centre = Offset(column(band), height(gains[band].toDouble()))
            drawCircle(colors.surfaceContainerLow, 10.dp.toPx(), centre)
            drawCircle(colors.primary, 7.dp.toPx(), centre)
        }
    }
}

@Composable
private fun Labels(values: List<String>) {
    Row(Modifier.fillMaxWidth()) {
        values.forEach {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Settings() {
    if (!SettingsScreen.open) return
    Dialog(onDismissRequest = { SettingsScreen.open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.padding(12.dp).widthIn(max = 720.dp).fillMaxWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(if (Screen.narrow) 18.dp else 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { SettingsScreen.open = false }) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close))
                    }
                }
                Text(stringResource(R.string.playback_settings), style = MaterialTheme.typography.titleLarge)
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.bluetooth_pause), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.bluetooth_pause_detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.muted,
                            )
                        }
                        Switch(Preferences.bluetoothPause, onCheckedChange = Preferences::allowBluetoothPause)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.equalizer), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Switch(Equalizer.enabled, onCheckedChange = Equalizer::enable)
                }
                if (Equalizer.failed) Text(stringResource(R.string.equalizer_failed), color = MaterialTheme.colorScheme.error)
                Column(Modifier.alpha(if (Equalizer.enabled) 1f else 0.45f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Equalizer.PRESETS.forEach { (name, values) ->
                            FilterChip(
                                selected = Equalizer.gains == values,
                                onClick = {
                                    Equalizer.enable(true)
                                    Equalizer.update(values)
                                },
                                label = { Text(stringResource(name)) },
                            )
                        }
                    }
                    Labels(Equalizer.gains.map(::decibels))
                    Graph()
                    Labels(Equalizer.FREQUENCIES.map(::label))
                }
            }
        }
    }
}
