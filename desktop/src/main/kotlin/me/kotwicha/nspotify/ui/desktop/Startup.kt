package me.kotwicha.nspotify.ui.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.host.Stage
import me.kotwicha.nspotify.host.Startup
import me.kotwicha.nspotify.platform.Browser
import me.kotwicha.nspotify.ui.component.EmptyState
import me.kotwicha.nspotify.ui.theme.muted

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StartupScreen() {
    val failure = Startup.failure
    if (failure != null) {
        EmptyState(R.drawable.ic_error, failure, action = stringResource(R.string.try_again), onAction = Browser::retry)
        return
    }
    val stage = if (Spotify.ready) Stage.Account else Startup.stage
    val target = stage.start + (stage.end - stage.start) * Startup.fraction
    val progress by animateFloatAsState(target)
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        LoadingIndicator(Modifier.size(72.dp))
        LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.widthIn(max = 320.dp))
        Text(stringResource(stage.label), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.muted)
    }
}
