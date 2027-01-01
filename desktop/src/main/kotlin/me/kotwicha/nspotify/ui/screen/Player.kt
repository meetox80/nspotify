package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.Transport
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.platform.Playback
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.LikeButton
import me.kotwicha.nspotify.ui.navigation.Menu
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.muted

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

fun toggle(player: Player) {
    Playback.release()
    Spotify.send(if (player.playing) "pause" else "resume")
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
                    if (track.type == ItemType.Track) Toggle(R.drawable.ic_lyrics, R.string.lyrics, Panel.side == Side.Lyrics) { Panel.toggle(Side.Lyrics) }
                    Toggle(R.drawable.ic_queue, R.string.queue, Panel.side == Side.Queue) { Panel.toggle(Side.Queue) }
                    Toggle(R.drawable.ic_devices, R.string.devices, false) { Nav.devices = true }
                    if (roomy) DeviceVolume(player)
                }
            }
        }
    }
}
