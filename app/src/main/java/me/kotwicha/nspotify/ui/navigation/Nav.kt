package me.kotwicha.nspotify.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType

enum class Tab { Home, Search, Library }

sealed interface Route {
    data class Page(val uri: String) : Route
    data class Folder(val uri: String) : Route
    data class Category(val uri: String) : Route
    data class Discography(val uri: String) : Route
    data class People(val uri: String, val kind: String) : Route
    data object Releases : Route
    data object Downloads : Route
}

private fun routeTo(uri: String): Route = when {
    uri.startsWith("spotify:page:") -> Route.Category(uri)
    ":folder:" in uri -> Route.Folder(uri)
    else -> Route.Page(uri)
}

data class Menu(
    val item: Item,
    val playlist: String? = null,
    val above: String? = null,
    val below: String? = null,
    val queued: Boolean = false,
)

data class CollectionTarget(
    val uri: String,
    val type: ItemType,
    val title: String,
    val image: String?,
    val saved: Boolean,
    val pinned: Boolean? = null,
    val owned: Boolean = false,
    val description: String = "",
    val tracks: List<String> = emptyList(),
)

data class Editor(val uri: String? = null, val name: String = "", val description: String = "", val tracks: List<String> = emptyList())

object Nav {
    var tab by mutableStateOf(Tab.Home)
        private set
    val stack = mutableStateListOf<Route>()
    var nowPlaying by mutableStateOf(false)
    var queue by mutableStateOf(false)
    var equalizer by mutableStateOf(false)
    var menu by mutableStateOf<Menu?>(null)
    var collection by mutableStateOf<CollectionTarget?>(null)
    var picker by mutableStateOf<List<String>?>(null)
    var editor by mutableStateOf<Editor?>(null)
    var credits by mutableStateOf<Item?>(null)
    var lyrics by mutableStateOf(false)
    var devices by mutableStateOf(false)
    var sleep by mutableStateOf(false)
    var picture by mutableStateOf<String?>(null)

    fun select(next: Tab) {
        stack.clear()
        tab = next
    }

    fun show(route: Route) {
        close()
        if (stack.lastOrNull() != route) stack.add(route)
    }

    fun open(uri: String) = show(routeTo(uri))

    fun open(item: Item) = open(item.uri)

    private var running = false
    private var pending: String? = null

    fun link(uri: String) {
        if (running) open(uri) else pending = uri
    }

    fun ready() {
        running = true
        pending?.let(::open)
        pending = null
    }

    private fun close() {
        nowPlaying = false
        queue = false
        equalizer = false
        menu = null
        collection = null
        picker = null
        editor = null
        credits = null
        lyrics = false
        devices = false
        sleep = false
        picture = null
    }

    fun reset() {
        stack.clear()
        tab = Tab.Home
        close()
    }

    fun back(): Boolean {
        when {
            picture != null -> picture = null
            lyrics -> lyrics = false
            queue -> queue = false
            equalizer -> equalizer = false
            nowPlaying -> nowPlaying = false
            stack.isNotEmpty() -> stack.removeAt(stack.lastIndex)
            tab != Tab.Home -> tab = Tab.Home
            else -> return false
        }
        return true
    }
}
