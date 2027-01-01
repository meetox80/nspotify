package me.kotwicha.nspotify.platform

import android.content.Context
import android.content.Intent

fun share(context: Context, uri: String) {
    val parts = uri.split(":")
    val link = "https://open.spotify.com/${parts[parts.size - 2]}/${parts.last()}"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
    context.startActivity(Intent.createChooser(send, null))
}
