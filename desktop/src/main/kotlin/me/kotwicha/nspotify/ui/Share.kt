package me.kotwicha.nspotify.ui

import coil3.PlatformContext
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.Resources
import me.kotwicha.nspotify.Spotify

fun share(context: PlatformContext, uri: String) {
    val parts = uri.split(":")
    val link = "https://open.spotify.com/${parts[parts.size - 2]}/${parts.last()}"
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(link), null)
    Nav.menu = null
    Nav.collection = null
    Spotify.error = Resources.strings.getValue(R.string.link_copied)
}
