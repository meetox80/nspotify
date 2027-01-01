package me.kotwicha.nspotify.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.ui.component.Art
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.SheetAction
import me.kotwicha.nspotify.ui.load.Loaded
import me.kotwicha.nspotify.ui.theme.muted

class Choice(val icon: Int, val label: String, val action: () -> Unit)

@Composable
internal fun SheetHeader(image: String?, title: String, subtitle: String, liked: Boolean = false) {
    Row(
        Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Art(image, Modifier.size(64.dp), liked = liked)
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(subtitle, color = MaterialTheme.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChoiceSheet(onDismiss: () -> Unit, header: @Composable () -> Unit, choices: List<Choice>, pending: Loaded? = null) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        header()
        if (pending != null) {
            Column(Modifier.height(320.dp)) { Loading(pending.error, pending.retry) }
        } else {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEachIndexed { index, choice ->
                    SheetAction(choice.icon, choice.label, index, choices.size, choice.action)
                }
                Spacer(Modifier.height(24.dp).navigationBarsPadding())
            }
        }
    }
}
