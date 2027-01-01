package me.kotwicha.nspotify.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.materialkolor.PaletteStyle
import com.materialkolor.ktx.themeColorOrNull
import com.materialkolor.rememberDynamicColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Brand = Color(0xFF5B4BDB)
private val seeds = mutableMapOf<String, Color>()

private fun TextStyle.weight(weight: FontWeight, spacing: Float = 0f) =
    copy(fontWeight = weight, letterSpacing = spacing.sp)

private val typography = Typography().run {
    copy(
        displaySmall = displaySmall.weight(FontWeight.ExtraBold, -0.5f),
        headlineLarge = headlineLarge.weight(FontWeight.ExtraBold, -0.5f),
        headlineMedium = headlineMedium.weight(FontWeight.Bold, -0.25f),
        headlineSmall = headlineSmall.weight(FontWeight.Bold),
        titleLarge = titleLarge.weight(FontWeight.Bold),
        titleMedium = titleMedium.weight(FontWeight.SemiBold),
        titleSmall = titleSmall.weight(FontWeight.SemiBold),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Expressive(colors: ColorScheme, content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        typography = typography,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        rememberDynamicColorScheme(seedColor = Brand, isDark = dark, style = PaletteStyle.Expressive)
    }
    Expressive(colors, content)
}

@Composable
fun ArtTheme(url: String?, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var seed by remember { mutableStateOf(url?.let(seeds::get)) }
    LaunchedEffect(url) {
        if (url == null) {
            seed = null
            return@LaunchedEffect
        }
        seeds[url]?.let {
            seed = it
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context).data(url).size(128).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@LaunchedEffect
        val found = withContext(Dispatchers.Default) { result.image.toBitmap().asImageBitmap().themeColorOrNull() }
        if (found != null) seeds[url] = found
        seed = found
    }
    val color = seed
    if (color == null) {
        content()
        return
    }
    val target = rememberDynamicColorScheme(seedColor = color, isDark = isSystemInDarkTheme(), style = PaletteStyle.TonalSpot)
    Expressive(target.animated(), content)
}

fun songFade(): AnimationSpec<Color> = tween(durationMillis = 2000, easing = FastOutSlowInEasing)

@Composable
private fun Color.smooth(): Color {
    val value by animateColorAsState(this, songFade(), label = "scheme")
    return value
}

@Composable
private fun ColorScheme.animated(): ColorScheme = copy(
    primary = primary.smooth(),
    onPrimary = onPrimary.smooth(),
    primaryContainer = primaryContainer.smooth(),
    onPrimaryContainer = onPrimaryContainer.smooth(),
    secondaryContainer = secondaryContainer.smooth(),
    onSecondaryContainer = onSecondaryContainer.smooth(),
    tertiaryContainer = tertiaryContainer.smooth(),
    onTertiaryContainer = onTertiaryContainer.smooth(),
    background = background.smooth(),
    surface = surface.smooth(),
    surfaceContainerLow = surfaceContainerLow.smooth(),
    surfaceContainer = surfaceContainer.smooth(),
    surfaceContainerHigh = surfaceContainerHigh.smooth(),
    surfaceContainerHighest = surfaceContainerHighest.smooth(),
)

val MaterialTheme.muted: Color
    @Composable get() = colorScheme.onSurfaceVariant
