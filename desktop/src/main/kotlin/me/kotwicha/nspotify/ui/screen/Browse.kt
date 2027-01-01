package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.objects
import me.kotwicha.nspotify.bridge.parseItems
import me.kotwicha.nspotify.bridge.parseSections
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.desktop.GUTTER
import me.kotwicha.nspotify.ui.desktop.ItemRow
import me.kotwicha.nspotify.ui.desktop.ScrollList
import me.kotwicha.nspotify.ui.desktop.Shelf
import me.kotwicha.nspotify.ui.desktop.Tiles
import me.kotwicha.nspotify.ui.desktop.columnsFor
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.load.rememberItems
import me.kotwicha.nspotify.ui.navigation.Nav
import org.json.JSONObject

@Composable
fun PageBar(title: String) = ScreenTitle(title)

@Composable
private fun CategoryCard(card: JSONObject, modifier: Modifier) {
    val color = card.text("color")?.let { Color(android.graphics.Color.parseColor(it)) }
        ?: MaterialTheme.colorScheme.secondaryContainer
    Box(
        modifier.height(120.dp).clip(MaterialTheme.shapes.large).background(color)
            .clickable { Nav.open(card.getString("uri")) },
    ) {
        card.text("image")?.let {
            AsyncImage(
                it,
                null,
                Modifier.align(Alignment.BottomEnd).padding(8.dp).size(80.dp).rotate(20f).clip(MaterialTheme.shapes.small),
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
private fun CategoryGrid(cards: List<JSONObject>) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = GUTTER)) {
        Tiles(cards, columnsFor(maxWidth, 200.dp, 12.dp), spacing = 12.dp) { card, modifier -> CategoryCard(card, modifier) }
    }
}

@Composable
fun Categories() {
    val loaded = load("categories")
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val cards = remember(value) { value.optJSONArray("cards").objects() }
    ScrollList {
        item { ScreenTitle(stringResource(R.string.browse_all)) }
        item { CategoryGrid(cards) }
    }
}

@Composable
fun CategoryScreen(uri: String) {
    val loaded = load("category", params("uri" to uri))
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val cards = remember(value) { value.optJSONArray("cards").objects() }
    val sections = remember(value) { parseSections(value.optJSONArray("sections")) }
    ScrollList {
        item { ScreenTitle(value.optString("title")) }
        if (cards.isNotEmpty()) item { CategoryGrid(cards) }
        items(sections) { section -> Shelf(section) }
    }
}

@Composable
private fun ItemList(title: String, items: List<Item>, more: (() -> Unit)? = null) {
    if (items.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(title)
            EmptyState(R.drawable.ic_person, stringResource(R.string.library_empty))
        }
        return
    }
    ScrollList {
        item { ScreenTitle(title) }
        items(items) { item -> ItemRow(item) }
        if (more != null) item { LaunchedEffect(items.size) { more() } }
    }
}

@Composable
fun DiscographyScreen(uri: String) {
    var offsets by rememberSaveable(uri) { mutableStateOf(intArrayOf(0)) }
    val loads = offsets.map { load("discography", params("uri" to uri, "offset" to it)) }
    val items = rememberItems(loads)
    val last = loads.last().value
    if (loads.first().value == null) return Loading(loads.first().error, loads.first().retry)
    val next = last?.optInt("next") ?: 0
    ItemList(
        stringResource(R.string.discography),
        items,
        more = { offsets += next }.takeIf { last != null && next < last.optInt("total") && next > offsets.last() },
    )
}

@Composable
fun ReleasesScreen() {
    val loaded = load("releases")
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val items = remember(value) { parseItems(value.optJSONArray("items")) }
    ItemList(stringResource(R.string.whats_new), items)
}

@Composable
fun PeopleScreen(kind: String, uri: String) {
    val loaded = load("connections", params("uri" to uri, "kind" to kind))
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val items = remember(value) { parseItems(value.optJSONArray("items")) }
    ItemList(stringResource(if (kind == "followers") R.string.followers else R.string.following), items)
}
