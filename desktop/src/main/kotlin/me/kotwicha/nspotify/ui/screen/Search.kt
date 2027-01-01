package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.parseSections
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.Section
import me.kotwicha.nspotify.ui.component.ItemArt
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.desktop.Card
import me.kotwicha.nspotify.ui.desktop.GUTTER
import me.kotwicha.nspotify.ui.desktop.ScrollList
import me.kotwicha.nspotify.ui.desktop.Selection
import me.kotwicha.nspotify.ui.desktop.Shelf
import me.kotwicha.nspotify.ui.desktop.TableRow
import me.kotwicha.nspotify.ui.desktop.Tiles
import me.kotwicha.nspotify.ui.desktop.activate
import me.kotwicha.nspotify.ui.desktop.columnsFor
import me.kotwicha.nspotify.ui.desktop.options
import me.kotwicha.nspotify.ui.desktop.play
import me.kotwicha.nspotify.ui.desktop.secondaryClick
import me.kotwicha.nspotify.ui.load.load

object Query {
    var text by mutableStateOf("")
}

@Composable
fun SearchScreen() {
    var term by remember { mutableStateOf(Query.text.trim()) }
    LaunchedEffect(Query.text) {
        delay(450)
        term = Query.text.trim()
    }
    if (term.isEmpty()) Categories() else Results(term)
}

@Composable
private fun TopResult(item: Item, modifier: Modifier) {
    Surface(
        onClick = { activate(item) },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = if (Selection.holds(item)) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.secondaryClick { options(item) },
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ItemArt(item, Modifier.size(120.dp), corner = 18.dp)
                Text(item.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledIconButton(
                onClick = { play(item) },
                modifier = Modifier.size(64.dp),
            ) {
                Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun Songs(section: Section, limit: Int) {
    Column {
        section.items.take(limit).forEachIndexed { index, item -> TableRow(item, index + 1, among = section.items) { play(item) } }
    }
}

@Composable
private fun Results(term: String) {
    val loaded = load("search", params("term" to term))
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val sections = remember(value) { parseSections(value.optJSONArray("sections")) }
    val top = sections.firstOrNull { it.title == "Top results" }
    val groups = sections.filter { it !== top }
    val best = top?.items?.firstOrNull()
    val songs = groups.firstOrNull { it.title == "Songs" }
    ScrollList {
        item {
            Row(
                Modifier.padding(horizontal = GUTTER, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { group ->
                    FilterChip(
                        selected = chosen == group.title,
                        onClick = { chosen = if (chosen == group.title) null else group.title },
                        label = { Text(group.title) },
                        shape = CircleShape,
                    )
                }
            }
        }
        val picked = groups.firstOrNull { it.title == chosen }
        if (picked != null) {
            item {
                if (picked === songs) {
                    Songs(picked, picked.items.size)
                } else {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = GUTTER - 10.dp)) {
                        Tiles(picked.items, columnsFor(maxWidth, 168.dp, 8.dp)) { item, modifier -> Card(item, modifier) }
                    }
                }
            }
        } else {
            item {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val side = maxWidth >= 900.dp
                    if (side && best != null && songs != null) {
                        Row {
                            TopResult(best, Modifier.width(360.dp).padding(start = GUTTER).height(280.dp))
                            Box(Modifier.weight(1f)) { Songs(songs, 5) }
                        }
                    } else {
                        Column {
                            if (best != null) TopResult(best, Modifier.fillMaxWidth().padding(horizontal = GUTTER))
                            if (songs != null) Songs(songs, 5)
                        }
                    }
                }
            }
            items(groups.filter { it !== songs }) { section -> Shelf(section) }
        }
    }
}
