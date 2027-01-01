package me.kotwicha.nspotify.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.equalizer.Equalizer
import me.kotwicha.nspotify.equalizer.Equalizer.Band
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private val TICKS = listOf(20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0, 20000.0)

private val MARKS = listOf(-12, -6, 0, 6, 12)

internal fun logFraction(value: Double, min: Double, max: Double) = (log10(value / min) / log10(max / min)).toFloat()

internal fun logValue(fraction: Float, min: Double, max: Double) = min * (max / min).pow(fraction.toDouble())

internal fun bandColor(id: Int): Color = Color.hsv((id * 137.5f) % 360f, 0.5f, 0.95f)

private fun label(frequency: Double): String = when {
    frequency >= 1000 -> "${(frequency / 1000).roundToInt()}k"
    else -> "${frequency.toInt()}"
}

private fun decibelsText(mark: Int): String = when {
    mark > 0 -> "+$mark"
    mark < 0 -> "\u2212${-mark}"
    else -> "0"
}

internal fun frequencyText(frequency: Double): String =
    if (frequency >= 1000) String.format("%.2f kHz", frequency / 1000) else String.format("%.0f Hz", frequency)

internal fun gainText(gain: Float): String = String.format("%+.1f dB", gain)

internal fun qText(q: Float): String = String.format("%.2f", q)

private fun readoutText(band: Band): String = buildString {
    append(frequencyText(band.frequency))
    if (band.kind.gain) append("  \u00b7  ").append(gainText(band.gain))
    if (band.kind.q) append("  \u00b7  Q ").append(qText(band.q))
}

private class Plot(val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    fun x(frequency: Double): Float = x0 + (x1 - x0) * logFraction(frequency, Equalizer.MIN_FREQUENCY, Equalizer.MAX_FREQUENCY)

    fun frequency(x: Float): Double =
        logValue(((x - x0) / (x1 - x0)).coerceIn(0f, 1f), Equalizer.MIN_FREQUENCY, Equalizer.MAX_FREQUENCY)

    fun y(gain: Double): Float = y0 + ((1 - gain / Equalizer.LIMIT) / 2 * (y1 - y0)).toFloat()

    fun gain(y: Float): Float = (1 - 2 * ((y - y0) / (y1 - y0)).coerceIn(0f, 1f)) * Equalizer.LIMIT

    fun node(band: Band) = Offset(x(band.frequency), y(if (band.kind.gain) band.gain.toDouble() else 0.0))

    fun trace(gain: (Double) -> Double): Path {
        val path = Path()
        val limit = Equalizer.LIMIT.toDouble()
        for (step in 0..Equalizer.CURVE_STEPS) {
            val frequency = Equalizer.frequencyAt(step)
            val x = x(frequency)
            val y = y(gain(frequency).coerceIn(-limit, limit))
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        return path
    }
}

private fun Density.plot(width: Float, height: Float) =
    Plot(40.dp.toPx(), 12.dp.toPx(), width - 16.dp.toPx(), height - 28.dp.toPx())

private fun nearest(plot: Plot, point: Offset, radius: Float): Band? =
    Equalizer.bands.map { it to (plot.node(it) - point).getDistance() }
        .filter { it.second <= radius }
        .minByOrNull { it.second }?.first

private fun Band.placed(plot: Plot, point: Offset) = copy(
    frequency = plot.frequency(point.x),
    gain = if (kind.gain) plot.gain(point.y) else gain,
)

@Composable
internal fun Graph() {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.typography.labelSmall
    val readout = MaterialTheme.typography.labelMedium
    Canvas(
        Modifier.fillMaxWidth().height(320.dp).pointerInput(Unit) { edit() }.pointerInput(Unit) { wheel() },
    ) {
        val plot = plot(size.width, size.height)
        val active = Equalizer.bands.filter { it.on }
        val zero = plot.y(0.0)
        val faint = colors.onSurfaceVariant.copy(alpha = 0.7f)
        val corner = CornerRadius(14.dp.toPx())
        drawRoundRect(colors.surfaceContainerLowest, cornerRadius = corner)
        drawRoundRect(colors.outlineVariant.copy(alpha = 0.35f), cornerRadius = corner, style = Stroke(1.dp.toPx()))
        TICKS.forEach { frequency ->
            val x = plot.x(frequency)
            drawLine(colors.outlineVariant.copy(alpha = 0.18f), Offset(x, plot.y0), Offset(x, plot.y1), 1.dp.toPx())
            val text = measurer.measure(label(frequency), axis)
            drawText(text, color = faint, topLeft = Offset(x - text.size.width / 2, plot.y1 + 8.dp.toPx()))
        }
        MARKS.forEach { mark ->
            val y = plot.y(mark.toDouble())
            val zeroLine = mark == 0
            drawLine(
                colors.outlineVariant.copy(alpha = if (zeroLine) 0.6f else 0.18f),
                Offset(plot.x0, y),
                Offset(plot.x1, y),
                if (zeroLine) 1.5.dp.toPx() else 1.dp.toPx(),
            )
            val text = measurer.measure(decibelsText(mark), axis)
            drawText(text, color = faint, topLeft = Offset(plot.x0 - 8.dp.toPx() - text.size.width, y - text.size.height / 2))
        }
        val response = plot.trace { Equalizer.decibels(active, it) }
        val fill = Path().apply {
            addPath(response)
            lineTo(plot.x1, zero)
            lineTo(plot.x0, zero)
            close()
        }
        drawPath(fill, colors.primary.copy(alpha = 0.14f))
        Equalizer.bands.firstOrNull { it.id == Equalizer.selected && it.on }?.let { band ->
            drawPath(plot.trace { Equalizer.decibels(listOf(band), it) }, bandColor(band.id).copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx()))
        }
        drawPath(response, colors.primary, style = Stroke(2.dp.toPx()))
        Equalizer.bands.forEach { band ->
            val center = plot.node(band)
            val tint = if (band.on) bandColor(band.id) else colors.outlineVariant
            if (band.id == Equalizer.selected) drawCircle(tint.copy(alpha = 0.22f), 14.dp.toPx(), center)
            drawCircle(tint, 7.dp.toPx(), center)
            drawCircle(colors.surfaceContainerLowest, 7.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
        }
        Equalizer.bands.firstOrNull { it.id == Equalizer.selected }?.let { band ->
            val text = measurer.measure(readoutText(band), readout)
            val center = plot.node(band)
            val padX = 8.dp.toPx()
            val padY = 4.dp.toPx()
            val width = text.size.width + padX * 2
            val height = text.size.height + padY * 2
            val left = (center.x - width / 2).coerceIn(plot.x0, plot.x1 - width)
            val above = center.y - 16.dp.toPx() - height
            val top = if (above < plot.y0) center.y + 16.dp.toPx() else above
            drawRoundRect(colors.surfaceContainerHighest, Offset(left, top), Size(width, height), CornerRadius(8.dp.toPx()))
            drawText(text, color = colors.onSurface, topLeft = Offset(left + padX, top + padY))
        }
    }
}

private suspend fun PointerInputScope.edit() {
    var lastTap = 0L
    var lastBand: Int? = null
    var lastEmpty = 0L
    var lastEmptyAt = Offset.Zero
    awaitEachGesture {
        val down = awaitFirstDown()
        val plot = plot(size.width.toFloat(), size.height.toFloat())
        val now = System.currentTimeMillis()
        val hit = nearest(plot, down.position, 14.dp.toPx())
        if (hit == null) {
            val doubleTap = now - lastEmpty < 400 && (down.position - lastEmptyAt).getDistance() < 24.dp.toPx()
            if (doubleTap) {
                Equalizer.add(plot.frequency(down.position.x), plot.gain(down.position.y))
                lastEmpty = 0L
            } else {
                Equalizer.selected = null
                lastEmpty = now
                lastEmptyAt = down.position
            }
            waitForUpOrCancellation()
            return@awaitEachGesture
        }
        Equalizer.selected = hit.id
        var moved = false
        drag(down.id) { change ->
            change.consume()
            moved = true
            Equalizer.edit(hit.id) { it.placed(plot, change.position) }
        }
        if (!moved) {
            if (lastBand == hit.id && now - lastTap < 400) {
                Equalizer.edit(hit.id) { if (it.kind.gain) it.copy(gain = 0f) else it }
                lastBand = null
            } else {
                lastBand = hit.id
                lastTap = now
            }
        }
    }
}

private suspend fun PointerInputScope.wheel() {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.first()
            val plot = plot(size.width.toFloat(), size.height.toFloat())
            val band = nearest(plot, change.position, 14.dp.toPx()) ?: continue
            if (!band.kind.q) continue
            Equalizer.selected = band.id
            Equalizer.edit(band.id) { it.copy(q = it.q * 2f.pow(-change.scrollDelta.y / 4)) }
            change.consume()
        }
    }
}
