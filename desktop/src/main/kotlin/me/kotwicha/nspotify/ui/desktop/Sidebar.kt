package me.kotwicha.nspotify.ui.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.host.Paths
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.ui.component.bouncy
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.load.rememberItems
import me.kotwicha.nspotify.ui.navigation.Editor
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import me.kotwicha.nspotify.ui.navigation.Tab
import me.kotwicha.nspotify.ui.screen.manage
import java.awt.Cursor
import java.io.File

private const val PAGE = 50

@Composable
private fun Destination(icon: Int, label: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.secondaryContainer else Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(painterResource(icon), null)
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cover(item: Item) {
    val colors = MaterialTheme.colorScheme
    val open = (Nav.stack.lastOrNull() as? Route.Page)?.uri == item.uri
    val shape = if (item.type == ItemType.Artist || item.type == ItemType.User) CircleShape else RoundedCornerShape(10.dp)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    TooltipArea(
        tooltip = {
            Surface(shape = MaterialTheme.shapes.small, color = colors.inverseSurface, shadowElevation = 6.dp) {
                Column(Modifier.widthIn(max = 260.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = colors.inverseOnSurface)
                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.inverseOnSurface)
                }
            }
        },
        delayMillis = 350,
    ) {
        CoverPlay(
            item,
            hovered,
            Modifier.fillMaxWidth().aspectRatio(1f).hoverable(interaction)
                .then(if (open || Spotify.player?.context == item.uri) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                .bouncy { activate(item) }
                .secondaryClick { manage(item) },
            corner = 10.dp,
        )
    }
}

@Composable
private fun Entry(item: Item) {
    ListRow(
        item,
        selected = (Nav.stack.lastOrNull() as? Route.Page)?.uri == item.uri || Selection.holds(item),
        highlighted = Spotify.player?.context == item.uri,
        onClick = { activate(item) },
        onOptions = { manage(item) },
    )
}

private object LibraryView {
    private val file = File(Paths.data, "library-view")
    var list by mutableStateOf(runCatching { file.readText() == "list" }.getOrDefault(false))
        private set

    fun toggle() {
        list = !list
        file.writeText(if (list) "list" else "blocks")
    }
}

@Composable
private fun Saved() {
    var searching by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var term by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        delay(350)
        term = text.trim()
    }
    var pages by remember(term) { mutableIntStateOf(1) }
    val loads = (0 until pages).map {
        load("library", params("filter" to null, "offset" to it * PAGE, "order" to null, "text" to term, "folder" to null))
    }
    val items = rememberItems(loads)
    val head = loads.first().value
    val total = head?.optInt("total") ?: 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            searching = !searching
            text = ""
            term = ""
        }) {
            Icon(painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search), stringResource(R.string.find_in_list))
        }
        IconButton(onClick = { Nav.editor = Editor() }) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.new_playlist))
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = LibraryView::toggle) {
            Icon(
                painterResource(if (LibraryView.list) R.drawable.ic_view_grid else R.drawable.ic_view_list),
                stringResource(if (LibraryView.list) R.string.view_blocks else R.string.view_list),
            )
        }
    }
    if (searching) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.find_in_list)) },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
    val grid = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            if (LibraryView.list) GridCells.Fixed(1) else GridCells.Adaptive(80.dp),
            Modifier.fillMaxSize(),
            state = grid,
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp, end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(if (LibraryView.list) 2.dp else 10.dp),
        ) {
            items(items) { if (LibraryView.list) Entry(it) else Cover(it) }
            if (loads.last().value != null && pages * PAGE < total) {
                item { LaunchedEffect(pages) { pages++ } }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

private object SidebarWidth {
    private val file = File(Paths.data, "sidebar-width")
    var value by mutableStateOf(runCatching { file.readText().toFloat() }.getOrDefault(300f).coerceIn(220f, 560f).dp)

    fun save() = file.writeText(value.value.toString())
}

@Composable
fun Sidebar(limit: Dp) {
    val width = SidebarWidth.value.coerceAtMost(limit)
    val current by rememberUpdatedState(width)
    val maximum by rememberUpdatedState(limit.coerceAtMost(560.dp))
    var dragged by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val root = Nav.stack.isEmpty()
    Box(Modifier.width(width).fillMaxHeight()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val home = root && Nav.tab == Tab.Home
                Destination(if (home) R.drawable.ic_home_filled else R.drawable.ic_home, R.string.home, home) { Nav.select(Tab.Home) }
                Destination(R.drawable.ic_search, R.string.search, root && Nav.tab == Tab.Search) { Nav.select(Tab.Search) }
                val library = root && Nav.tab == Tab.Library
                Destination(if (library) R.drawable.ic_library_filled else R.drawable.ic_library, R.string.library, library) {
                    Nav.select(Tab.Library)
                }
                Destination(R.drawable.ic_download, R.string.downloads, Nav.stack.lastOrNull() == Route.Downloads) {
                    Nav.show(Route.Downloads)
                }
                Spacer(Modifier.height(8.dp))
                Saved()
            }
        }
        Box(
            Modifier.align(Alignment.CenterEnd).width(8.dp).fillMaxHeight()
                .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                .draggable(
                    rememberDraggableState {
                        dragged += with(density) { it.toDp() }
                        SidebarWidth.value = dragged.coerceIn(220.dp, maximum.coerceAtLeast(220.dp))
                    },
                    Orientation.Horizontal,
                    startDragImmediately = true,
                    onDragStarted = { dragged = current },
                    onDragStopped = { SidebarWidth.save() },
                ),
        )
    }
}
