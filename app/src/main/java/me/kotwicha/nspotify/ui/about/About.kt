package me.kotwicha.nspotify.ui.about

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.BuildConfig
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.ui.component.SheetAction
import me.kotwicha.nspotify.ui.theme.muted

private const val UBLOCK_SOURCE = "https://github.com/gorhill/uBlock"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun About(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val links = LocalUriHandler.current
    val angle by rememberInfiniteTransition(label = "about").animateFloat(
        0f,
        360f,
        infiniteRepeatable(tween(24000, easing = LinearEasing)),
        label = "spin",
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(168.dp)
                        .graphicsLayer { rotationZ = angle }
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(colorResource(R.color.icon_background)),
                )
                Icon(
                    painterResource(R.drawable.ic_launcher_foreground),
                    null,
                    Modifier.requiredSize(216.dp),
                    tint = Color.Unspecified,
                )
            }
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
            Row(
                Modifier.padding(top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(stringResource(R.string.version, BuildConfig.VERSION_NAME), stringResource(R.string.made_by)).forEach {
                    Surface(shape = MaterialTheme.shapes.large, color = colors.secondaryContainer) {
                        Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
            SheetAction(R.drawable.ic_shield, stringResource(R.string.ublock_credit), 0, 1) {
                links.openUri(UBLOCK_SOURCE)
            }
        }
    }
}
