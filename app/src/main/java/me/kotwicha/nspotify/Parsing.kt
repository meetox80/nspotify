package me.kotwicha.nspotify

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

fun parseItems(array: JSONArray?): List<Item> = array.objects().map(::parseItem)

fun parseSections(array: JSONArray?): List<Section> =
    array.objects().map { Section(it.optString("title"), parseItems(it.optJSONArray("items"))) }

fun parseItem(json: JSONObject) = Item(
    type = json.optString("type"),
    uri = json.getString("uri"),
    uid = json.text("uid"),
    title = json.optString("title"),
    subtitle = json.optString("subtitle"),
    image = json.text("image"),
    duration = json.optLong("duration"),
    albumUri = json.text("albumUri"),
    artists = json.optJSONArray("artists").objects().map { Ref(it.optString("uri"), it.optString("name")) },
    liked = json.optBoolean("liked"),
    mix = json.optBoolean("mix"),
    pinned = json.optBoolean("pinned"),
    added = json.optBoolean("added"),
    owned = json.optBoolean("owned"),
    plays = json.optLong("plays"),
    explicit = json.optBoolean("explicit"),
)

fun parsePlayer(json: JSONObject) = Player(
    track = json.optJSONObject("track")?.let(::parseItem),
    playing = json.optBoolean("playing"),
    position = json.optLong("position"),
    duration = json.optLong("duration"),
    shuffle = json.optBoolean("shuffle"),
    repeat = json.optString("repeat", "off"),
    context = json.text("context"),
    queue = parseItems(json.optJSONArray("queue")),
    device = json.text("device"),
    local = json.optBoolean("local", true),
    devices = json.optJSONArray("devices").objects().map {
        Device(
            it.getString("id"),
            it.optString("name"),
            it.optString("kind"),
            it.optBoolean("active"),
            it.optBoolean("here"),
            it.optDouble("volume", 0.0).toFloat(),
            it.optBoolean("adjustable"),
        )
    },
    receivedAt = SystemClock.elapsedRealtime(),
)

fun parseForm(json: JSONObject) = Form(
    title = json.optString("title"),
    text = json.optJSONArray("text").strings(),
    errors = json.optJSONArray("errors").strings(),
    fields = json.optJSONArray("fields").objects().map {
        Field(it.getString("id"), it.getString("type"), it.optString("label"), it.optBoolean("checked"), it.optInt("length"))
    },
    actions = json.optJSONArray("buttons").objects().map {
        Action(it.getString("id"), it.optString("label"), it.optBoolean("primary"), it.optBoolean("minor"))
    },
    captcha = json.optBoolean("captcha"),
)

fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }

fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }
