package me.kotwicha.nspotify.ui.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.LikeButton
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route
import me.kotwicha.nspotify.ui.navigation.Tab
import me.kotwicha.nspotify.ui.screen.Panel
import me.kotwicha.nspotify.ui.screen.Side
import me.kotwicha.nspotify.ui.screen.SidePanel
import me.kotwicha.nspotify.ui.screen.toggle

val BREAKPOINT = 700.dp

object Screen {
    var narrow by mutableStateOf(false)
}

@Composable
fun MiniPlayer(player: Player) {
    val track = player.track ?: return
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(
            Modifier.clickable { Panel.side = Side.Playing }.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Art(track.image, Modifier.size(48.dp), shape = RoundedCornerShape(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LikeButton(track)
            IconButton(onClick = { toggle(player) }) {
                Icon(
                    painterResource(if (player.playing) R.drawable.ic_pause else R.drawable.ic_play),
                    stringResource(if (player.playing) R.string.pause else R.string.play),
                )
            }
        }
    }
}

@Composable
fun BottomBar() {
    val downloads = Nav.stack.lastOrNull() == Route.Downloads
    NavigationBar {
        listOf(
            Triple(Tab.Home, R.drawable.ic_home, R.string.home),
            Triple(Tab.Search, R.drawable.ic_search, R.string.search),
            Triple(Tab.Library, R.drawable.ic_library, R.string.library),
        ).forEach { (tab, icon, label) ->
            NavigationBarItem(
                selected = !downloads && Nav.tab == tab,
                onClick = { Nav.select(tab) },
                icon = { Icon(painterResource(icon), null) },
                label = { Text(stringResource(label)) },
            )
        }
        NavigationBarItem(
            selected = downloads,
            onClick = { Nav.show(Route.Downloads) },
            icon = { Icon(painterResource(R.drawable.ic_download), null) },
            label = { Text(stringResource(R.string.downloads)) },
        )
    }
}

@Composable
fun FullPlayer(player: Player?, side: Side) {
    AnimatedVisibility(
        Panel.side != null && player?.track != null,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
    ) {
        Box(Modifier.fillMaxSize()) { player?.let { SidePanel(it, side) } }
    }
}
