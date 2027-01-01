package me.kotwicha.nspotify.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.Device
import me.kotwicha.nspotify.Downloads
import me.kotwicha.nspotify.text
import me.kotwicha.nspotify.Item
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.parseItems
import me.kotwicha.nspotify.SleepTimer
import me.kotwicha.nspotify.Spotify
import me.kotwicha.nspotify.objects
import org.json.JSONArray
import org.json.JSONObject

fun change(
    method: String,
    parameters: JSONObject,
    vararg stale: String,
    done: (JSONObject) -> Unit = {},
) = Spotify.launch {
    val result = call(method, parameters)
    invalidate(*stale)
    done(result)
}

fun downloadAll(uri: String) = Spotify.launch {
    var offset = 0
    do {
        val page = call("open", params("uri" to uri, "offset" to offset))
        Downloads.add(parseItems(page.optJSONArray("tracks")), page.text("image"))
        val next = page.optInt("next")
        val more = next > offset && next < page.optInt("total")
        offset = next
    } while (more)
}

fun startRadio(uri: String) = Spotify.launch {
    Nav.open(call("radio", params("uri" to uri)).getString("uri"))
}

class Choice(val icon: Int, val label: String, val action: () -> Unit)

@Composable
private fun SheetHeader(image: String?, title: String, subtitle: String, liked: Boolean = false) {
    Row(
        Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Art(image, Modifier.size(64.dp), liked = liked)
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(subtitle, color = MaterialTheme.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceSheet(onDismiss: () -> Unit, header: @Composable () -> Unit, choices: List<Choice>, pending: Loaded? = null) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        header()
        if (pending != null) {
            Column(Modifier.height(320.dp)) { Loading(pending.error, pending.retry) }
        } else {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEachIndexed { index, choice ->
                    SheetAction(choice.icon, choice.label, index, choices.size, choice.action)
                }
                Spacer(Modifier.height(24.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
fun TrackSheet() {
    val menu = Nav.menu ?: return
    val item = menu.item
    val context = LocalContext.current
    val liked = Spotify.isLiked(item)
    val playlistChanged = arrayOf("open", "editablePlaylists", "library")
    fun close() {
        Nav.menu = null
    }
    val track = item.type == "track"
    val saved = Downloads.find(item.uri)
    val downloadLabel = stringResource(if (saved == null) R.string.download else R.string.remove_download)

    val likeLabel = stringResource(if (liked) R.string.remove_like else R.string.like)
    val playlistLabel = stringResource(R.string.add_to_playlist)
    val removeLabel = stringResource(R.string.remove_from_playlist)
    val upLabel = stringResource(R.string.move_up)
    val downLabel = stringResource(R.string.move_down)
    val queueLabel = stringResource(R.string.add_to_queue)
    val nextLabel = stringResource(R.string.play_next)
    val unqueueLabel = stringResource(R.string.remove_from_queue)
    val albumLabel = stringResource(R.string.go_to_album)
    val artistLabels = item.artists.map { stringResource(R.string.go_to_artist, it.name) }
    val episodeLabel = stringResource(R.string.episode_details)
    val radioLabel = stringResource(R.string.start_radio)
    val creditsLabel = stringResource(R.string.credits)
    val shareLabel = stringResource(R.string.share)
    val songBlocked = item.uri in Spotify.blocked
    val blockLabel = stringResource(if (songBlocked) R.string.unblock_song else R.string.block_song)
    val blockArtistLabels = item.artists.map {
        stringResource(if (it.uri in Spotify.blocked) R.string.unblock_artist else R.string.block_artist, it.name)
    }

    val choices = buildList {
        add(Choice(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, likeLabel) {
            Spotify.toggleLike(item)
            close()
        })
        add(Choice(R.drawable.ic_playlist_add, playlistLabel) {
            Nav.picker = listOf(item.uri)
            close()
        })
        if (track) {
            add(Choice(if (saved == null) R.drawable.ic_download else R.drawable.ic_delete, downloadLabel) {
                if (saved == null) Downloads.add(listOf(item)) else Downloads.remove(item.uri)
                close()
            })
        }
        val playlist = menu.playlist
        val uid = item.uid
        if (playlist != null && uid != null) {
            add(Choice(R.drawable.ic_delete, removeLabel) {
                change("removeFromPlaylist", params("playlist" to playlist, "uid" to uid), *playlistChanged)
                close()
            })
            listOf(Triple(menu.above, false, R.drawable.ic_up), Triple(menu.below, true, R.drawable.ic_move_down))
                .forEach { (other, after, icon) ->
                    if (other != null) {
                        add(Choice(icon, if (after) downLabel else upLabel) {
                            change(
                                "moveInPlaylist",
                                params("playlist" to playlist, "uid" to uid, "other" to other, "after" to after),
                                "open",
                            )
                            close()
                        })
                    }
                }
        }
        if (menu.queued) {
            add(Choice(R.drawable.ic_next, nextLabel) {
                Spotify.send("playNext", params("uri" to item.uri, "uid" to item.uid))
                close()
            })
            add(Choice(R.drawable.ic_delete, unqueueLabel) {
                Spotify.send("unqueue", params("uri" to item.uri, "uid" to item.uid))
                close()
            })
        } else {
            add(Choice(R.drawable.ic_add_queue, queueLabel) {
                Spotify.send("enqueue", params("uri" to item.uri))
                close()
            })
        }
        item.albumUri?.let { album -> add(Choice(R.drawable.ic_album, albumLabel) { Nav.open(album) }) }
        item.artists.forEachIndexed { index, artist ->
            add(Choice(R.drawable.ic_person, artistLabels[index]) { Nav.open(artist.uri) })
        }
        if (item.type == "episode") add(Choice(R.drawable.ic_podcast, episodeLabel) { Nav.open(item.uri) })
        if (track) {
            add(Choice(R.drawable.ic_radio, radioLabel) {
                startRadio(item.uri)
                close()
            })
            add(Choice(R.drawable.ic_info, creditsLabel) {
                Nav.credits = item
                close()
            })
        }
        add(Choice(R.drawable.ic_share, shareLabel) {
            share(context, item.uri)
            close()
        })
        if (track) {
            add(Choice(R.drawable.ic_block, blockLabel) {
                Spotify.setBlocked(item.uri, !songBlocked)
                close()
            })
            item.artists.forEachIndexed { index, artist ->
                add(Choice(R.drawable.ic_block, blockArtistLabels[index]) {
                    Spotify.setBlocked(artist.uri, artist.uri !in Spotify.blocked) { invalidate("library", "open") }
                    close()
                })
            }
        }
    }
    ChoiceSheet(::close, { SheetHeader(item.image, item.title, item.subtitle) }, choices)
}

@Composable
fun CollectionSheet() {
    val target = Nav.collection ?: return
    val context = LocalContext.current
    fun close() {
        Nav.collection = null
    }
    val playlist = target.type == "playlist"
    val artist = target.type == "artist"
    val owned = playlist && target.owned
    val loaded = if (owned) load("playlistState", params("uri" to target.uri, "name" to target.title)) else null
    val state = loaded?.value
    val pending = loaded?.takeIf { state == null }
    val isPrivate = state?.optBoolean("private")
    val isPublished = state?.optBoolean("published") == true
    val pinned = target.pinned ?: state?.takeUnless { it.isNull("pinned") }?.optBoolean("pinned")
    val saveLabel = stringResource(
        when {
            artist -> if (target.saved) R.string.unfollow else R.string.follow
            else -> if (target.saved) R.string.remove_like else R.string.like
        },
    )
    val pinLabel = stringResource(if (pinned == true) R.string.unpin else R.string.pin)
    val editLabel = stringResource(R.string.edit_details)
    val deleteLabel = stringResource(R.string.delete_playlist)
    val addAllLabel = stringResource(R.string.add_to_playlist)
    val radioLabel = stringResource(R.string.start_radio)
    val shareLabel = stringResource(R.string.share)
    val makePublicLabel = stringResource(R.string.make_public)
    val makePrivateLabel = stringResource(R.string.make_private)
    val addToProfileLabel = stringResource(R.string.add_to_profile)
    val removeFromProfileLabel = stringResource(R.string.remove_from_profile)
    var confirm by remember(target) { mutableStateOf(false) }
    val downloadLabel = stringResource(R.string.download)
    val artistBlocked = target.uri in Spotify.blocked
    val blockLabel = stringResource(if (artistBlocked) R.string.unblock_artist else R.string.block_artist, target.title)

    val choices = buildList {
        if (!target.owned && target.type != "collection" && target.type != "folder") {
            add(Choice(if (target.saved) R.drawable.ic_heart_filled else R.drawable.ic_heart, saveLabel) {
                Spotify.setLiked(target.uri, !target.saved) { invalidate("library", "open") }
                close()
            })
        }
        if (pinned != null && target.type != "collection") {
            add(Choice(R.drawable.ic_pin, pinLabel) {
                change("pin", params("uri" to target.uri, "on" to (pinned != true)), "library", "playlistState")
                close()
            })
        }
        if (owned) {
            add(Choice(R.drawable.ic_edit, editLabel) {
                if (target.description.isNotEmpty()) {
                    Nav.editor = Editor(target.uri, target.title, target.description)
                } else {
                    Spotify.launch {
                        val details = call("playlistDescription", params("uri" to target.uri))
                        Nav.editor = Editor(target.uri, target.title, details.optString("description"))
                    }
                }
                close()
            })
        }
        if (owned && isPrivate != null) {
            val visibilityIcon = if (isPrivate) R.drawable.ic_visibility else R.drawable.ic_lock
            val visibilityLabel = if (isPrivate) makePublicLabel else makePrivateLabel
            add(Choice(visibilityIcon, visibilityLabel) {
                change("setPrivate", params("uri" to target.uri, "on" to !isPrivate), "playlistState", "open", "library")
                close()
            })
            if (!isPrivate || isPublished) {
                add(Choice(R.drawable.ic_person, if (isPublished) removeFromProfileLabel else addToProfileLabel) {
                    change("setPublished", params("uri" to target.uri, "on" to !isPublished), "playlistState", "open", "library")
                    close()
                })
            }
        }
        if (owned) {
            add(Choice(R.drawable.ic_delete, deleteLabel) { confirm = true })
        }
        if (target.type == "playlist" || target.type == "album" || target.type == "collection") {
            add(Choice(R.drawable.ic_download, downloadLabel) {
                downloadAll(target.uri)
                close()
            })
        }
        if (target.tracks.isNotEmpty() && target.type == "album") {
            add(Choice(R.drawable.ic_playlist_add, addAllLabel) {
                Nav.picker = target.tracks
                close()
            })
        }
        if (playlist || artist || target.type == "album") {
            add(Choice(R.drawable.ic_radio, radioLabel) {
                startRadio(target.uri)
                close()
            })
        }
        if (target.type != "collection" && target.type != "folder") {
            add(Choice(R.drawable.ic_share, shareLabel) {
                share(context, target.uri)
                close()
            })
        }
        if (artist) {
            add(Choice(R.drawable.ic_block, blockLabel) {
                Spotify.setBlocked(target.uri, !artistBlocked) { invalidate("library", "open") }
                close()
            })
        }
    }
    ChoiceSheet(::close, { SheetHeader(target.image, target.title, "", target.type == "collection") }, choices, pending)

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.delete_playlist)) },
            text = { Text(stringResource(R.string.delete_playlist_question, target.title)) },
            confirmButton = {
                TextButton(onClick = {
                    change("deletePlaylist", params("uri" to target.uri), "library", "editablePlaylists", "home") {
                        if (Nav.stack.lastOrNull() == Route.Page(target.uri)) Nav.back()
                    }
                    confirm = false
                    close()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsSheet() {
    val item = Nav.credits ?: return
    val loaded = load("credits", params("uri" to item.uri))
    ModalBottomSheet(onDismissRequest = { Nav.credits = null }) {
        SheetHeader(item.image, item.title, item.subtitle)
        val value = loaded.value
        if (value == null) {
            Column(Modifier.height(320.dp)) { Loading(loaded.error, loaded.retry) }
        } else {
            val people = remember(value) { value.optJSONArray("people").objects() }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(people) { person ->
                    val uri = person.optString("uri")
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = uri.startsWith("spotify:artist:")) { Nav.open(uri) }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                    ) {
                        Text(person.optString("name"), style = MaterialTheme.typography.titleMedium)
                        Text(person.optString("role"), color = MaterialTheme.muted)
                    }
                }
            }
        }
    }
}

private fun deviceIcon(kind: String) = when (kind) {
    "computer" -> R.drawable.ic_computer
    "smartphone" -> R.drawable.ic_phone
    "speaker" -> R.drawable.ic_speaker
    "tv" -> R.drawable.ic_tv
    else -> R.drawable.ic_devices
}

@Composable
private fun Volume(device: Device) {
    var level by remember(device.id, device.volume) { mutableFloatStateOf(device.volume) }
    Row(Modifier.padding(horizontal = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_volume), stringResource(R.string.volume))
        Slider(
            value = level,
            onValueChange = { level = it },
            onValueChangeFinished = { Spotify.send("volume", params("device" to device.id, "level" to level.toDouble())) },
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSheet() {
    if (!Nav.devices) return
    val devices = Spotify.player?.devices.orEmpty()
    ModalBottomSheet(onDismissRequest = { Nav.devices = false }) {
        Text(
            stringResource(R.string.devices),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 24.dp, bottom = 16.dp),
        )
        devices.forEachIndexed { index, device ->
            val name = if (device.here) stringResource(R.string.this_phone) else device.name
            val label = if (device.active) stringResource(R.string.playing_on, name) else name
            SheetAction(deviceIcon(device.kind), label, index, devices.size) {
                if (!device.active) Spotify.send("transfer", params("device" to device.id))
            }
            if (device.active && device.adjustable && !device.here) Volume(device)
        }
        Spacer(Modifier.height(24.dp).navigationBarsPadding())
    }
}

@Composable
fun SleepSheet() {
    if (!Nav.sleep) return
    val minutes = listOf(5, 15, 30, 45, 60)
    val labels = minutes.map { pluralStringResource(R.plurals.minutes, it, it) }
    val off = stringResource(R.string.turn_off_timer)
    fun close() {
        Nav.sleep = false
    }
    val choices = buildList {
        minutes.forEachIndexed { index, value ->
            add(Choice(R.drawable.ic_sleep, labels[index]) {
                SleepTimer.start(value)
                close()
            })
        }
        if (SleepTimer.until != null) {
            add(Choice(R.drawable.ic_close, off) {
                SleepTimer.cancel()
                close()
            })
        }
    }
    ChoiceSheet(
        ::close,
        {
            Text(
                stringResource(R.string.sleep_timer),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, bottom = 16.dp),
            )
        },
        choices,
    )
}

@Composable
fun Sheets() {
    TrackSheet()
    CollectionSheet()
    PlaylistPicker()
    PlaylistEditor()
    CreditsSheet()
    DevicesSheet()
    SleepSheet()
}
