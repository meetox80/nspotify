package android.graphics

import java.io.File

object Color {
    fun parseColor(value: String): Int {
        val digits = value.removePrefix("#")
        val parsed = digits.toLong(16)
        return (if (digits.length == 6) parsed or 0xFF000000L else parsed).toInt()
    }
}

class Bitmap(val file: File)

object BitmapFactory {
    fun decodeFile(path: String): Bitmap = Bitmap(File(path))
}
