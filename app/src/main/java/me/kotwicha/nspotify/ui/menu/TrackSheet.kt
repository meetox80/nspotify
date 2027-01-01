package me.kotwicha.nspotify.ui.menu

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.platform.share
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.invalidate
import me.kotwicha.nspotify.ui.navigation.Nav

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
    val track = item.type == ItemType.Track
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
        if (item.type == ItemType.Episode) add(Choice(R.drawable.ic_podcast, episodeLabel) { Nav.open(item.uri) })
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
