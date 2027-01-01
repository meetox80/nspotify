package me.kotwicha.nspotify.ui.downloads

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.download.Download
import me.kotwicha.nspotify.download.DownloadState
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.screen.PageBar
import me.kotwicha.nspotify.ui.theme.muted

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.2f GB".format(bytes / 1e9)
    bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000L -> "%.0f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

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
internal fun DownloadRow(entry: Download, current: Boolean, onClick: () -> Unit) {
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
