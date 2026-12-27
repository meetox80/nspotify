package me.kotwicha.nspotify.ui

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import me.kotwicha.nspotify.Mixer
import me.kotwicha.nspotify.Playback
import me.kotwicha.nspotify.Player
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.Spotify
import me.kotwicha.nspotify.objects

enum class Side { Playing, Queue, Lyrics }

object Panel {
    var side by mutableStateOf<Side?>(null)

    fun toggle(value: Side) {
        side = if (side == value) null else value
    }
}

@Composable
fun position(player: Player): Long {
    var now by remember(player) { mutableLongStateOf(player.positionNow()) }
    LaunchedEffect(player) {
        now = player.positionNow()
        while (player.playing) {
            delay(250)
            now = player.positionNow()
        }
    }
    return now
}

fun time(millis: Long): String = "%d:%02d".format(millis / 60000, millis / 1000 % 60)

@Composable
private fun Toggle(icon: Int, label: Int, active: Boolean, onClick: () -> Unit) {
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
private fun Seek(player: Player) {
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

fun toggle(player: Player) {
    Playback.release()
    Spotify.send(if (player.playing) "pause" else "resume")
}

@Composable
private fun Transport(player: Player) {
    val episode = player.track?.type == "episode"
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
                if (player.repeat == "track") R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                R.string.repeat,
                player.repeat != "off",
            ) {
                val mode = when (player.repeat) {
                    "off" -> "context"
                    "context" -> "track"
                    else -> "off"
                }
                Spotify.send("repeat", params("mode" to mode))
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
private fun DeviceVolume(player: Player) {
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

@Composable
fun PlayerBar(player: Player) {
    val track = player.track ?: return
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints {
            val roomy = maxWidth >= 1120.dp
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Art(track.image, Modifier.size(64.dp).clickable { Panel.toggle(Side.Playing) }, shape = RoundedCornerShape(14.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(
                            track.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { track.albumUri?.let(Nav::open) },
                        )
                        Text(
                            if (player.local) track.subtitle else stringResource(R.string.playing_on, player.device.orEmpty()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { track.artists.firstOrNull()?.let { Nav.open(it.uri) } },
                        )
                    }
                    LikeButton(track)
                    IconButton(onClick = { Nav.menu = Menu(track) }, modifier = Modifier.size(40.dp)) {
                        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more), tint = MaterialTheme.muted)
                    }
                }
                Column(Modifier.weight(if (roomy) 1.4f else 1.2f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Transport(player)
                    Seek(player)
                }
                Row(
                    if (roomy) Modifier.weight(1f) else Modifier,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (track.type == "track") Toggle(R.drawable.ic_lyrics, R.string.lyrics, Panel.side == Side.Lyrics) { Panel.toggle(Side.Lyrics) }
                    Toggle(R.drawable.ic_queue, R.string.queue, Panel.side == Side.Queue) { Panel.toggle(Side.Queue) }
                    Toggle(R.drawable.ic_devices, R.string.devices, false) { Nav.devices = true }
                    if (roomy) DeviceVolume(player)
                }
            }
        }
    }
}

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
                            if (track.type == "track") Toggle(R.drawable.ic_lyrics, R.string.lyrics, false) { Panel.side = Side.Lyrics }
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
        if (track.type == "track") {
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
