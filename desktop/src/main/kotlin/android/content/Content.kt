package android.content

import java.io.File

class ApplicationInfo(val nativeLibraryDir: String)

class Intent(val context: Context, val target: Class<*>)

class Context(val filesDir: File, nativeLibraryDir: File) {
    val applicationContext get() = this
    val applicationInfo = ApplicationInfo(nativeLibraryDir.path)

    fun startForegroundService(intent: Intent) {
        intent.target.getDeclaredConstructor().newInstance().let { it as Runnable }.run()
    }
}
