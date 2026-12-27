package me.kotwicha.nspotify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.Images
import me.kotwicha.nspotify.Item
import me.kotwicha.nspotify.Spotify
import me.kotwicha.nspotify.parseSections

@Composable
fun ScreenTitle(title: String, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = GUTTER, end = GUTTER, top = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun Shortcuts(items: List<Item>) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = GUTTER)) {
        val columns = columnsFor(maxWidth, if (Screen.narrow) 160.dp else 250.dp, 10.dp).coerceAtMost(4)
        Tiles(items.take(8), columns, spacing = 10.dp) { item, modifier ->
            val active = Spotify.player?.context == item.uri
            Surface(
                onClick = { activate(item) },
                shape = RoundedCornerShape(14.dp),
                color = if (Selection.holds(item)) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else if (active) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                },
                modifier = modifier.height(64.dp).secondaryClick { options(item) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Art(item.image, Modifier.size(64.dp), shape = RectangleShape, liked = item.type == "collection")
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    if (active) {
                        Equalizer(Spotify.player?.playing == true, MaterialTheme.colorScheme.primary, Modifier.padding(end = 14.dp).size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen() {
    val loaded = load("home")
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val sections = remember(value) { parseSections(value.optJSONArray("sections")) }
    val shortcuts = sections.firstOrNull()?.takeIf { it.title.isEmpty() }
    val rest = if (shortcuts == null) sections else sections.drop(1)
    val context = LocalContext.current
    LaunchedEffect(sections) {
        Images.preload(context, sections.flatMap { section -> section.items.mapNotNull { it.image } })
    }
    ScrollList {
        item { ScreenTitle(value.optString("title")) }
        if (shortcuts != null) item { Shortcuts(shortcuts.items) }
        items(rest) { section -> Shelf(section) }
    }
}
