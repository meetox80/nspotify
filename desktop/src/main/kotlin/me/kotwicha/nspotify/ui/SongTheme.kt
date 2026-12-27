package me.kotwicha.nspotify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.materialkolor.PaletteStyle
import com.materialkolor.ktx.themeColorOrNull
import com.materialkolor.rememberDynamicColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SongTheme(url: String?, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var seed by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(url) {
        if (url == null) {
            seed = null
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context).data(url).size(128).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@LaunchedEffect
        seed = withContext(Dispatchers.Default) { result.image.toBitmap().asImageBitmap().themeColorOrNull() }
    }
    val fallback = MaterialTheme.colorScheme
    val animated by animateColorAsState(seed ?: fallback.primary, spring(stiffness = 200f), label = "seed")
    val song = rememberDynamicColorScheme(seedColor = animated, isDark = isSystemInDarkTheme(), style = PaletteStyle.TonalSpot)
    val colors = if (seed == null) fallback else song
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
    }
}
