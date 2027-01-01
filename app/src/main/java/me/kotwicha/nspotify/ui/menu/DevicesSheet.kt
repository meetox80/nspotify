package me.kotwicha.nspotify.ui.menu

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Device
import me.kotwicha.nspotify.model.DeviceKind
import me.kotwicha.nspotify.ui.component.SheetAction
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.navigation.Nav

private fun deviceIcon(kind: DeviceKind) = when (kind) {
    DeviceKind.Computer -> R.drawable.ic_computer
    DeviceKind.Smartphone -> R.drawable.ic_phone
    DeviceKind.Speaker -> R.drawable.ic_speaker
    DeviceKind.Tv -> R.drawable.ic_tv
    DeviceKind.Other -> R.drawable.ic_devices
}

@Composable
private fun Volume(device: Device) {
    var level by remember(device.id, device.volume) { mutableFloatStateOf(device.volume) }
    Row(Modifier.padding(horizontal = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_volume), stringResource(R.string.volume))
        Slider(
            value = level,
            onValueChange = { level = it },
            onValueChangeFinished = { Spotify.send("volume", params("device" to device.id, "level" to level.toDouble())) },
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSheet() {
    if (!Nav.devices) return
    val devices = Spotify.player?.devices.orEmpty()
    ModalBottomSheet(onDismissRequest = { Nav.devices = false }) {
        Text(
            stringResource(R.string.devices),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 24.dp, bottom = 16.dp),
        )
        devices.forEachIndexed { index, device ->
            val name = if (device.here) stringResource(R.string.this_phone) else device.name
            val label = if (device.active) stringResource(R.string.playing_on, name) else name
            SheetAction(deviceIcon(device.kind), label, index, devices.size) {
                if (!device.active) Spotify.send("transfer", params("device" to device.id))
            }
            if (device.active && device.adjustable && !device.here) Volume(device)
        }
        Spacer(Modifier.height(24.dp).navigationBarsPadding())
    }
}
