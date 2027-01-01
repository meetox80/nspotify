package me.kotwicha.nspotify.ui.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.ui.component.LikeButton
import me.kotwicha.nspotify.ui.component.PlayingBars
import me.kotwicha.nspotify.ui.component.time
import me.kotwicha.nspotify.ui.navigation.Menu
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.muted

private val NUMBER = 36.dp
private val PLAYS = 120.dp
private val TIME = 56.dp
private val ACTIONS = 80.dp

@Composable
private fun RowScaffold(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
fun TableHeader(plays: Boolean) {
    if (Screen.narrow) return
    Column(Modifier.padding(horizontal = GUTTER - 12.dp)) {
        RowScaffold(Modifier.fillMaxWidth()) {
            val style = MaterialTheme.typography.labelLarge
            val color = MaterialTheme.muted
            Text("#", style = style, color = color, textAlign = TextAlign.Center, modifier = Modifier.width(NUMBER))
            Text(stringResource(R.string.column_title), style = style, color = color, modifier = Modifier.weight(1f))
            if (plays) Text(stringResource(R.string.column_plays), style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.width(PLAYS))
            Text(stringResource(R.string.column_time), style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.width(TIME))
            Box(Modifier.width(ACTIONS))
        }
    }
    Divider()
}

@Composable
fun TableRow(item: Item, number: Int, menu: Menu = Menu(item), art: Boolean = true, plays: Boolean = false, among: List<Item> = emptyList(), onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val player = Spotify.player
    val active = player?.track?.uri == item.uri
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            active -> colors.secondaryContainer
            Selection.holds(item) -> colors.surfaceContainerHighest
            hovered -> colors.surfaceContainerHigh
            else -> Color.Transparent
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = GUTTER - 12.dp).hoverable(interaction)
            .secondaryClick { Nav.menu = menu },
    ) {
        RowScaffold(Modifier.clickable { Selection.click(item, among, onClick) }) {
            if (!Screen.narrow) Box(Modifier.width(NUMBER), contentAlignment = Alignment.Center) {
                when {
                    active -> PlayingBars(player?.playing == true, colors.primary, Modifier.size(18.dp))
                    hovered -> Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(20.dp).clickable(onClick = onClick))
                    else -> Text("$number", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.muted)
                }
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (art) CoverPlay(item, hovered, Modifier.size(42.dp), onPlay = onClick)
                Column {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (active) colors.primary else colors.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.explicit) {
                            Icon(
                                painterResource(R.drawable.ic_explicit),
                                stringResource(R.string.explicit),
                                Modifier.padding(end = 4.dp).size(14.dp),
                                tint = MaterialTheme.muted,
                            )
                        }
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (!Screen.narrow) {
                if (plays) {
                    Text(
                        if (item.plays > 0) "%,d".format(item.plays) else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.muted,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(PLAYS),
                    )
                }
                Text(
                    if (item.duration > 0) time(item.duration) else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.muted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(TIME),
                )
            }
            Row(Modifier.width(if (Screen.narrow) 40.dp else ACTIONS)) {
                if (!Screen.narrow) LikeButton(item)
                IconButton(onClick = { Nav.menu = menu }, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more), tint = MaterialTheme.muted)
                }
            }
        }
    }
}

@Composable
fun ItemRow(item: Item) {
    ListRow(
        item,
        Modifier.padding(horizontal = GUTTER - 8.dp),
        selected = Selection.holds(item),
        onClick = { activate(item) },
        onOptions = { options(item) },
    )
}
