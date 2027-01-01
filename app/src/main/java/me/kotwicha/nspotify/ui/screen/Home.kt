package me.kotwicha.nspotify.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.parseSections
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.platform.Browser
import me.kotwicha.nspotify.ui.about.About
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.StatusFade
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.downloads.DownloadIcon
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import me.kotwicha.nspotify.ui.theme.ArtTheme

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
fun HomeScreen(bottom: PaddingValues) {
    val loaded = load("home")
    val value = loaded.value ?: return Loading(loaded.error, loaded.retry)
    val sections = remember(value) { parseSections(value.optJSONArray("sections")) }
    val onClick: (Item) -> Unit = { item ->
        if (item.type == ItemType.Track || item.type == ItemType.Episode) {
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
                    DownloadIcon()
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
