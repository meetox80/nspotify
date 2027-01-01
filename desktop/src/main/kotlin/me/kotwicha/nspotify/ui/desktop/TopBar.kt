package me.kotwicha.nspotify.ui.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.engine.Ublock
import me.kotwicha.nspotify.platform.Browser
import me.kotwicha.nspotify.ui.about.About
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.segment
import me.kotwicha.nspotify.ui.downloads.DownloadIcon
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import me.kotwicha.nspotify.ui.navigation.Tab
import me.kotwicha.nspotify.ui.screen.Query

@Composable
private fun AccountMenu() {
    var open by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    if (about) About { about = false }
    Box {
        val profile = load("profile").value
        val picture = profile?.text("image")
        val initial = profile?.text("name")?.take(1)
        FilledTonalIconButton(onClick = { open = true }, modifier = Modifier.size(44.dp)) {
            when {
                picture != null -> AsyncImage(
                    picture,
                    contentDescription = stringResource(R.string.more),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                initial != null -> Text(initial, style = MaterialTheme.typography.titleMedium)
                else -> Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.more))
            }
        }
        DropdownMenu(
            open,
            onDismissRequest = { open = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.width(280.dp),
        ) {
            val own = profile?.text("uri")
            val entries = buildList<Triple<Int, Int, () -> Unit>> {
                add(Triple(R.drawable.ic_settings, R.string.settings) { SettingsScreen.open = true })
                add(Triple(R.drawable.ic_sleep, R.string.sleep_timer) { Nav.sleep = true })
                if (Ublock.available) add(Triple(R.drawable.ic_shield, R.string.ublock_settings) { Browser.openUblockSettings() })
                add(Triple(R.drawable.ic_web, R.string.web_player) { Spotify.webRequested = true })
                add(Triple(R.drawable.ic_info, R.string.credits) { about = true })
                add(Triple(R.drawable.ic_logout, R.string.sign_out) { Browser.signOut() })
            }
            Surface(
                onClick = {
                    open = false
                    own?.let(Nav::open)
                },
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(picture, Modifier.size(48.dp), shape = CircleShape)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(profile?.text("name").orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(stringResource(R.string.profile), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            entries.forEachIndexed { index, (icon, label, action) ->
                Surface(
                    onClick = {
                        open = false
                        action()
                    },
                    shape = segment(index, entries.size),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(painterResource(icon), null, Modifier.size(20.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun TopBar() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilledTonalIconButton(
            onClick = { Nav.back() },
            enabled = Nav.stack.isNotEmpty(),
            modifier = Modifier.size(44.dp),
        ) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
        }
        Box(Modifier.weight(1f)) {
            if (!Screen.narrow || Nav.tab == Tab.Search && Nav.stack.isEmpty())
            TextField(
                value = Query.text,
                onValueChange = {
                    Query.text = it
                    if (Nav.stack.isNotEmpty() || Nav.tab != Tab.Search) Nav.select(Tab.Search)
                },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                trailingIcon = {
                    if (Query.text.isNotEmpty()) {
                        IconButton(onClick = { Query.text = "" }) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear))
                        }
                    }
                },
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 56.dp).onFocusChanged {
                    if (it.isFocused && (Nav.stack.isNotEmpty() || Nav.tab != Tab.Search)) Nav.select(Tab.Search)
                },
            )
        }
        FilledTonalIconButton(onClick = { Nav.show(Route.Downloads) }, modifier = Modifier.size(44.dp)) {
            DownloadIcon()
        }
        FilledTonalIconButton(onClick = { Nav.show(Route.Releases) }, modifier = Modifier.size(44.dp)) {
            Icon(painterResource(R.drawable.ic_bell), stringResource(R.string.whats_new))
        }
        AccountMenu()
    }
}
