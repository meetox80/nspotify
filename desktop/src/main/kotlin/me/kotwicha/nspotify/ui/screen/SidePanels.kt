package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.Transport
import me.kotwicha.nspotify.bridge.objects
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.component.LikeButton
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.desktop.ArtistCard
import me.kotwicha.nspotify.ui.desktop.ListRow
import me.kotwicha.nspotify.ui.desktop.LyricsPreview
import me.kotwicha.nspotify.ui.desktop.Screen
import me.kotwicha.nspotify.ui.desktop.ScrollList
import me.kotwicha.nspotify.ui.desktop.Selection
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Menu
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.muted

@Composable
private fun PanelTitle(title: String) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = { Panel.side = null }) {
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close))
        }
    }
}

@Composable
private fun QueueList(player: Player) {
    if (player.queue.isEmpty()) {
        EmptyState(R.drawable.ic_queue, stringResource(R.string.queue_empty))
        return
    }
    ScrollList(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 12.dp)) {
        itemsIndexed(player.queue) { _, item ->
            val skip = { Spotify.send("skipTo", params("uri" to item.uri, "uid" to item.uid)); Unit }
            ListRow(
                item,
                selected = Selection.holds(item),
                onClick = { Selection.click(item, player.queue, skip) },
                onOptions = { Nav.menu = Menu(item, queued = true) },
                onPlay = skip,
            )
        }
    }
}

@Composable
private fun LyricsList(player: Player) {
    val track = player.track ?: return
    val loaded = load("lyrics", params("uri" to track.uri))
    val now = position(player)
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val lines = remember(value) { value.optJSONArray("lines").objects() }
    if (lines.isEmpty()) {
        EmptyState(R.drawable.ic_lyrics, stringResource(R.string.no_lyrics))
        return
    }
    val synced = value.optBoolean("synced")
    val current = if (synced) lines.indexOfLast { it.optLong("time") <= now } else -1
    val state = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) state.animateScrollToItem(current, -state.layoutInfo.viewportSize.height / 3)
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            Text(
                line.optString("words"),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (!synced || index == current) 1f else 0.4f),
                modifier = Modifier.fillMaxWidth().clickable(enabled = synced) { Spotify.seek(line.optLong("time")) },
            )
        }
    }
}

@Composable
private fun Playing(player: Player) {
    val track = player.track ?: return
    ScrollList(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
        item(key = "track") {
            Column {
                val full = track.image
                Art(
                    track.image,
                    Modifier.fillMaxWidth().aspectRatio(1f).clickable { if (full != null) Nav.picture = full },
                    shape = RoundedCornerShape(28.dp),
                )
                Text(
                    track.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 20.dp),
                )
                Text(track.subtitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.muted)
                if (Screen.narrow) {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Seek(player)
                        Transport(player)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            LikeButton(track)
                            if (track.type == ItemType.Track) Toggle(R.drawable.ic_lyrics, R.string.lyrics, false) { Panel.side = Side.Lyrics }
                            Toggle(R.drawable.ic_queue, R.string.queue, false) { Panel.side = Side.Queue }
                            Toggle(R.drawable.ic_devices, R.string.devices, false) { Nav.devices = true }
                            IconButton(onClick = { Nav.menu = Menu(track) }) {
                                Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more))
                            }
                        }
                    }
                }
                if (!player.local) {
                    TextButton(onClick = { Spotify.send("playHere") }) { Text(stringResource(R.string.play_here, player.device.orEmpty())) }
                }
            }
        }
        if (track.type == ItemType.Track) {
            item(key = "lyrics") { Box(Modifier.padding(top = 16.dp)) { LyricsPreview(player) } }
        }
        track.artists.firstOrNull()?.let { artist ->
            item(key = "artist") { Box(Modifier.padding(top = 16.dp)) { ArtistCard(artist) } }
        }
    }
}

@Composable
fun SidePanel(player: Player, side: Side) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.surfaceContainerLow)) {
        PanelTitle(
            stringResource(
                when (side) {
                    Side.Playing -> R.string.now_playing
                    Side.Queue -> R.string.next_up
                    Side.Lyrics -> R.string.lyrics
                },
            ),
        )
        when (side) {
            Side.Playing -> Playing(player)
            Side.Queue -> QueueList(player)
            Side.Lyrics -> LyricsList(player)
        }
    }
}
