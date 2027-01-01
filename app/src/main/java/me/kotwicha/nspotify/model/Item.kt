package me.kotwicha.nspotify.model

enum class ItemType(val wire: String) {
    Track("track"),
    Episode("episode"),
    Album("album"),
    Artist("artist"),
    Playlist("playlist"),
    Show("show"),
    User("user"),
    Collection("collection"),
    Folder("folder"),
    Other("");

    companion object {
        private val byWire = entries.filter { it != Other }.associateBy { it.wire }

        fun of(wire: String): ItemType = byWire[wire] ?: Other
    }
}

data class Ref(val uri: String, val name: String)

data class Item(
    val type: ItemType,
    val uri: String,
    val uid: String?,
    val title: String,
    val subtitle: String,
    val image: String?,
    val duration: Long,
    val albumUri: String?,
    val artists: List<Ref>,
    val liked: Boolean,
    val mix: Boolean,
    val pinned: Boolean,
    val added: Boolean,
    val owned: Boolean,
    val plays: Long,
    val explicit: Boolean,
)

data class Section(val title: String, val items: List<Item>)
