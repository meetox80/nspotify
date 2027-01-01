package me.kotwicha.nspotify.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.engine.Firefox

enum class Stage(val label: Int, val start: Float, val end: Float) {
    Checking(R.string.startup_checking, 0.02f, 0.02f),
    Downloading(R.string.startup_downloading, 0.05f, 0.45f),
    Firefox(R.string.startup_firefox, 0.5f, 0.5f),
    Extensions(R.string.startup_extensions, 0.65f, 0.65f),
    Spotify(R.string.startup_spotify, 0.75f, 0.75f),
    Account(R.string.startup_account, 0.9f, 0.9f),
}

object Startup {
    var stage by mutableStateOf(Stage.Checking)
    var fraction by mutableFloatStateOf(0f)
    var failure by mutableStateOf<String?>(null)
}
