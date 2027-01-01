package me.kotwicha.nspotify.ui.equalizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.equalizer.Equalizer
import me.kotwicha.nspotify.equalizer.Equalizer.Band
import me.kotwicha.nspotify.equalizer.Equalizer.Kind
import me.kotwicha.nspotify.ui.navigation.Editor
import me.kotwicha.nspotify.ui.theme.muted

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Bands() {
    val colors = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Equalizer.bands.forEachIndexed { index, band ->
            val selected = band.id == Equalizer.selected
            Surface(
                onClick = { Equalizer.selected = band.id },
                shape = MaterialTheme.shapes.small,
                color = if (selected) colors.surfaceContainerHighest else colors.surfaceContainerLow,
                border = BorderStroke(1.dp, if (selected) colors.onSurfaceVariant else colors.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.alpha(if (band.on) 1f else 0.5f),
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(bandColor(band.id), CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text("${index + 1}", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Surface(
            onClick = { Equalizer.add(1000.0, 0f) },
            enabled = Equalizer.bands.size < Equalizer.MAX_BANDS,
            shape = MaterialTheme.shapes.small,
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.eq_add_band), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun KindMenu(band: Band) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(stringResource(band.kind.label)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Kind.entries.forEach { kind ->
                DropdownMenuItem(
                    text = { Text(stringResource(kind.label)) },
                    onClick = {
                        open = false
                        Equalizer.edit(band.id) { it.copy(kind = kind) }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Parameter(label: String, value: String, fraction: Float, tint: Color, onChange: (Float) -> Unit) {
    val state = remember { SliderState(fraction, 0, 0f..1f) }
    state.value = fraction
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.muted, modifier = Modifier.width(84.dp))
        Slider(
            state = state,
            onValueChange = {
                state.value = it
                onChange(it)
            },
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
    }
}

@Composable
private fun Inspector(band: Band, number: Int) {
    val colors = MaterialTheme.colorScheme
    val tint = bandColor(band.id)
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHighest) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(tint, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.eq_band, number), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                KindMenu(band)
                Switch(band.on, onCheckedChange = { on -> Equalizer.edit(band.id) { it.copy(on = on) } })
                IconButton(onClick = { Equalizer.remove(band.id) }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.eq_remove_band))
                }
            }
            Parameter(
                stringResource(R.string.eq_frequency),
                frequencyText(band.frequency),
                logFraction(band.frequency, Equalizer.MIN_FREQUENCY, Equalizer.MAX_FREQUENCY),
                tint,
            ) { fraction ->
                Equalizer.edit(band.id) { it.copy(frequency = logValue(fraction, Equalizer.MIN_FREQUENCY, Equalizer.MAX_FREQUENCY)) }
            }
            if (band.kind.gain) {
                Parameter(
                    stringResource(R.string.eq_gain),
                    gainText(band.gain),
                    (band.gain + Equalizer.LIMIT) / (2 * Equalizer.LIMIT),
                    tint,
                ) { fraction ->
                    Equalizer.edit(band.id) { it.copy(gain = fraction * 2 * Equalizer.LIMIT - Equalizer.LIMIT) }
                }
            }
            if (band.kind.q) {
                Parameter(
                    stringResource(R.string.eq_q),
                    qText(band.q),
                    logFraction(band.q.toDouble(), Equalizer.MIN_Q.toDouble(), Equalizer.MAX_Q.toDouble()),
                    tint,
                ) { fraction ->
                    Equalizer.edit(band.id) { it.copy(q = logValue(fraction, Equalizer.MIN_Q.toDouble(), Equalizer.MAX_Q.toDouble()).toFloat()) }
                }
            }
        }
    }
}

@Composable
private fun Editor() {
    val index = Equalizer.bands.indexOfFirst { it.id == Equalizer.selected }
    if (index >= 0) {
        Inspector(Equalizer.bands[index], index + 1)
    } else {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Text(
                stringResource(R.string.eq_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }
    }
}
