package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.ArtTheme
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun Modifier.swipeTracks(shift: (Float) -> Unit): Modifier {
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
