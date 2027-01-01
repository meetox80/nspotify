package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.parseSections
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.TrackRow
import me.kotwicha.nspotify.ui.component.bouncy
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.invalidate
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.load.rememberItems
import me.kotwicha.nspotify.ui.navigation.CollectionTarget
import me.kotwicha.nspotify.ui.navigation.Menu
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import me.kotwicha.nspotify.ui.theme.ArtTheme
import me.kotwicha.nspotify.ui.theme.muted

private enum class Order(val label: Int) {
    Custom(R.string.sort_custom),
    Title(R.string.sort_title),
    Artist(R.string.sort_artist),
    Duration(R.string.sort_duration),
}

private fun arrange(tracks: List<Item>, query: String, order: Order): List<Item> {
    val found = tracks.filter { it.title.contains(query, true) || it.subtitle.contains(query, true) }
    return when (order) {
        Order.Custom -> found
        Order.Title -> found.sortedBy { it.title.lowercase() }
        Order.Artist -> found.sortedBy { it.subtitle.lowercase() }
        Order.Duration -> found.sortedBy { it.duration }
    }
}

@Composable
private fun Filter(text: String, onText: (String) -> Unit, order: Order, onOrder: (Order) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.find_in_list)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            shape = CircleShape,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { open = true }) {
                Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.sort))
            }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                Order.entries.forEach { value ->
                    DropdownMenuItem(
                        text = { Text(stringResource(value.label)) },
                        trailingIcon = { if (value == order) Icon(painterResource(R.drawable.ic_check), null) },
                        onClick = {
                            onOrder(value)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailScreen(uri: String, bottom: PaddingValues) {
    var offsets by remember(uri) { mutableStateOf(listOf(0)) }
    var query by rememberSaveable(uri) { mutableStateOf("") }
    var order by rememberSaveable(uri) { mutableStateOf(Order.Custom) }
    val loads = offsets.map { load("open", params("uri" to uri, "offset" to it)) }
    val first = loads.first()
    val page = first.value ?: return Loading(first.error, first.retry)
    val tracks = rememberItems(loads, "tracks")
    val sections = remember(page) { parseSections(page.optJSONArray("sections")) }
    val context = page.optString("context")
    val type = ItemType.of(page.optString("type"))
    val image = page.text("image")
    val last = loads.last().value
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 640 } }
    val title = if (type == ItemType.Collection) stringResource(R.string.liked_songs) else page.optString("title")
    val saved = Spotify.isLiked(uri, page.optBoolean("saved"))
    val owned = page.optBoolean("owned")
    val description = page.optString("description")
    val listed = type == ItemType.Playlist || type == ItemType.Collection
    val filtering = query.isNotBlank() || order != Order.Custom
    val more = last != null && last.optInt("next") < last.optInt("total") && last.optInt("next") > offsets.last()
    LaunchedEffect(filtering, offsets.size, more) {
        if (filtering && more) offsets = offsets + last.getInt("next")
    }
    val shown = remember(tracks, query, order) { arrange(tracks, query.trim(), order) }

    ArtTheme(image) {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.fillMaxSize().background(colors.surface)) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = bottom) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface)))
                            .statusBarsPadding()
                            .padding(top = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val shape = if (type == ItemType.Artist || type == ItemType.User) CircleShape else RoundedCornerShape(28.dp)
                        val full = page.text("full") ?: image
                        Art(
                            image,
                            Modifier.size(232.dp).shadow(24.dp, shape).bouncy { if (full != null) Nav.picture = full },
                            shape = shape,
                            liked = type == ItemType.Collection,
                        )
                        Text(
                            title,
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp),
                        )
                        if (type == ItemType.User) {
                            Row(
                                Modifier.padding(top = 8.dp, bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val followers = page.optInt("followers")
                                listOf(
                                    "followers" to pluralStringResource(R.plurals.followers_count, followers, followers),
                                    "following" to stringResource(R.string.following_count, page.optInt("following")),
                                ).forEach { (kind, label) ->
                                    AssistChip(
                                        onClick = { Nav.show(Route.People(uri, kind)) },
                                        label = { Text(label) },
                                        shape = CircleShape,
                                    )
                                }
                            }
                        } else Text(
                            page.optString("subtitle"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                        )
                        if (description.isNotEmpty()) {
                            var expanded by remember(uri) { mutableStateOf(false) }
                            Text(
                                description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.muted,
                                textAlign = TextAlign.Center,
                                maxLines = if (expanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 24.dp).bouncy { expanded = !expanded },
                            )
                        }
                        if (type != ItemType.User) Row(
                            Modifier.padding(top = 12.dp, bottom = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (type != ItemType.Collection && !owned) {
                                IconButton(onClick = {
                                    Spotify.setLiked(uri, !saved) { invalidate("library", "open") }
                                }) {
                                    Icon(
                                        painterResource(if (saved) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                                        stringResource(
                                            when {
                                                type == ItemType.Artist -> if (saved) R.string.unfollow else R.string.follow
                                                else -> if (saved) R.string.remove_like else R.string.like
                                            },
                                        ),
                                        tint = if (saved) colors.primary else colors.onSurfaceVariant,
                                    )
                                }
                            }
                            if (type != ItemType.Show && type != ItemType.Episode) {
                                FilledTonalIconButton(
                                    onClick = { Spotify.send("play", params("context" to context, "shuffle" to true)) },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(56.dp),
                                ) {
                                    Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.shuffle))
                                }
                            }
                            Button(
                                onClick = {
                                    val shuffle = if (type == ItemType.Show || type == ItemType.Episode) null else false
                                    Spotify.send("play", params("context" to context, "shuffle" to shuffle))
                                },
                                shapes = ButtonDefaults.shapes(),
                                contentPadding = PaddingValues(horizontal = 40.dp, vertical = 18.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_play), null, Modifier.size(28.dp))
                                Text(
                                    stringResource(R.string.play),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            IconButton(onClick = {
                                Nav.collection = CollectionTarget(
                                    uri = uri,
                                    type = type,
                                    title = title,
                                    image = image,
                                    saved = saved,
                                    owned = owned,
                                    description = description,
                                    tracks = tracks.map { it.uri },
                                )
                            }) {
                                Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more))
                            }
                        }
                        if (type == ItemType.Artist) {
                            AssistChip(
                                onClick = { Nav.show(Route.Discography(uri)) },
                                label = { Text(stringResource(R.string.discography)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_album), null) },
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                        }
                    }
                }
                if (type == ItemType.User && tracks.isNotEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.top_tracks),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
                        )
                    }
                }
                if (listed) item { Filter(query, { query = it }, order) { order = it } }
                itemsIndexed(shown) { index, track ->
                    val editable = page.optBoolean("editable") && !filtering
                    val menu = Menu(
                        item = track,
                        playlist = uri.takeIf { editable },
                        above = shown.getOrNull(index - 1)?.uid,
                        below = shown.getOrNull(index + 1)?.uid,
                    )
                    TrackRow(track, number = if (type == ItemType.Album) index + 1 else null, menu = menu) {
                        val from = if (type == ItemType.User) track.albumUri ?: track.uri else context
                        Spotify.send("play", params("context" to from, "track" to track.uri, "uid" to track.uid))
                    }
                }
                if (more) {
                    item { LaunchedEffect(offsets.size) { offsets = offsets + last.getInt("next") } }
                }
                items(sections) { section -> Column { Shelf(section) { Nav.open(it) } } }
            }
            TopAppBar(
                title = { if (scrolled) Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    FilledTonalIconButton(onClick = { Nav.back() }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (scrolled) colors.surfaceContainer else Color.Transparent,
                ),
            )
        }
    }
}
