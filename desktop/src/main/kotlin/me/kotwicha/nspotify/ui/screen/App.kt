package me.kotwicha.nspotify.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.platform.Browser
import me.kotwicha.nspotify.platform.Network
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.desktop.BREAKPOINT
import me.kotwicha.nspotify.ui.desktop.BottomBar
import me.kotwicha.nspotify.ui.desktop.FullPlayer
import me.kotwicha.nspotify.ui.desktop.MiniPlayer
import me.kotwicha.nspotify.ui.desktop.Screen
import me.kotwicha.nspotify.ui.desktop.Settings
import me.kotwicha.nspotify.ui.desktop.Sidebar
import me.kotwicha.nspotify.ui.desktop.SongTheme
import me.kotwicha.nspotify.ui.desktop.StartupScreen
import me.kotwicha.nspotify.ui.desktop.TopBar
import me.kotwicha.nspotify.ui.downloads.DownloadsScreen
import me.kotwicha.nspotify.ui.downloads.OfflineScreen
import me.kotwicha.nspotify.ui.load.clearCache
import me.kotwicha.nspotify.ui.menu.Sheets
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import me.kotwicha.nspotify.ui.navigation.Tab
import me.kotwicha.nspotify.ui.picture.Picture
import me.kotwicha.nspotify.ui.theme.AppTheme

@Composable
fun App() {
    AppTheme {
        SongTheme(Spotify.player?.track?.image) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            val form = Spotify.form
            when {
                !Network.online -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 720.dp)) { OfflineScreen() }
                }
                Browser.windowOpen -> EmptyState(
                    R.drawable.ic_web,
                    stringResource(R.string.web_window),
                    action = stringResource(R.string.web_window_close),
                    onAction = Browser::closeWindow,
                )
                Spotify.signedIn == true -> Main()
                Spotify.signedIn == false && form != null -> Welcome(form)
                else -> StartupScreen()
            }
        }
        }
    }
}

@Composable
private fun Destinations(route: Route?, tab: Tab) {
    when (route) {
        is Route.Page -> DetailScreen(route.uri)
        is Route.Folder -> LibraryScreen(route.uri)
        is Route.Category -> CategoryScreen(route.uri)
        is Route.Discography -> DiscographyScreen(route.uri)
        is Route.People -> PeopleScreen(route.kind, route.uri)
        Route.Releases -> ReleasesScreen()
        Route.Downloads -> DownloadsScreen(androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp))
        null -> when (tab) {
            Tab.Home -> HomeScreen()
            Tab.Search -> SearchScreen()
            Tab.Library -> LibraryScreen()
        }
    }
}

@Composable
private fun Main() {
    val snackbar = remember { SnackbarHostState() }
    val holder = rememberSaveableStateHolder()
    val player = Spotify.player
    val error = Spotify.error
    var shown by remember { mutableStateOf(Side.Queue) }
    Panel.side?.let { shown = it }
    var current by remember { mutableStateOf<Player?>(null) }
    if (player?.track != null) current = player
    LaunchedEffect(Unit) {
        clearCache()
        Nav.reset()
        Nav.ready()
        Panel.side = null
        Query.text = ""
        Spotify.send("refresh")
    }
    LaunchedEffect(error) {
        if (error != null) {
            snackbar.showSnackbar(error)
            Spotify.error = null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < BREAKPOINT
        SideEffect { Screen.narrow = narrow }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (!narrow) Sidebar(limit = this@BoxWithConstraints.maxWidth - 400.dp)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar()
                        AnimatedContent(
                            targetState = Nav.stack.lastOrNull() to Nav.tab,
                            transitionSpec = { fadeIn() + slideInVertically { it / 48 } togetherWith fadeOut() },
                            label = "screen",
                            modifier = Modifier.weight(1f),
                        ) { (detail, tab) ->
                            holder.SaveableStateProvider(detail?.toString() ?: tab.name) {
                                Box(Modifier.fillMaxSize()) { Destinations(detail, tab) }
                            }
                        }
                    }
                    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                }
                if (!narrow) AnimatedVisibility(
                    Panel.side != null && player?.track != null,
                    enter = expandHorizontally(),
                    exit = shrinkHorizontally(),
                ) {
                    Box(Modifier.width(360.dp).fillMaxHeight()) { current?.let { SidePanel(it, shown) } }
                }
            }
            if (narrow) {
                if (player?.track != null) MiniPlayer(player)
                BottomBar()
            } else if (player?.track != null) {
                PlayerBar(player)
            }
        }
        if (narrow) FullPlayer(current, shown)
        Sheets()
        Settings()
        Nav.picture?.let { Picture(it) }
    }
}
