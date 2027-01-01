package me.kotwicha.nspotify.lyrics

import me.kotwicha.nspotify.bridge.objects
import org.json.JSONObject

data class LyricLine(val time: Long, val words: String)

fun parseLyricLines(json: JSONObject): List<LyricLine> {
    if (!json.optBoolean("synced")) return emptyList()
    return json.optJSONArray("lines").objects().map { LyricLine(it.getLong("time"), it.optString("words")) }
}
