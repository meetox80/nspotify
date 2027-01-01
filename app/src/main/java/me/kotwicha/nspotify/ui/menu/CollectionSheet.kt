package me.kotwicha.nspotify.ui.menu

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.platform.share
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.invalidate
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Editor
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.navigation.Route

@Composable
fun CollectionSheet() {
    val target = Nav.collection ?: return
    val context = LocalContext.current
    fun close() {
        Nav.collection = null
    }
    val playlist = target.type == ItemType.Playlist
    val artist = target.type == ItemType.Artist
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
        if (!target.owned && target.type != ItemType.Collection && target.type != ItemType.Folder) {
            add(Choice(if (target.saved) R.drawable.ic_heart_filled else R.drawable.ic_heart, saveLabel) {
                Spotify.setLiked(target.uri, !target.saved) { invalidate("library", "open") }
                close()
            })
        }
        if (pinned != null && target.type != ItemType.Collection) {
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
        if (target.type == ItemType.Playlist || target.type == ItemType.Album || target.type == ItemType.Collection) {
            add(Choice(R.drawable.ic_download, downloadLabel) {
                downloadAll(target.uri)
                close()
            })
        }
        if (target.tracks.isNotEmpty() && target.type == ItemType.Album) {
            add(Choice(R.drawable.ic_playlist_add, addAllLabel) {
                Nav.picker = target.tracks
                close()
            })
        }
        if (playlist || artist || target.type == ItemType.Album) {
            add(Choice(R.drawable.ic_radio, radioLabel) {
                startRadio(target.uri)
                close()
            })
        }
        if (target.type != ItemType.Collection && target.type != ItemType.Folder) {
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
    ChoiceSheet(::close, { SheetHeader(target.image, target.title, "", target.type == ItemType.Collection) }, choices, pending)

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
