package me.kotwicha.nspotify.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.model.Player

@Composable
fun position(player: Player): Long {
    var now by remember(player) { mutableLongStateOf(player.positionNow()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(player, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            now = player.positionNow()
            while (player.playing) {
                delay(250)
                now = player.positionNow()
            }
        }
    }
    return now
}
