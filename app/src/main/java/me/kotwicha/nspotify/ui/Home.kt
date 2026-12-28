package me.kotwicha.nspotify.ui

import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.text
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.Browser
import me.kotwicha.nspotify.Item
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.parseSections
import me.kotwicha.nspotify.Section
import me.kotwicha.nspotify.Spotify

@Composable
fun ScreenTitle(title: String, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 24.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun AccountMenu() {
    var open by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    if (about) About { about = false }
    Box {
        val profile = load("profile").value
        val picture = profile?.text("image")
        val initial = profile?.text("name")?.take(1)
        FilledTonalIconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            when {
                picture != null -> AsyncImage(
                    picture,
                    contentDescription = stringResource(R.string.more),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                initial != null -> Text(initial, style = MaterialTheme.typography.titleLarge)
                else -> Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.more))
            }
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            val own = profile?.text("uri")
            val credits: @Composable () -> Unit = {
                DropdownMenuItem(
                    leadingIcon = { Icon(painterResource(R.drawable.ic_info), null) },
                    text = { Text(stringResource(R.string.credits)) },
                    onClick = {
                        open = false
                        about = true
                    },
                )
            }
            if (own != null) {
                DropdownMenuItem(
                    leadingIcon = { Icon(painterResource(R.drawable.ic_person), null) },
                    text = { Text(stringResource(R.string.profile)) },
                    onClick = {
                        open = false
                        Nav.open(own)
                    },
                )
            }
            listOf(
                Triple(R.drawable.ic_shield, R.string.ublock_settings) { Browser.openUblockSettings() },
                Triple(R.drawable.ic_web, R.string.web_player) { Spotify.webRequested = true },
                Triple(R.drawable.ic_logout, R.string.sign_out) { Browser.signOut() },
            ).forEach { (icon, label, action) ->
                DropdownMenuItem(
                    leadingIcon = { Icon(painterResource(icon), null) },
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
            credits()
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    if (title.isEmpty()) return
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 14.dp),
    )
}

@Composable
private fun Shortcuts(items: List<Item>, onClick: (Item) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.take(8).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { item ->
                    val active = Spotify.player?.context == item.uri
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (active) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                        },
                        modifier = Modifier.weight(1f).height(60.dp).bouncy { onClick(item) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Art(item.image, Modifier.size(60.dp), shape = RectangleShape, liked = item.type == "collection")
                            Text(
                                item.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            if (active) {
                                Equalizer(
                                    Spotify.player?.playing == true,
                                    MaterialTheme.colorScheme.primary,
                                    Modifier.padding(end = 10.dp).size(14.dp),
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Featured(items: List<Item>, onClick: (Item) -> Unit) {
    val state = rememberCarouselState { items.size }
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = 240.dp,
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.fillMaxWidth().height(264.dp),
    ) { index ->
        val item = items[index]
        fun openness(): Float {
            val info = carouselItemDrawInfo
            val range = info.maxSize - info.minSize
            return if (range > 0f) ((info.size - info.minSize) / range).coerceIn(0f, 1f) else 1f
        }
        Box(Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge).bouncy { onClick(item) }) {
            Art(item.image, Modifier.fillMaxSize(), shape = MaterialTheme.shapes.extraSmall, liked = item.type == "collection")
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))),
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .graphicsLayer {
                        translationX = carouselItemDrawInfo.maskRect.left
                        alpha = ((openness() - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    }
                    .padding(16.dp),
            ) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium.copy(shadow = Shadow(Color.Black, blurRadius = 12f)),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .graphicsLayer {
                        translationX = carouselItemDrawInfo.maskRect.left
                        alpha = ((0.6f - openness()) / 0.2f).coerceIn(0f, 1f)
                    }
                    .padding(start = 12.dp, top = 16.dp, bottom = 16.dp)
                    .upright(),
            )
        }
    }
}

private fun Modifier.upright() = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints(maxWidth = constraints.maxHeight))
    layout(placeable.height, placeable.width) {
        val shift = (placeable.width - placeable.height) / 2
        placeable.placeWithLayer(-shift, shift) { rotationZ = -90f }
    }
}

@Composable
fun Shelf(section: Section, onClick: (Item) -> Unit) {
    SectionTitle(section.title)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(section.items) { item ->
            Column(Modifier.width(152.dp).bouncy { onClick(item) }) {
                ItemArt(item, Modifier.size(152.dp), corner = 20.dp)
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp, start = 2.dp),
                )
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
    }
}

@Composable
fun HomeScreen(bottom: PaddingValues) {
    val loaded = load("home")
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val sections = remember(value) { parseSections(value.optJSONArray("sections")) }
    val onClick: (Item) -> Unit = { item ->
        if (item.type == "track" || item.type == "episode") {
            Spotify.send("play", params("context" to (item.albumUri ?: item.uri), "track" to item.uri))
        } else {
            Nav.open(item)
        }
    }
    val shortcuts = sections.firstOrNull()?.takeIf { it.title.isEmpty() }
    val rest = if (shortcuts == null) sections else sections.drop(1)
    ArtTheme(Spotify.player?.track?.image) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(360.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f), Color.Transparent),
                    ),
                ),
        )
    }
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 40 } }
    val featured = rest.indexOfFirst { section -> section.items.size >= 3 && section.items.none { it.mix } }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = bottom) {
        item {
            ScreenTitle(value.optString("title")) {
                IconButton(onClick = { Nav.show(Route.Downloads) }) {
                    Icon(painterResource(R.drawable.ic_download), stringResource(R.string.downloads))
                }
                IconButton(onClick = { Nav.show(Route.Releases) }) {
                    Icon(painterResource(R.drawable.ic_bell), stringResource(R.string.whats_new))
                }
                AccountMenu()
            }
        }
        if (shortcuts != null) item { Shortcuts(shortcuts.items, onClick) }
        itemsIndexed(rest) { index, section ->
            Column {
                if (index == featured) {
                    SectionTitle(section.title)
                    Featured(section.items, onClick)
                } else {
                    Shelf(section, onClick)
                }
            }
        }
    }
    AnimatedVisibility(scrolled, enter = fadeIn(), exit = fadeOut()) {
        StatusFade()
    }
}
