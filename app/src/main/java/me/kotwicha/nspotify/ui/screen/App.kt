package me.kotwicha.nspotify.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.platform.Network
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.StatusFade
import me.kotwicha.nspotify.ui.downloads.DownloadsScreen
import me.kotwicha.nspotify.ui.downloads.OfflineScreen
import me.kotwicha.nspotify.ui.equalizer.EqualizerSheet
import me.kotwicha.nspotify.ui.load.clearCache
import me.kotwicha.nspotify.ui.menu.Sheets
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import me.kotwicha.nspotify.ui.navigation.Tab
import me.kotwicha.nspotify.ui.picture.Picture
import me.kotwicha.nspotify.ui.theme.AppTheme

private class Destination(val tab: Tab, val icon: Int, val selected: Int, val label: Int)

private val destinations = listOf(
    Destination(Tab.Home, R.drawable.ic_home, R.drawable.ic_home_filled, R.string.home),
    Destination(Tab.Search, R.drawable.ic_search, R.drawable.ic_search, R.string.search),
    Destination(Tab.Library, R.drawable.ic_library, R.drawable.ic_library_filled, R.string.library),
)

@Composable
fun App() {
    AppTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            val form = Spotify.form
            when {
                !Network.online -> OfflineScreen()
                Spotify.signedIn == true -> Main()
                Spotify.signedIn == false && form != null -> SignIn(form)
                else -> Loading()
            }
        }
    }
}

@Composable
private fun Screen(route: Route?, tab: Tab, bottom: PaddingValues) {
    when (route) {
        is Route.Page -> DetailScreen(route.uri, bottom)
        is Route.Folder -> LibraryScreen(bottom, route.uri)
        is Route.Category -> CategoryScreen(route.uri, bottom)
        is Route.Discography -> DiscographyScreen(route.uri, bottom)
        is Route.People -> PeopleScreen(route.kind, route.uri, bottom)
        Route.Releases -> ReleasesScreen(bottom)
        Route.Downloads -> DownloadsScreen(bottom)
        null -> when (tab) {
            Tab.Home -> HomeScreen(bottom)
            Tab.Search -> SearchScreen(bottom)
            Tab.Library -> LibraryScreen(bottom)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Main() {
    val snackbar = remember { SnackbarHostState() }
    val holder = rememberSaveableStateHolder()
    val player = Spotify.player
    val error = Spotify.error
    LaunchedEffect(Unit) {
        clearCache()
        Nav.reset()
        Nav.ready()
        Spotify.send("refresh")
    }
    LaunchedEffect(error) {
        if (error != null) {
            snackbar.showSnackbar(error)
            Spotify.error = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                Column {
                    if (player?.track != null) MiniPlayer(player)
                    ShortNavigationBar(containerColor = Color.Transparent) {
                        destinations.forEach { destination ->
                            val selected = Nav.tab == destination.tab
                            ShortNavigationBarItem(
                                selected = selected,
                                onClick = { Nav.select(destination.tab) },
                                icon = { Icon(painterResource(if (selected) destination.selected else destination.icon), null) },
                                label = { Text(stringResource(destination.label)) },
                            )
                        }
                    }
                }
                }
            },
        ) { padding ->
            val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
            AnimatedContent(
                targetState = Nav.stack.lastOrNull() to Nav.tab,
                transitionSpec = { fadeIn() + slideInVertically { it / 24 } togetherWith fadeOut() },
                label = "screen",
            ) { (detail, tab) ->
                holder.SaveableStateProvider(detail?.toString() ?: tab.name) {
                    Screen(detail, tab, bottom)
                }
            }
        }
        if (Nav.stack.isEmpty() && Nav.tab != Tab.Home) {
            StatusFade()
        }
        var shown by remember { mutableStateOf<Player?>(null) }
        if (player?.track != null) shown = player
        AnimatedVisibility(
            visible = player?.track != null && Nav.nowPlaying,
            enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it },
            exit = slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it },
        ) {
            shown?.let { NowPlaying(it) }
        }
        if (player != null && Nav.queue) Queue(player)
        if (Nav.equalizer) EqualizerSheet()
        if (player?.track != null && Nav.lyrics) Lyrics(player)
        Sheets()
        Nav.picture?.let { Picture(it) }
    }
}
