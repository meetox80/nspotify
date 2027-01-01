package me.kotwicha.nspotify.ui.desktop

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.model.Section
import me.kotwicha.nspotify.platform.Playback
import me.kotwicha.nspotify.ui.component.ItemArt
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.navigation.CollectionTarget
import me.kotwicha.nspotify.ui.navigation.Menu
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.muted

val GUTTER: Dp get() = if (Screen.narrow) 16.dp else 28.dp
private val CARD = 168.dp
private val SPACE = 8.dp
private const val DOUBLE_CLICK = 400L

fun Modifier.secondaryClick(action: () -> Unit): Modifier = pointerInput(action) {
    awaitEachGesture {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
            event.changes.forEach { it.consume() }
            action()
        }
    }
}

val Item.playable get() = type == ItemType.Track || type == ItemType.Episode

object Selection {
    var extend = false
    var add = false
    private var keys by mutableStateOf(emptySet<String>())
    private var anchor: String? = null
    private var last: String? = null
    private var clicked = 0L

    fun holds(item: Item) = item.playable && keyOf(item) in keys

    fun click(item: Item, among: List<Item> = emptyList(), play: () -> Unit) {
        val key = keyOf(item)
        val now = System.currentTimeMillis()
        val order = among.map(::keyOf)
        val from = order.indexOf(anchor)
        val to = order.indexOf(key)
        val again = Screen.narrow || !extend && !add && last == key && now - clicked < DOUBLE_CLICK
        when {
            extend && from >= 0 && to >= 0 -> keys = order.subList(minOf(from, to), maxOf(from, to) + 1).toSet()
            add -> keys = if (key in keys) keys - key else keys + key
            else -> keys = setOf(key)
        }
        if (!extend) anchor = key
        last = key
        clicked = if (again) 0 else now
        if (again) play()
    }

    fun clear() {
        keys = emptySet()
        anchor = null
    }

    private fun keyOf(item: Item) = "${item.uri} ${item.uid}"
}

fun play(item: Item) {
    Playback.release()
    val context = if (item.playable) item.albumUri ?: item.uri else item.uri
    Spotify.send("play", params("context" to context, "track" to item.uri.takeIf { item.playable }))
}

fun activate(item: Item) {
    if (item.playable) Selection.click(item) { play(item) } else Nav.open(item)
}

fun options(item: Item) {
    when {
        item.playable -> Nav.menu = Menu(item)
        item.type == ItemType.Playlist || item.type == ItemType.Album || item.type == ItemType.Artist -> Nav.collection = CollectionTarget(
            uri = item.uri,
            type = item.type,
            title = item.title,
            image = item.image,
            saved = Spotify.isLiked(item),
            owned = item.owned,
        )
    }
}

@Composable
fun ScrollList(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp),
    content: LazyListScope.() -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding, content = content)
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
fun Heading(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = GUTTER, end = GUTTER, top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
fun Card(item: Item, modifier: Modifier = Modifier, onOptions: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Surface(
        onClick = { activate(item) },
        shape = MaterialTheme.shapes.large,
        color = when {
            Selection.holds(item) -> MaterialTheme.colorScheme.surfaceContainerHighest
            hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surface
        },
        interactionSource = interaction,
        modifier = modifier.hoverable(interaction).secondaryClick { if (onOptions != null) onOptions() else options(item) },
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                ItemArt(item, Modifier.fillMaxSize(), corner = 14.dp)
                if (hovered && item.type != ItemType.User && item.type != ItemType.Folder) {
                    FilledIconButton(
                        onClick = { play(item) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(48.dp).shadow(8.dp, MaterialTheme.shapes.extraLarge),
                    ) {
                        Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(26.dp))
                    }
                }
            }
            Text(
                item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.muted,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

fun columnsFor(width: Dp, minimum: Dp, spacing: Dp): Int = ((width + spacing) / (minimum + spacing)).toInt().coerceAtLeast(1)

@Composable
fun <T> Tiles(items: List<T>, columns: Int, spacing: Dp = SPACE, tile: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun Shelf(section: Section) {
    var expanded by rememberSaveable(section.title) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = columnsFor(maxWidth - GUTTER * 2, if (Screen.narrow) 140.dp else CARD, SPACE)
        Column {
            Heading(section.title) {
                if (section.items.size > columns) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(stringResource(if (expanded) R.string.show_less else R.string.show_all))
                    }
                }
            }
            Box(Modifier.padding(horizontal = GUTTER - 10.dp)) {
                Tiles(if (expanded) section.items else section.items.take(columns), columns) { item, modifier -> Card(item, modifier) }
            }
        }
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = GUTTER).size(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}
