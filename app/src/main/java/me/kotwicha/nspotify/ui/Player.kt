package me.kotwicha.nspotify.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.Equalizer
import me.kotwicha.nspotify.Player
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.SleepTimer
import me.kotwicha.nspotify.Spotify
import me.kotwicha.nspotify.objects

@Composable
fun position(player: Player): Long {
    var now by remember(player) { mutableLongStateOf(player.positionNow()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(player, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            now = player.positionNow()
            while (player.playing) {
                delay(250)
                now = player.positionNow()
            }
        }
    }
    return now
}

fun time(millis: Long): String = "%d:%02d".format(millis / 60000, millis / 1000 % 60)

@Composable
private fun Modifier.swipeTracks(shift: (Float) -> Unit): Modifier {
    var total by remember { mutableFloatStateOf(0f) }
    return draggable(
        rememberDraggableState {
            total += it
            shift(total)
        },
        Orientation.Horizontal,
        onDragStopped = {
            if (abs(total) > 160) Spotify.send(if (total < 0) "next" else "previous")
            total = 0f
            shift(0f)
        },
    )
}

@Composable
fun MiniPlayer(player: Player) {
    val track = player.track ?: return
    val now = position(player)
    var shift by remember { mutableFloatStateOf(0f) }
    var lift by remember { mutableFloatStateOf(0f) }
    ArtTheme(track.image) {
        val colors = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.secondaryContainer,
            modifier = Modifier
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp)
                .fillMaxWidth()
                .draggable(
                    rememberDraggableState { lift += it },
                    Orientation.Vertical,
                    onDragStopped = {
                        if (lift < -40) Nav.nowPlaying = true
                        lift = 0f
                    },
                )
                .swipeTracks { shift = it }
                .clickable { Nav.nowPlaying = true },
        ) {
            Column {
                Row(
                    Modifier.padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier.weight(1f).offset { IntOffset((shift / 3).roundToInt(), 0) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Art(track.image, Modifier.size(48.dp), shape = RoundedCornerShape(14.dp))
                        Column {
                            Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (player.local) track.subtitle else stringResource(R.string.playing_on, player.device.orEmpty()),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FilledIconButton(onClick = { Spotify.send(if (player.playing) "pause" else "resume") }) {
                        Icon(
                            painterResource(if (player.playing) R.drawable.ic_pause else R.drawable.ic_play),
                            stringResource(if (player.playing) R.string.pause else R.string.play),
                        )
                    }
                    IconButton(onClick = { Spotify.send("next") }) {
                        Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next))
                    }
                }
                LinearProgressIndicator(
                    progress = { if (player.duration > 0) now.toFloat() / player.duration else 0f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 6.dp).height(3.dp),
                    trackColor = colors.onSecondaryContainer.copy(alpha = 0.18f),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

@Composable
private fun RollingLyrics(player: Player) {
    val track = player.track ?: return
    val value = load("lyrics", params("uri" to track.uri)).value ?: return
    if (!value.optBoolean("synced")) return
    val lines = remember(value) { value.optJSONArray("lines").objects() }
    if (lines.isEmpty()) return
    val now = position(player)
    val current = lines.indexOfLast { it.optLong("time") <= now }
    val state = remember(value) { LazyListState() }
    val height = 132.dp
    val half = with(LocalDensity.current) { (height / 2).roundToPx() }
    LaunchedEffect(state, current) {
        val index = current.coerceAtLeast(0)
        val size = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.size ?: (half / 2)
        state.animateScrollToItem(index, size / 2 - half)
    }
    LazyColumn(
        Modifier.fillMaxWidth().height(height).padding(bottom = 8.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.3f to Color.Black,
                        0.7f to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            .clickable { Nav.lyrics = true },
        state = state,
        userScrollEnabled = false,
        contentPadding = PaddingValues(vertical = height / 2),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == current
            val alpha by animateFloatAsState(if (active) 1f else 0.38f, label = "line")
            val scale by animateFloatAsState(if (active) 1f else 0.9f, label = "size")
            Text(
                line.optString("words"),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .graphicsLayer {
                        this.alpha = alpha
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Seek(player: Player) {
    val now = position(player)
    var dragged by remember(player.track?.uri) { mutableStateOf<Float?>(null) }
    val length = player.duration.coerceAtLeast(1).toFloat()
    val amplitude by animateFloatAsState(if (player.playing && dragged == null) 1f else 0f, label = "wave")
    val state = remember(player.track?.uri, length) { SliderState(now.toFloat(), 0, 0f..length) }
    if (dragged == null) state.value = now.toFloat()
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
            Spacer(
                Modifier.size(width = 6.dp, height = 32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            )
        },
        track = {
            LinearWavyProgressIndicator(
                progress = { (state.value / length).coerceIn(0f, 1f) },
                amplitude = { amplitude },
                waveSpeed = if (player.playing) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp,
                modifier = Modifier.fillMaxWidth().height(14.dp),
            )
        },
    )
    Row(Modifier.padding(horizontal = 4.dp)) {
        Text(time(dragged?.toLong() ?: now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.muted)
        Spacer(Modifier.weight(1f))
        Text(time(player.duration), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.muted)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Transport(player: Player) {
    val corner by animateDpAsState(
        if (player.playing) 28.dp else 48.dp,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "play",
    )
    Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalIconButton(
            onClick = { Spotify.send("previous") },
            shapes = IconButtonDefaults.shapes(CircleShape, RoundedCornerShape(20.dp)),
            modifier = Modifier.weight(1f).height(96.dp),
        ) {
            Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.previous), Modifier.size(40.dp))
        }
        FilledIconButton(
            onClick = { Spotify.send(if (player.playing) "pause" else "resume") },
            shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
            modifier = Modifier.weight(1.5f).height(96.dp),
        ) {
            Icon(
                painterResource(if (player.playing) R.drawable.ic_pause else R.drawable.ic_play),
                stringResource(if (player.playing) R.string.pause else R.string.play),
                Modifier.size(48.dp),
            )
        }
        FilledTonalIconButton(
            onClick = { Spotify.send("next") },
            shapes = IconButtonDefaults.shapes(CircleShape, RoundedCornerShape(20.dp)),
            modifier = Modifier.weight(1f).height(96.dp),
        ) {
            Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next), Modifier.size(40.dp))
        }
    }
}

@Composable
private fun Mode(icon: Int, label: Int, active: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick,
        modifier = Modifier.size(width = 52.dp, height = 52.dp),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) colors.primary else Color.Transparent,
            contentColor = if (active) colors.onPrimary else colors.onSurfaceVariant,
        ),
    ) {
        Icon(painterResource(icon), stringResource(label))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlaying(player: Player) {
    val track = player.track ?: return
    var drop by remember { mutableFloatStateOf(0f) }
    var shift by remember { mutableFloatStateOf(0f) }
    val scale by animateFloatAsState(
        if (player.playing) 1f else 0.86f,
        MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "art",
    )
    ArtTheme(track.image) {
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier
                .offset { IntOffset(0, drop.roundToInt()) }
                .fillMaxSize()
                .background(colors.surface)
                .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface)))
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .draggable(
                    rememberDraggableState { drop = (drop + it).coerceAtLeast(0f) },
                    Orientation.Vertical,
                    onDragStopped = { velocity ->
                        if (drop > 360 || velocity > 2400) Nav.nowPlaying = false
                        drop = 0f
                    },
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { Nav.nowPlaying = false }) {
                    Icon(painterResource(R.drawable.ic_down), stringResource(R.string.back))
                }
                Text(
                    stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalIconButton(onClick = { Nav.menu = Menu(track) }) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more))
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().swipeTracks { shift = it }, contentAlignment = Alignment.Center) {
                val side = min(maxWidth, maxHeight - 32.dp)
                Art(
                    track.image,
                    Modifier
                        .size(side)
                        .offset { IntOffset((shift / 2).roundToInt(), 0) }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .shadow(32.dp, RoundedCornerShape(36.dp)),
                    shape = RoundedCornerShape(36.dp),
                )
            }
            if (track.type == "track") RollingLyrics(player)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, modifier = Modifier.basicMarquee())
                    Text(
                        track.subtitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { track.artists.firstOrNull()?.let { Nav.open(it.uri) } },
                    )
                }
                if (track.type == "track" || track.type == "episode") {
                    val liked = Spotify.isLiked(track)
                    FilledTonalIconButton(onClick = { Spotify.toggleLike(track) }, modifier = Modifier.size(56.dp)) {
                        Icon(
                            painterResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                            stringResource(if (liked) R.string.remove_like else R.string.like),
                            tint = if (liked) colors.primary else colors.onSecondaryContainer,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Seek(player)
            Spacer(Modifier.height(16.dp))
            Transport(player)
            if (!player.local) {
                AssistChip(
                    onClick = { Spotify.send("playHere") },
                    label = { Text(stringResource(R.string.play_here, player.device.orEmpty())) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_devices), null) },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.surfaceContainerHigh,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp),
            ) {
                Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (track.type == "episode") {
                        Mode(R.drawable.ic_rewind, R.string.back_15, false) {
                            Spotify.seek((player.positionNow() - 15000).coerceAtLeast(0))
                        }
                        Mode(R.drawable.ic_forward, R.string.forward_15, false) {
                            Spotify.seek(player.positionNow() + 15000)
                        }
                    } else {
                        Mode(R.drawable.ic_shuffle, R.string.shuffle, player.shuffle) {
                            Spotify.send("shuffle", params("on" to !player.shuffle))
                        }
                        Mode(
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
                        Mode(R.drawable.ic_lyrics, R.string.lyrics, false) { Nav.lyrics = true }
                    }
                    Mode(R.drawable.ic_devices, R.string.devices, false) { Nav.devices = true }
                    Mode(R.drawable.ic_sleep, R.string.sleep_timer, SleepTimer.until != null) { Nav.sleep = true }
                    Mode(R.drawable.ic_queue, R.string.queue, false) { Nav.queue = true }
                    Mode(R.drawable.ic_equalizer, R.string.equalizer, Equalizer.enabled) { Nav.equalizer = true }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Queue(player: Player) {
    ModalBottomSheet(onDismissRequest = { Nav.queue = false }) {
        Text(
            stringResource(R.string.next_up),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 24.dp, bottom = 16.dp),
        )
        if (player.queue.isEmpty()) {
            EmptyState(R.drawable.ic_queue, stringResource(R.string.queue_empty), Modifier.height(320.dp))
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                itemsIndexed(player.queue) { index, item ->
                    TrackRow(item, menu = Menu(item, queued = true)) {
                        Spotify.send("skipTo", params("uri" to item.uri, "uid" to item.uid))
                    }
                }
            }
        }
    }
}
