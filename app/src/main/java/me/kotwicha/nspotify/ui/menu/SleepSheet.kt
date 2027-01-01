package me.kotwicha.nspotify.ui.menu

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.playback.SleepTimer
import me.kotwicha.nspotify.ui.navigation.Nav

@Composable
fun SleepSheet() {
    if (!Nav.sleep) return
    val minutes = listOf(5, 15, 30, 45, 60)
    val labels = minutes.map { pluralStringResource(R.plurals.minutes, it, it) }
    val off = stringResource(R.string.turn_off_timer)
    fun close() {
        Nav.sleep = false
    }
    val choices = buildList {
        minutes.forEachIndexed { index, value ->
            add(Choice(R.drawable.ic_sleep, labels[index]) {
                SleepTimer.start(value)
                close()
            })
        }
        if (SleepTimer.until != null) {
            add(Choice(R.drawable.ic_close, off) {
                SleepTimer.cancel()
                close()
            })
        }
    }
    ChoiceSheet(
        ::close,
        {
            Text(
                stringResource(R.string.sleep_timer),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, bottom = 16.dp),
            )
        },
        choices,
    )
}
