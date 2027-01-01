package me.kotwicha.nspotify.ui.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

@Composable
fun PlayingBars(playing: Boolean, color: Color, modifier: Modifier) {
    val bars = if (playing) {
        val transition = rememberInfiniteTransition(label = "equalizer")
        listOf(420, 560, 360).map { duration ->
            transition.animateFloat(
                0.25f,
                1f,
                infiniteRepeatable(tween(duration), RepeatMode.Reverse),
                label = "bar",
            )
        }
    } else {
        null
    }
    Canvas(modifier) {
        val width = size.width / 5
        repeat(3) { index ->
            val height = size.height * (bars?.get(index)?.value ?: 0.3f)
            drawRoundRect(
                color,
                topLeft = Offset(index * width * 2, size.height - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2),
            )
        }
    }
}
