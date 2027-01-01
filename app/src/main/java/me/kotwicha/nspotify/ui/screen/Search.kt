package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.parseSections
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.model.Section
import me.kotwicha.nspotify.ui.component.ItemArt
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.TrackRow
import me.kotwicha.nspotify.ui.component.bouncy
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.ArtTheme

@Composable
fun SearchScreen(bottom: PaddingValues) {
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var term by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(text) {
        delay(450)
        term = text.trim()
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = 8.dp)) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = {
                        text = ""
                        term = ""
                    }) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                term = text.trim()
                focus.clearFocus()
            }),
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(56.dp),
        )
        if (term.isEmpty()) {
            Categories(bottom)
        } else {
            Results(term, bottom)
        }
    }
}

@Composable
private fun TopResult(item: Item, onClick: () -> Unit) {
    ArtTheme(item.image) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).bouncy(onClick = onClick),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ItemArt(item, Modifier.size(104.dp), corner = 18.dp)
                    Text(
                        item.title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledIconButton(
                    onClick = {
                        val context = if (item.type == ItemType.Track) item.albumUri ?: item.uri else item.uri
                        Spotify.send("play", params("context" to context, "track" to item.uri.takeIf { item.type == ItemType.Track }))
                    },
                    modifier = Modifier.size(64.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(32.dp))
                }
            }
        }
    }
}

@Composable
private fun Results(term: String, bottom: PaddingValues) {
    val focus = LocalFocusManager.current
    val loaded = load("search", params("term" to term))
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val sections = remember(value) { parseSections(value.optJSONArray("sections")) }
    val top = sections.firstOrNull { it.title == "Top results" }
    val groups = sections.filter { it !== top }
    val shown: List<Section> = groups.filter { chosen == null || it.title == chosen }
    val onClick: (Item) -> Unit = { item ->
        focus.clearFocus()
        if (item.type == ItemType.Track || item.type == ItemType.Episode) {
            Spotify.send("play", params("context" to (item.albumUri ?: item.uri), "track" to item.uri))
        } else {
            Nav.open(item)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                items(groups) { group ->
                    FilterChip(
                        selected = chosen == group.title,
                        onClick = { chosen = if (chosen == group.title) null else group.title },
                        label = { Text(group.title) },
                        shape = CircleShape,
                    )
                }
            }
        }
        val best = top?.items?.firstOrNull()
        if (chosen == null && best != null) item { TopResult(best) { onClick(best) } }
        shown.forEach { section ->
            item {
                Text(
                    section.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 12.dp),
                )
            }
            val rows = if (chosen == null) section.items.take(5) else section.items
            itemsIndexed(rows) { index, item -> TrackRow(item) { onClick(item) } }
        }
    }
}
