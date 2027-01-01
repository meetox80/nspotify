package me.kotwicha.nspotify.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.download.DownloadState
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.playback.Offline
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.screen.ScreenTitle
import me.kotwicha.nspotify.ui.theme.muted

@Composable
fun OfflineScreen() {
    val ready = Downloads.entries.filter { it.state == DownloadState.Done }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ScreenTitle(stringResource(R.string.offline))
        if (ready.isEmpty()) {
            EmptyState(R.drawable.ic_download, stringResource(R.string.offline_empty), Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(ready, key = { it.item.uri }) { entry ->
                    DownloadRow(entry, Offline.track?.uri == entry.item.uri) {
                        Offline.play(ready.map { it.item }, ready.indexOf(entry))
                    }
                }
            }
        }
        Offline.track?.let { OfflinePlayer(it) }
    }
}

@Composable
private fun OfflinePlayer(item: Item) {
    var position by remember(item.uri) { mutableLongStateOf(0) }
    var dragged by remember(item.uri) { mutableStateOf<Float?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(item.uri, Offline.playing, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                position = Offline.position()
                delay(250)
            } while (Offline.playing)
        }
    }
    val duration = Offline.duration().coerceAtLeast(1)
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Art(Downloads.image(item), Modifier.size(52.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.subtitle, color = MaterialTheme.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { Offline.previous() }) {
                    Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.previous))
                }
                FilledIconButton(onClick = { Offline.toggle() }) {
                    Icon(
                        painterResource(if (Offline.playing) R.drawable.ic_pause else R.drawable.ic_play),
                        stringResource(if (Offline.playing) R.string.pause else R.string.play),
                    )
                }
                IconButton(onClick = { Offline.next() }) {
                    Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next))
                }
            }
            Slider(
                value = dragged ?: (position.toFloat() / duration),
                onValueChange = { dragged = it },
                onValueChangeFinished = {
                    dragged?.let {
                        position = (it * duration).toLong()
                        Offline.seek(position)
                    }
                    dragged = null
                },
            )
        }
    }
}
