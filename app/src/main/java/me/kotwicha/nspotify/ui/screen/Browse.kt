package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.objects
import me.kotwicha.nspotify.bridge.parseItems
import me.kotwicha.nspotify.bridge.parseSections
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.TrackRow
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.load.rememberItems
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.ArtTheme
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageBar(title: String) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            FilledTonalIconButton(onClick = { Nav.back() }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
private fun CategoryCard(card: JSONObject) {
    val color = card.text("color")?.let { Color(android.graphics.Color.parseColor(it)) }
        ?: MaterialTheme.colorScheme.secondaryContainer
    Box(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(MaterialTheme.shapes.large)
            .background(color)
            .clickable { Nav.open(card.getString("uri")) },
    ) {
        card.text("image")?.let {
            AsyncImage(
                it,
                null,
                Modifier.align(Alignment.BottomEnd).padding(8.dp).size(64.dp).rotate(20f).clip(MaterialTheme.shapes.small),
            )
        }
        Text(
            card.optString("title"),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(14.dp).fillMaxWidth(0.7f),
        )
    }
}

@Composable
fun Categories(bottom: PaddingValues) {
    val loaded = load("categories")
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val cards = remember(value) { value.optJSONArray("cards").objects() }
    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom.calculateBottomPadding()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(cards) { CategoryCard(it) }
    }
}

@Composable
fun CategoryScreen(uri: String, bottom: PaddingValues) {
    val loaded = load("category", params("uri" to uri))
    val value = loaded.value
    Column(Modifier.fillMaxSize()) {
        PageBar(value?.optString("title").orEmpty())
        if (value == null) {
            Loading(loaded.error, loaded.retry)
            return@Column
        }
        val cards = remember(value) { value.optJSONArray("cards").objects() }
        val sections = remember(value) { parseSections(value.optJSONArray("sections")) }
        LazyVerticalGrid(
            GridCells.Fixed(2),
            Modifier.fillMaxSize(),
            contentPadding = bottom,
        ) {
            items(cards) { Box(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) { CategoryCard(it) } }
            items(sections, span = { GridItemSpan(maxLineSpan) }) { section ->
                Column { Shelf(section) { Nav.open(it) } }
            }
        }
    }
}

@Composable
private fun ItemList(items: List<Item>, bottom: PaddingValues, more: (() -> Unit)? = null) {
    if (items.isEmpty()) {
        EmptyState(R.drawable.ic_person, stringResource(R.string.library_empty), Modifier.padding(bottom))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
        items(items) { item -> TrackRow(item) { Nav.open(item) } }
        if (more != null) item { LaunchedEffect(items.size) { more() } }
    }
}

@Composable
fun DiscographyScreen(uri: String, bottom: PaddingValues) {
    var offsets by rememberSaveable(uri) { mutableStateOf(intArrayOf(0)) }
    val loads = offsets.map { load("discography", params("uri" to uri, "offset" to it)) }
    val items = rememberItems(loads)
    val last = loads.last().value
    Column(Modifier.fillMaxSize()) {
        PageBar(stringResource(R.string.discography))
        if (loads.first().value == null) {
            Loading(loads.first().error, loads.first().retry)
        } else {
            val next = last?.optInt("next") ?: 0
            ItemList(items, bottom, more = { offsets += next }.takeIf { last != null && next < last.optInt("total") && next > offsets.last() })
        }
    }
}

@Composable
fun ReleasesScreen(bottom: PaddingValues) {
    val loaded = load("releases")
    val value = loaded.value
    Column(Modifier.fillMaxSize()) {
        PageBar(stringResource(R.string.whats_new))
        if (value == null) {
            Loading(loaded.error, loaded.retry)
        } else {
            val items = remember(value) { parseItems(value.optJSONArray("items")) }
            ItemList(items, bottom)
        }
    }
}

@Composable
fun Lyrics(player: Player) {
    val track = player.track ?: return
    val loaded = load("lyrics", params("uri" to track.uri))
    val now = position(player)
    ArtTheme(track.image) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(), color = colors.primaryContainer) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    IconButton(onClick = { Nav.lyrics = false }) {
                        Icon(painterResource(R.drawable.ic_down), stringResource(R.string.back))
                    }
                    Column(Modifier.align(Alignment.Center).padding(horizontal = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val value = loaded.value
                if (value == null) {
                    Loading(loaded.error, loaded.retry)
                    return@Column
                }
                val lines = remember(value) { value.optJSONArray("lines").objects() }
                if (lines.isEmpty()) {
                    EmptyState(R.drawable.ic_lyrics, stringResource(R.string.no_lyrics))
                    return@Column
                }
                val synced = value.optBoolean("synced")
                val current = if (synced) lines.indexOfLast { it.optLong("time") <= now } else -1
                val state = rememberLazyListState()
                LaunchedEffect(current) {
                    if (current >= 0) state.animateScrollToItem(current, -state.layoutInfo.viewportSize.height / 3)
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = state,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(lines) { index, line ->
                        Text(
                            line.optString("words"),
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.onPrimaryContainer.copy(alpha = if (!synced || index == current) 1f else 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = synced) { Spotify.seek(line.optLong("time")) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PeopleScreen(kind: String, uri: String, bottom: PaddingValues) {
    val loaded = load("connections", params("uri" to uri, "kind" to kind))
    val value = loaded.value
    Column(Modifier.fillMaxSize()) {
        PageBar(stringResource(if (kind == "followers") R.string.followers else R.string.following))
        if (value == null) {
            Loading(loaded.error, loaded.retry)
        } else {
            val items = remember(value) { parseItems(value.optJSONArray("items")) }
            ItemList(items, bottom)
        }
    }
}
