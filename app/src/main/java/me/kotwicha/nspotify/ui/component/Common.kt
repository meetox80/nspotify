package me.kotwicha.nspotify.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.Item
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.Spotify
import org.json.JSONObject

fun params(vararg pairs: Pair<String, Any?>): JSONObject =
    JSONObject().also { json -> pairs.forEach { (name, value) -> json.put(name, value ?: JSONObject.NULL) } }

@Composable
fun LikeButton(item: Item) {
    val liked = Spotify.isLiked(item)
    IconButton(onClick = { Spotify.toggleLike(item) }, modifier = Modifier.size(40.dp)) {
        Icon(
            painterResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart),
            stringResource(if (liked) R.string.remove_like else R.string.like),
            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.muted,
        )
    }
}

private fun fade(surface: Color) = listOf(
    surface.copy(alpha = 0.96f),
    surface.copy(alpha = 0.82f),
    Color.Transparent,
)

@Composable
fun StatusFade() {
    val inset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        Modifier
            .fillMaxWidth()
            .height(inset + 20.dp)
            .background(Brush.verticalGradient(fade(MaterialTheme.colorScheme.surface))),
    )
}

fun segment(index: Int, count: Int): Shape {
    val top = if (index == 0) 20.dp else 5.dp
    val bottom = if (index == count - 1) 20.dp else 5.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun Modifier.bouncy(onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    val haptics = LocalHapticFeedback.current
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.combinedClickable(
        interactionSource = interaction,
        indication = null,
        onLongClick = onLongClick?.let {
            {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                it()
            }
        },
        onClick = onClick,
    )
}

private val Item.round get() = type == "artist" || type == "user"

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
        liked = item.type == "collection",
    )
}

@Composable
fun Equalizer(playing: Boolean, color: Color, modifier: Modifier) {
    val bars = if (playing) {
        val transition = rememberInfiniteTransition(label = "equalizer")
        listOf(420, 560, 360).map { duration ->
            transition.animateFloat(
                0.25f,
                1f,
                infiniteRepeatable(tween(duration), RepeatMode.Reverse),
                label = "bar",
            )
        }
    } else {
        null
    }
    Canvas(modifier) {
        val width = size.width / 5
        repeat(3) { index ->
            val height = size.height * (bars?.get(index)?.value ?: 0.3f)
            drawRoundRect(
                color,
                topLeft = Offset(index * width * 2, size.height - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2),
            )
        }
    }
}

private fun compact(count: Long): String = when {
    count >= 1_000_000_000 -> "${count / 1_000_000_000}b"
    count >= 1_000_000 -> "${count / 1_000_000}m"
    count >= 1_000 -> "${count / 1_000}k"
    else -> "$count"
}

@Composable
fun TrackRow(item: Item, number: Int? = null, menu: Menu = Menu(item), onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val playable = item.type == "track" || item.type == "episode"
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
                        ) { Equalizer(player?.playing == true, Color.White, Modifier.size(20.dp)) }
                    }
                } else if (active) {
                    Equalizer(player?.playing == true, colors.primary, Modifier.size(20.dp))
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
                    if (item.type == "track" && item.duration > 0) {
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

@Composable
fun SheetAction(icon: Int, label: String, index: Int, count: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = segment(index, count),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 1.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), null)
            Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyState(icon: Int, message: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier.fillMaxSize().padding(40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(128.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(icon),
                null,
                Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Text(
            message,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp),
        )
        if (action != null) Button(onClick = onAction, modifier = Modifier.padding(top = 16.dp)) { Text(action) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Loading(error: String? = null, retry: () -> Unit = {}) {
    if (error != null) {
        EmptyState(R.drawable.ic_error, error, action = stringResource(R.string.try_again), onAction = retry)
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator(Modifier.size(72.dp))
    }
}
