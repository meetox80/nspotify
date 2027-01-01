package me.kotwicha.nspotify.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType

private val Item.round get() = type == ItemType.Artist || type == ItemType.User

@Composable
fun Art(url: String?, modifier: Modifier, shape: Shape = RoundedCornerShape(12.dp), liked: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(shape)
            .background(
                if (liked) {
                    Brush.linearGradient(listOf(colors.primary, colors.tertiary))
                } else {
                    Brush.linearGradient(listOf(colors.surfaceContainerHighest, colors.surfaceContainerHigh))
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (url == null || liked) {
            Icon(
                painterResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_note),
                contentDescription = null,
                tint = if (liked) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier.fillMaxSize(0.42f),
            )
        } else {
            AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun ItemArt(item: Item, modifier: Modifier, corner: Dp = 12.dp) {
    Art(
        item.image,
        modifier,
        shape = if (item.round) CircleShape else RoundedCornerShape(corner),
        liked = item.type == ItemType.Collection,
    )
}
