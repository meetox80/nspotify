package me.kotwicha.nspotify.ui.menu

import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.parseItems
import me.kotwicha.nspotify.bridge.text
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.invalidate
import me.kotwicha.nspotify.ui.navigation.Nav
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
