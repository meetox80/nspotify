package me.kotwicha.nspotify.ui.menu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.kotwicha.nspotify.bridge.objects
import me.kotwicha.nspotify.ui.component.Loading
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.load.load
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.theme.muted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsSheet() {
    val item = Nav.credits ?: return
    val loaded = load("credits", params("uri" to item.uri))
    ModalBottomSheet(onDismissRequest = { Nav.credits = null }) {
        SheetHeader(item.image, item.title, item.subtitle)
        val value = loaded.value
        if (value == null) {
            Column(Modifier.height(320.dp)) { Loading(loaded.error, loaded.retry) }
        } else {
            val people = remember(value) { value.optJSONArray("people").objects() }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(people) { person ->
                    val uri = person.optString("uri")
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = uri.startsWith("spotify:artist:")) { Nav.open(uri) }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                    ) {
                        Text(person.optString("name"), style = MaterialTheme.typography.titleMedium)
                        Text(person.optString("role"), color = MaterialTheme.muted)
                    }
                }
            }
        }
    }
}
