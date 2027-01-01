package me.kotwicha.nspotify.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.Download
import me.kotwicha.nspotify.DownloadEvent
import me.kotwicha.nspotify.DownloadEventKind
import me.kotwicha.nspotify.DownloadState
import me.kotwicha.nspotify.Downloads
import me.kotwicha.nspotify.Item
import me.kotwicha.nspotify.Offline
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.Spotify

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.2f GB".format(bytes / 1e9)
    bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000L -> "%.0f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

private fun formatTime(time: Long): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(time))

@Composable
fun DownloadIcon() {
    val active = Downloads.entries.filter { it.state == DownloadState.Active }
    val sized = active.filter { it.total > 0 }
    val total = sized.sumOf { it.total }
    val done = sized.sumOf { it.bytes }
    Box(contentAlignment = Alignment.Center) {
        if (active.isNotEmpty()) {
            if (sized.isEmpty()) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp)
            } else {
                CircularProgressIndicator(
                    progress = { done.toFloat() / total },
                    modifier = Modifier.size(36.dp),
                    strokeWidth = 3.dp,
                )
            }
        }
        Icon(painterResource(R.drawable.ic_download), stringResource(R.string.downloads))
    }
}

@Composable
private fun DownloadRow(entry: Download, current: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val item = entry.item
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (current) colors.secondaryContainer else colors.surface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        Row(
            Modifier.clickable(onClick = onClick).padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Art(Downloads.image(item), Modifier.size(52.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (current) colors.primary else colors.onSurface,
                )
                Text(
                    when (entry.state) {
                        DownloadState.Queued -> stringResource(R.string.download_queued)
                        DownloadState.Active -> stringResource(
                            R.string.download_progress,
                            stringResource(R.string.downloading),
                            (entry.progress * 100).toInt(),
                            formatSize(entry.speed),
                        )
                        DownloadState.Failed -> stringResource(R.string.download_failed)
                        DownloadState.Done -> item.subtitle
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (entry.state == DownloadState.Failed) colors.error else MaterialTheme.muted,
                )
                if (entry.state == DownloadState.Active) {
                    LinearProgressIndicator(
                        progress = { entry.progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
            IconButton(onClick = { Downloads.remove(item.uri) }) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.remove_download), tint = MaterialTheme.muted)
            }
        }
    }
}

@Composable
private fun Summary() {
    val active = Downloads.entries.filter { it.state == DownloadState.Active }
    val waiting = Downloads.entries.count { it.state == DownloadState.Queued }
    val done = Downloads.entries.count { it.state == DownloadState.Done }
    val failed = Downloads.entries.count { it.state == DownloadState.Failed }
    val speed = active.sumOf { it.speed }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (active.isEmpty()) stringResource(R.string.download_idle) else stringResource(R.string.download_rate, formatSize(speed)),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.download_counts, active.size, waiting, done, failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.muted,
            )
        }
    }
}

private fun stream(item: Item) {
    Spotify.send("play", params("context" to (item.albumUri ?: item.uri), "track" to item.uri, "uid" to null))
}

@Composable
private fun ColumnScope.QueueTab(bottom: PaddingValues) {
    val queued = Downloads.entries.filter { it.state != DownloadState.Done }
    if (Downloads.entries.isEmpty()) {
        EmptyState(R.drawable.ic_download, stringResource(R.string.downloads_empty), Modifier.weight(1f))
    } else {
        LazyColumn(Modifier.weight(1f), contentPadding = bottom) {
            item { Summary() }
            if (queued.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.download_queue_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            }
            items(queued, key = { it.item.uri }) { entry ->
                DownloadRow(entry, Spotify.player?.track?.uri == entry.item.uri) {
                    if (entry.state == DownloadState.Failed) Downloads.add(listOf(entry.item)) else stream(entry.item)
                }
            }
        }
    }
}

@Composable
private fun LogRow(event: DownloadEvent) {
    val colors = MaterialTheme.colorScheme
    val failed = event.kind == DownloadEventKind.Failed
    val label = when (event.kind) {
        DownloadEventKind.Queued -> stringResource(R.string.log_queued)
        DownloadEventKind.Started -> stringResource(R.string.log_started)
        DownloadEventKind.Finished -> stringResource(R.string.log_finished)
        DownloadEventKind.Failed -> stringResource(R.string.log_failed)
        DownloadEventKind.Cancelled -> stringResource(R.string.log_cancelled)
        DownloadEventKind.Removed -> stringResource(R.string.log_removed)
        DownloadEventKind.Waiting -> stringResource(R.string.log_waiting)
        DownloadEventKind.Note -> event.reason
    }
    val detail = when (event.kind) {
        DownloadEventKind.Finished -> formatSize(event.bytes)
        DownloadEventKind.Failed -> event.reason
        else -> ""
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(formatTime(event.time), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.muted)
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (failed) colors.error else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                event.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (failed) colors.error else MaterialTheme.muted,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.LogTab(bottom: PaddingValues) {
    if (Downloads.log.isEmpty()) {
        EmptyState(R.drawable.ic_download, stringResource(R.string.download_log_empty), Modifier.weight(1f))
    } else {
        LazyColumn(Modifier.weight(1f), contentPadding = bottom) {
            items(Downloads.log) { event -> LogRow(event) }
        }
    }
}

@Composable
fun DownloadsScreen(bottom: PaddingValues) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        PageBar(stringResource(R.string.downloads))
        PrimaryTabRow(selectedTabIndex = tab) {
            androidx.compose.material3.Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(stringResource(R.string.download_queue)) },
            )
            androidx.compose.material3.Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(stringResource(R.string.download_log)) },
            )
        }
        if (tab == 0) QueueTab(bottom) else LogTab(bottom)
    }
}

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
