package me.kotwicha.nspotify.ui.component

import org.json.JSONObject

fun params(vararg pairs: Pair<String, Any?>): JSONObject =
    JSONObject().also { json -> pairs.forEach { (name, value) -> json.put(name, value ?: JSONObject.NULL) } }
