package me.kotwicha.nspotify.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.parseItems
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.TrackRow
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Editor
import me.kotwicha.nspotify.ui.navigation.Nav
import org.json.JSONArray

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPicker() {
    val uris = Nav.picker ?: return
    val loaded = load("editablePlaylists", params("uri" to uris.first()))
    fun close() {
        Nav.picker = null
    }
    ModalBottomSheet(onDismissRequest = ::close) {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.add_to_playlist),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                Nav.editor = Editor(tracks = uris)
                close()
            }) { Text(stringResource(R.string.new_playlist)) }
        }
        val value = loaded.value
        if (value == null) {
            Column(Modifier.height(320.dp)) { Loading(loaded.error, loaded.retry) }
        } else {
            val playlists = remember(value) { parseItems(value.optJSONArray("items")) }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(playlists, key = { it.uri }) { playlist ->
                    val already = uris.size == 1 && playlist.added
                    val added = stringResource(R.string.already_added)
                    TrackRow(playlist.copy(subtitle = if (already) added else playlist.subtitle)) {
                        if (!already) {
                            change(
                                "addToPlaylist",
                                params("playlist" to playlist.uri, "uris" to JSONArray(uris)),
                                "open",
                                "editablePlaylists",
                                "library",
                            )
                            close()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistEditor() {
    val editor = Nav.editor ?: return
    var name by remember(editor) { mutableStateOf(editor.name) }
    var description by remember(editor) { mutableStateOf(editor.description) }
    AlertDialog(
        onDismissRequest = { Nav.editor = null },
        title = { Text(stringResource(if (editor.uri == null) R.string.new_playlist else R.string.edit_details)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                if (editor.uri != null) {
                    OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.description)) })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val uri = editor.uri
                    if (uri == null) {
                        change(
                            "createPlaylist",
                            params("name" to name.trim(), "uris" to JSONArray(editor.tracks)),
                            "library",
                            "editablePlaylists",
                        ) { Nav.open(it.getString("uri")) }
                    } else {
                        change(
                            "editPlaylist",
                            params("uri" to uri, "name" to name.trim(), "description" to description.trim()),
                            "open",
                            "library",
                            "editablePlaylists",
                        )
                    }
                    Nav.editor = null
                },
            ) { Text(stringResource(if (editor.uri == null) R.string.create else R.string.save)) }
        },
        dismissButton = { TextButton(onClick = { Nav.editor = null }) { Text(stringResource(R.string.cancel)) } },
    )
}
