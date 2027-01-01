package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.Transport
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.model.Repeat
import me.kotwicha.nspotify.system.Mixer
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.component.time
import me.kotwicha.nspotify.ui.menu.change
import me.kotwicha.nspotify.ui.theme.muted

@Composable
internal fun Toggle(icon: Int, label: Int, active: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick,
        modifier = Modifier.size(40.dp),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) colors.primary else Color.Transparent,
            contentColor = if (active) colors.onPrimary else colors.onSurfaceVariant,
        ),
    ) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(22.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Seek(player: Player) {
    val now = position(player)
    var dragged by remember(player.track?.uri) { mutableStateOf<Float?>(null) }
    val length = player.duration.coerceAtLeast(1).toFloat()
    val state = remember(player.track?.uri, length) { SliderState(now.toFloat(), 0, 0f..length) }
    if (dragged == null) state.value = now.toFloat()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            time(dragged?.toLong() ?: now),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.muted,
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
        Slider(
            state = state,
            onValueChange = {
                state.value = it
                dragged = it
            },
            onValueChangeFinished = {
                dragged?.let { Spotify.seek(it.toLong()) }
                dragged = null
            },
            thumb = {
                Spacer(Modifier.size(width = 5.dp, height = 20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            },
            track = {
                LinearWavyProgressIndicator(
                    progress = { (state.value / length).coerceIn(0f, 1f) },
                    amplitude = { if (player.playing && dragged == null) 1f else 0f },
                    waveSpeed = if (player.playing) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp,
                    modifier = Modifier.fillMaxWidth().height(12.dp),
                )
            },
            modifier = Modifier.weight(1f).height(24.dp),
        )
        Text(time(player.duration), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.muted, modifier = Modifier.width(44.dp))
    }
}

@Composable
internal fun Transport(player: Player) {
    val episode = player.track?.type == ItemType.Episode
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (episode) {
            Toggle(R.drawable.ic_rewind, R.string.back_15, false) { Spotify.seek((player.positionNow() - 15000).coerceAtLeast(0)) }
        } else {
            Toggle(R.drawable.ic_shuffle, R.string.shuffle, player.shuffle) { Spotify.send("shuffle", params("on" to !player.shuffle)) }
        }
        IconButton(onClick = { Spotify.send("previous") }) {
            Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.previous), Modifier.size(28.dp))
        }
        FilledIconButton(
            onClick = { toggle(player) },
            shape = if (player.playing) RoundedCornerShape(14.dp) else CircleShape,
            modifier = Modifier.size(width = 64.dp, height = 44.dp),
        ) {
            Icon(
                painterResource(if (player.playing) R.drawable.ic_pause else R.drawable.ic_play),
                stringResource(if (player.playing) R.string.pause else R.string.play),
                Modifier.size(28.dp),
            )
        }
        IconButton(onClick = { Spotify.send("next") }) {
            Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next), Modifier.size(28.dp))
        }
        if (episode) {
            Toggle(R.drawable.ic_forward, R.string.forward_15, false) { Spotify.seek(player.positionNow() + 15000) }
        } else {
            Toggle(
                if (player.repeat == Repeat.Track) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                R.string.repeat,
                player.repeat != Repeat.Off,
            ) {
                Spotify.send("repeat", params("mode" to player.repeat.next().wire))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VolumeSlider(level: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_volume), stringResource(R.string.volume), Modifier.size(22.dp), tint = MaterialTheme.muted)
    }
    val state = remember { SliderState(level, 0, 0f..1f) }
    state.value = level
    Slider(
        state = state,
        onValueChange = {
            state.value = it
            onChange(it)
        },
        onValueChangeFinished = onDone,
        thumb = { Spacer(Modifier.size(width = 0.dp, height = 40.dp)) },
        track = {
            Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                Box(Modifier.fillMaxWidth(state.value).height(12.dp).background(MaterialTheme.colorScheme.primary))
            }
        },
        modifier = Modifier.width(120.dp).height(40.dp),
    )
}

@Composable
internal fun DeviceVolume(player: Player) {
    val device = player.devices.firstOrNull { it.active } ?: player.devices.firstOrNull { it.here }
    if (device == null || device.here) {
        LaunchedEffect(device?.id) {
            if (device != null && device.volume < 0.99f) {
                Spotify.send("volume", params("device" to device.id, "level" to 1.0))
            }
        }
        VolumeSlider(Mixer.volume, Mixer::change) {}
        return
    }
    if (!device.adjustable) return
    var chosen by remember(device.id) { mutableStateOf<Float?>(null) }
    var dragging by remember(device.id) { mutableStateOf(false) }
    LaunchedEffect(device.id) {
        snapshotFlow { chosen }.filterNotNull().conflate().collect {
            Spotify.send("volume", params("device" to device.id, "level" to it.toDouble()))
            delay(150)
        }
    }
    LaunchedEffect(device.id, dragging, device.volume) {
        if (!dragging && chosen != null) {
            delay(2000)
            chosen = null
        }
    }
    VolumeSlider(
        chosen ?: device.volume,
        {
            dragging = true
            chosen = it
        },
    ) { dragging = false }
}
