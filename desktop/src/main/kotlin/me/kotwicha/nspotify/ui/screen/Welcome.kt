package me.kotwicha.nspotify.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.model.Action
import me.kotwicha.nspotify.model.Field
import me.kotwicha.nspotify.model.FieldType
import me.kotwicha.nspotify.model.Form
import me.kotwicha.nspotify.ui.component.params
import me.kotwicha.nspotify.ui.theme.muted
import org.json.JSONObject

private const val PROVIDER = "Continue with "

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Brand(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.background(colors.surfaceContainer).padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(200.dp).clip(MaterialShapes.Cookie12Sided.toShape()).background(colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(200.dp), tint = colors.onPrimary)
        }
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 32.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Welcome(form: Form) {
    val values = remember(form.fields.map { it.id }) { mutableStateMapOf<String, String>() }
    var busy by remember(form) { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) {
            delay(8000)
            busy = false
        }
    }
    fun submit(action: Action) {
        val filled = JSONObject()
        form.fields.forEach { field ->
            if (field.type != FieldType.Checkbox) values[field.id]?.let { filled.put(field.id, it) }
        }
        busy = action.primary
        Spotify.send("form", params("values" to filled, "click" to action.id))
    }
    val colors = MaterialTheme.colorScheme
    val providers = form.actions.filter { it.label.startsWith(PROVIDER) }
    val primary = form.actions.filter { it.primary && it !in providers }
    val minor = form.actions.filter { it.minor }
    val others = form.actions.filter { it !in providers && it !in primary && it !in minor }
    val (legal, notes) = form.text.partition { "reCAPTCHA" in it }

    Row(Modifier.fillMaxSize().background(colors.surface)) {
        Brand(Modifier.weight(1f).fillMaxHeight())
        Box(Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp)) {
                Text(
                    form.title.ifEmpty { stringResource(R.string.sign_in) },
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.padding(bottom = 24.dp),
                )
                notes.forEach { Text(it, color = MaterialTheme.muted, modifier = Modifier.padding(bottom = 16.dp)) }
                form.errors.forEach { message ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = colors.errorContainer,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    ) {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(R.drawable.ic_error), null, tint = colors.onErrorContainer)
                            Text(message, color = colors.onErrorContainer)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    form.fields.forEach { field ->
                        when (field.type) {
                            FieldType.Checkbox -> Row(
                                Modifier.fillMaxWidth().clickable {
                                    Spotify.send("form", params("values" to JSONObject().put(field.id, !field.checked), "click" to null))
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(field.checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                                Text(field.label)
                            }
                            FieldType.Code -> Code(values[field.id].orEmpty(), field.length) { entered ->
                                val complete = entered.length == field.length && values[field.id] != entered
                                values[field.id] = entered
                                if (complete) primary.firstOrNull()?.let(::submit)
                            }
                            else -> Input(field, values[field.id].orEmpty(), { values[field.id] = it }) {
                                primary.firstOrNull()?.let(::submit)
                            }
                        }
                    }
                    primary.forEach { action ->
                        Button(
                            onClick = { submit(action) },
                            enabled = !busy,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            if (busy) LoadingIndicator(Modifier.size(32.dp)) else Text(action.label, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                if (providers.isNotEmpty()) {
                    Row(
                        Modifier.padding(vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HorizontalDivider(Modifier.weight(1f))
                        Text(stringResource(R.string.sign_in_with), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.muted)
                        HorizontalDivider(Modifier.weight(1f))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        providers.forEach { action ->
                            OutlinedButton(
                                onClick = { submit(action) },
                                shapes = ButtonDefaults.shapes(),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Text(action.label)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                others.forEach { action ->
                    TextButton(onClick = { submit(action) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(action.label, textAlign = TextAlign.Center)
                    }
                }
                legal.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                    )
                }
                Row(Modifier.align(Alignment.CenterHorizontally)) {
                    minor.forEach { action ->
                        TextButton(onClick = { submit(action) }) { Text(action.label, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Code(value: String, length: Int, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(length)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(length) { index ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (index < value.length) colors.secondaryContainer else colors.surfaceContainerHighest,
                        border = if (index == value.length) BorderStroke(2.dp, colors.primary) else null,
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(value.getOrNull(index)?.toString().orEmpty(), style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun Input(field: Field, value: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    val secret = field.type == FieldType.Password
    var revealed by remember { mutableStateOf(false) }
    val keyboard = when (field.type) {
        FieldType.Password -> KeyboardType.Password
        FieldType.Number -> KeyboardType.Number
        FieldType.Phone -> KeyboardType.Phone
        else -> KeyboardType.Email
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(field.label) },
        singleLine = true,
        trailingIcon = if (secret) {
            {
                IconButton(onClick = { revealed = !revealed }) {
                    Icon(
                        painterResource(if (revealed) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                        stringResource(if (revealed) R.string.hide_password else R.string.show_password),
                    )
                }
            }
        } else {
            null
        },
        visualTransformation = if (secret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Go, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onGo = { onDone() }),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
            val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
            if (enter && event.type == KeyEventType.KeyDown) onDone()
            enter
        },
    )
}
