package me.kotwicha.nspotify.ui.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.objects
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.model.Player
import me.kotwicha.nspotify.model.Ref
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.invalidate
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.screen.Panel
import me.kotwicha.nspotify.ui.screen.Side
import me.kotwicha.nspotify.ui.screen.position
import me.kotwicha.nspotify.ui.theme.muted

private val BREAKS = Regex("\\s*\\n\\s*")

@Composable
fun ArtistCard(artist: Ref) {
    val page = load("open", params("uri" to artist.uri, "offset" to 0)).value ?: return
    val colors = MaterialTheme.colorScheme
    val saved = Spotify.isLiked(artist.uri, page.optBoolean("saved"))
    var expanded by remember(artist.uri) { mutableStateOf(false) }
    Card(
        onClick = { Nav.open(artist.uri) },
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHighest),
        modifier = Modifier.fillMaxWidth(),
    ) {
        (page.text("full") ?: page.text("image"))?.let {
            AsyncImage(it, null, Modifier.fillMaxWidth().aspectRatio(1.3f), contentScale = ContentScale.Crop)
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.about_artist), style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(page.optString("title"), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(page.optString("subtitle"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.muted)
                    if (page.optBoolean("verified")) {
                        Text(stringResource(R.string.verified_artist), style = MaterialTheme.typography.bodySmall, color = colors.primary)
                    }
                }
                val toggle = { Spotify.setLiked(artist.uri, !saved) { invalidate("library", "open") } }
                if (saved) {
                    OutlinedButton(onClick = toggle) { Text(stringResource(R.string.following)) }
                } else {
                    FilledTonalButton(onClick = toggle) { Text(stringResource(R.string.follow)) }
                }
            }
            page.text("biography")?.let { biography ->
                Text(
                    biography.replace(BREAKS, " "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.muted,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                )
            }
        }
    }
}

@Composable
fun LyricsPreview(player: Player) {
    val track = player.track ?: return
    val value = load("lyrics", params("uri" to track.uri)).value ?: return
    val lines = remember(value) { value.optJSONArray("lines").objects() }
    if (lines.isEmpty()) return
    val synced = value.optBoolean("synced")
    val now = position(player)
    val current = if (synced) lines.indexOfLast { it.optLong("time") <= now }.coerceAtLeast(0) else 0
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = { Panel.side = Side.Lyrics },
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = colors.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.lyrics), style = MaterialTheme.typography.labelLarge)
            lines.drop(current).take(3).forEachIndexed { index, line ->
                Text(
                    line.optString("words"),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onPrimaryContainer.copy(alpha = if (index == 0 || !synced) 1f else 0.5f),
                )
            }
        }
    }
}
