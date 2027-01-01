package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.objects
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.TrackRow
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.load.rememberItems
import me.kotwicha.nspotify.ui.navigation.CollectionTarget
import me.kotwicha.nspotify.ui.navigation.Editor
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import org.json.JSONArray

private const val PAGE = 50

private fun options(array: JSONArray?): List<Pair<String, String>> =
    array.objects().map { it.getString("id") to it.getString("name") }

@Composable
fun LibraryScreen(bottom: PaddingValues, folder: String? = null) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var order by rememberSaveable { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var term by rememberSaveable { mutableStateOf("") }
    var sorting by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        delay(350)
        term = text.trim()
    }
    var pages by rememberSaveable(filter, order, term) { mutableIntStateOf(1) }
    val loads = (0 until pages).map {
        load("library", params("filter" to filter, "offset" to it * PAGE, "order" to order, "text" to term, "folder" to folder))
    }
    val items = rememberItems(loads)
    val head = loads.first().value
    val total = head?.optInt("total") ?: 0
    var filters by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var orders by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    LaunchedEffect(head) {
        if (head == null) return@LaunchedEffect
        if (filter == null) filters = options(head.optJSONArray("filters"))
        orders = options(head.optJSONArray("orders"))
    }

    fun manage(item: Item) {
        Nav.collection = CollectionTarget(
            uri = item.uri,
            type = item.type,
            title = item.title,
            image = item.image,
            saved = true,
            pinned = item.pinned,
            owned = item.owned,
        )
    }

    Column(Modifier.fillMaxSize()) {
        val actions: @Composable () -> Unit = {
            IconButton(onClick = {
                searching = !searching
                text = ""
                term = ""
            }) {
                Icon(painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search), stringResource(R.string.find_in_list))
            }
            IconButton(onClick = { Nav.show(Route.Downloads) }) {
                Icon(painterResource(R.drawable.ic_download), stringResource(R.string.downloads))
            }
            IconButton(onClick = { Nav.editor = Editor() }) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.new_playlist))
            }
        }
        if (folder == null) ScreenTitle(stringResource(R.string.library), actions) else PageBar(stringResource(R.string.folder))
        if (searching) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.find_in_list)) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Box {
                    AssistChip(
                        onClick = { sorting = true },
                        label = { Text(orders.firstOrNull { it.first == order }?.second ?: stringResource(R.string.sort)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_sort), null) },
                        shape = CircleShape,
                    )
                    DropdownMenu(sorting, onDismissRequest = { sorting = false }) {
                        orders.forEach { (id, name) ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = {
                                    order = id
                                    sorting = false
                                },
                            )
                        }
                    }
                }
            }
            items(filters) { (id, name) ->
                FilterChip(
                    selected = filter == id,
                    onClick = { filter = if (filter == id) null else id },
                    label = { Text(name) },
                    shape = CircleShape,
                )
            }
        }
        when {
            head == null -> Loading(loads.first().error, loads.first().retry)
            items.isEmpty() -> EmptyState(R.drawable.ic_library, stringResource(R.string.library_empty))
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = bottom.calculateBottomPadding()),
            ) {
                items(items) { item -> TrackRow(item, onLong = { manage(item) }) { Nav.open(item) } }
                if (loads.last().value != null && pages * PAGE < total) {
                    item { LaunchedEffect(pages) { pages++ } }
                }
            }
        }
    }
}
