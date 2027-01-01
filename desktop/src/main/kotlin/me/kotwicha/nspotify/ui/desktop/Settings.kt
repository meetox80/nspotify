package me.kotwicha.nspotify.ui.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.host.Preferences
import me.kotwicha.nspotify.ui.equalizer.EqualizerPanel
import me.kotwicha.nspotify.ui.theme.muted

object SettingsScreen {
    var open by mutableStateOf(false)
}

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
                EqualizerPanel()
            }
        }
    }
}
