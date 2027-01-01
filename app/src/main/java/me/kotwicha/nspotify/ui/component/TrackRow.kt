package me.kotwicha.nspotify.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.ui.component.time
import me.kotwicha.nspotify.ui.navigation.Menu
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.muted

private fun compact(count: Long): String = when {
    count >= 1_000_000_000 -> "${count / 1_000_000_000}b"
    count >= 1_000_000 -> "${count / 1_000_000}m"
    count >= 1_000 -> "${count / 1_000}k"
    else -> "$count"
}

@Composable
fun TrackRow(item: Item, number: Int? = null, menu: Menu = Menu(item), onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val playable = item.type == ItemType.Track || item.type == ItemType.Episode
    val player = Spotify.player
    val active = player?.track?.uri == item.uri
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (active) colors.secondaryContainer else Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        Row(
            Modifier
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { if (playable) Nav.menu = menu else onLong?.invoke() },
                )
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                if (number == null) {
                    ItemArt(item, Modifier.fillMaxSize())
                    if (active) {
                        Box(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) { PlayingBars(player?.playing == true, Color.White, Modifier.size(20.dp)) }
                    }
                } else if (active) {
                    PlayingBars(player?.playing == true, colors.primary, Modifier.size(20.dp))
                } else {
                    Text("$number", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.muted)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (active) colors.primary else colors.onSurface,
                )
                Text(
                    if (item.plays > 0) "${compact(item.plays)} · ${item.subtitle}" else item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.muted,
                )
            }
            if (playable) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.explicit) {
                        Icon(
                            painterResource(R.drawable.ic_explicit),
                            stringResource(R.string.explicit),
                            Modifier.padding(end = 6.dp).size(16.dp),
                            tint = MaterialTheme.muted,
                        )
                    }
                    if (item.type == ItemType.Track && item.duration > 0) {
                        Text(
                            time(item.duration),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.muted,
                            modifier = Modifier.padding(end = 2.dp),
                        )
                    }
                    LikeButton(item)
                    IconButton(onClick = { Nav.menu = menu }, modifier = Modifier.size(40.dp)) {
                        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more), tint = MaterialTheme.muted)
                    }
                }
            } else {
                Spacer(Modifier.width(8.dp))
            }
        }
    }
}
