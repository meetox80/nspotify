package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.component.TrackRow
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.navigation.Menu
import me.kotwicha.nspotify.ui.navigation.Nav

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Queue(player: Player) {
    ModalBottomSheet(onDismissRequest = { Nav.queue = false }) {
        Text(
            stringResource(R.string.next_up),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 24.dp, bottom = 16.dp),
        )
        if (player.queue.isEmpty()) {
            EmptyState(R.drawable.ic_queue, stringResource(R.string.queue_empty), Modifier.height(320.dp))
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                itemsIndexed(player.queue) { index, item ->
                    TrackRow(item, menu = Menu(item, queued = true)) {
                        Spotify.send("skipTo", params("uri" to item.uri, "uid" to item.uid))
                    }
                }
            }
        }
    }
}
