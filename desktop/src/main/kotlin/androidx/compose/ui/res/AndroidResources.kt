package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import me.kotwicha.nspotify.Resources
import org.jetbrains.compose.resources.decodeToImageVector

@Composable
fun stringResource(id: Int, vararg arguments: Any): String {
    val value = Resources.strings.getValue(id)
    return if (arguments.isEmpty()) value else value.format(*arguments)
}

@Composable
fun pluralStringResource(id: Int, count: Int, vararg arguments: Any): String {
    val forms = Resources.plurals.getValue(id)
    val value = forms[if (count == 1) "one" else "other"] ?: forms.getValue("other")
    return value.format(*arguments)
}

@Composable
fun colorResource(id: Int): Color = Color(Resources.colors.getValue(id))

private val colorReference = Regex("@color/(\\w+)")

private val systemColors = mapOf(
    "@android:color/white" to "#FFFFFFFF",
    "@android:color/black" to "#FF000000",
    "@android:color/transparent" to "#00000000",
)

internal fun source(path: String): ByteArray {
    val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream(path)!!.use { it.readBytes() }
    val resolved = systemColors.entries.fold(bytes.decodeToString()) { text, (name, value) -> text.replace(name, value) }
    val text = resolved.replace(colorReference) { match ->
        val id = me.kotwicha.nspotify.R.color::class.java.getField(match.groupValues[1]).getInt(null)
        "#%08X".format(Resources.colors.getValue(id))
    }
    return text.encodeToByteArray()
}

@Composable
fun painterResource(id: Int): Painter {
    val density = LocalDensity.current
    val vector = remember(id, density) { source(Resources.drawables.getValue(id)).decodeToImageVector(density) }
    return rememberVectorPainter(vector)
}
