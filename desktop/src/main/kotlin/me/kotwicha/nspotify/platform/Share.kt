package me.kotwicha.nspotify.platform

import coil3.PlatformContext
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.Resources
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.ui.navigation.Nav
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

fun share(context: PlatformContext, uri: String) {
    val parts = uri.split(":")
    val link = "https://open.spotify.com/${parts[parts.size - 2]}/${parts.last()}"
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(link), null)
    Nav.menu = null
    Nav.collection = null
    Spotify.error = Resources.strings.getValue(R.string.link_copied)
}
