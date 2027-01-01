package androidx.compose.material3

import androidx.compose.ui.graphics.Color
import coil3.PlatformContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import me.kotwicha.nspotify.host.Desktop

private fun scheme(dark: Boolean): ColorScheme =
    dynamicColorScheme(seedColor = Color(Desktop.accent), isDark = dark, style = PaletteStyle.TonalSpot)

fun dynamicDarkColorScheme(context: PlatformContext): ColorScheme = scheme(true)

fun dynamicLightColorScheme(context: PlatformContext): ColorScheme = scheme(false)
