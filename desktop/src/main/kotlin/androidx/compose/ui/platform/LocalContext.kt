package androidx.compose.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf
import coil3.PlatformContext

val LocalContext = staticCompositionLocalOf { PlatformContext.INSTANCE }
