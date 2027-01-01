package me.kotwicha.nspotify.ui.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.ui.component.ItemArt
import me.kotwicha.nspotify.ui.theme.muted

private val Item.startable get() = type != ItemType.User && type != ItemType.Folder

@Composable
fun CoverPlay(item: Item, hovered: Boolean, modifier: Modifier, corner: Dp = 8.dp, onPlay: () -> Unit = { play(item) }) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier) {
        ItemArt(item, Modifier.fillMaxSize(), corner = corner)
        if (hovered && item.startable) {
            val small = maxWidth < 64.dp
            val button = if (small) 28.dp else 36.dp
            Surface(
                onClick = onPlay,
                shape = CircleShape,
                color = colors.primary,
                shadowElevation = 4.dp,
                modifier = Modifier.align(if (small) Alignment.Center else Alignment.BottomEnd)
                    .padding(if (small) 0.dp else 4.dp)
                    .size(button),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(button * 0.6f), tint = colors.onPrimary)
                }
            }
        }
    }
}

@Composable
fun ListRow(
    item: Item,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    onOptions: () -> Unit,
    onPlay: () -> Unit = { play(item) },
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = when {
            selected -> colors.surfaceContainerHighest
            hovered -> colors.surfaceContainerHigh
            else -> Color.Transparent
        },
        modifier = modifier.fillMaxWidth().hoverable(interaction).secondaryClick(onOptions),
    ) {
        Row(
            Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoverPlay(item, hovered, Modifier.size(48.dp), onPlay = onPlay)
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (highlighted) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
}
