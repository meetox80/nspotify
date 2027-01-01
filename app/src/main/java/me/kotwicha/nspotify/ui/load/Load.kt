package me.kotwicha.nspotify.ui.load

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.bridge.SpotifyError
import me.kotwicha.nspotify.bridge.parseItems
import me.kotwicha.nspotify.model.Item
import org.json.JSONObject

private val cache = mutableMapOf<String, JSONObject>()
private var revision by mutableIntStateOf(0)

fun invalidate(vararg methods: String) {
    cache.keys.removeAll { key -> methods.any { key.startsWith("$it{") } }
    revision++
}

fun clearCache() = cache.clear()

class Loaded(val value: JSONObject?, val error: String?, val retry: () -> Unit)

@Composable
fun load(method: String, parameters: JSONObject = JSONObject()): Loaded {
    val key = method + parameters.toString()
    var value by remember(key) { mutableStateOf(cache[key]) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key, attempt, revision) {
        error = null
        cache[key]?.let {
            value = it
            return@LaunchedEffect
        }
        try {
            val result = Spotify.call(method, parameters)
            cache[key] = result
            value = result
        } catch (failure: SpotifyError) {
            error = failure.message
        }
    }
    return Loaded(value, error) { attempt++ }
}

@Composable
fun rememberItems(loads: List<Loaded>, name: String = "items"): List<Item> {
    val values = loads.map { it.value }
    return remember(values) { values.flatMap { parseItems(it?.optJSONArray(name)) } }
}
