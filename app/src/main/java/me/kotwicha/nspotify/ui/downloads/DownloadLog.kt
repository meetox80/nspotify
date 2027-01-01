package me.kotwicha.nspotify.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.download.DownloadEvent
import me.kotwicha.nspotify.download.DownloadEventKind
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.theme.muted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatTime(time: Long): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(time))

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
internal fun ColumnScope.LogTab(bottom: PaddingValues) {
    if (Downloads.log.isEmpty()) {
        EmptyState(R.drawable.ic_download, stringResource(R.string.download_log_empty), Modifier.weight(1f))
    } else {
        LazyColumn(Modifier.weight(1f), contentPadding = bottom) {
            items(Downloads.log) { event -> LogRow(event) }
        }
    }
}
