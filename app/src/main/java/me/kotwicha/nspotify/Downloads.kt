package me.kotwicha.nspotify

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File
import java.io.IOException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class DownloadState { Queued, Active, Done, Failed }

data class Download(
    val item: Item,
    val state: DownloadState,
    val progress: Float = 0f,
)

class DownloadListener(private val uri: String) {
    fun progress(fraction: Double) = Downloads.progress(uri, fraction.toFloat())

    fun cancelled(): Boolean = Downloads.isCancelled(uri)
}

@SuppressLint("StaticFieldLeak")
object Downloads {
    val entries = mutableStateListOf<Download>()
    private var context: Context? = null
    private val scope = MainScope()
    private val main = Handler(Looper.getMainLooper())
    private var working = false

    @Volatile
    private var cancelled: String? = null

    var service: DownloadService? = null

    private fun folder() = File(requireNotNull(context).filesDir, "downloads")

    private fun name(uri: String) = uri.substringAfterLast(':')

    fun audio(item: Item) = File(folder(), "${name(item.uri)}.m4a")

    fun cover(item: Item) = File(folder(), "${name(item.uri)}.jpg")

    fun image(item: Item): String? = cover(item).takeIf { it.isFile }?.toURI()?.toString() ?: item.image

    fun find(uri: String) = entries.firstOrNull { it.item.uri == uri }

    fun start(appContext: Context) {
        if (context != null) return
        context = appContext.applicationContext
        folder().mkdirs()
        val index = File(folder(), "index.json")
        if (index.isFile) {
            JSONArray(index.readText()).objects().forEach { json ->
                val item = parseItem(json)
                val saved = DownloadState.valueOf(json.getString("state"))
                val state = when {
                    saved == DownloadState.Done && !audio(item).isFile -> DownloadState.Queued
                    saved == DownloadState.Active -> DownloadState.Queued
                    else -> saved
                }
                entries.add(Download(item, state))
            }
        }
        resume()
    }

    fun add(items: List<Item>, image: String? = null) {
        items.filter { it.type == "track" }.forEach { item ->
            val index = entries.indexOfFirst { it.item.uri == item.uri }
            val entry = Download(item.copy(image = item.image ?: image), DownloadState.Queued)
            if (index < 0) {
                entries.add(entry)
            } else if (entries[index].state == DownloadState.Failed) {
                entries[index] = entry
            }
        }
        save()
        resume()
    }

    fun remove(uri: String) {
        val entry = find(uri) ?: return
        if (entry.state == DownloadState.Active) cancelled = uri
        entries.remove(entry)
        Offline.removed(uri)
        delete(entry.item)
        save()
    }

    fun resume() {
        val app = context ?: return
        if (working || !Network.online || entries.none { it.state == DownloadState.Queued }) return
        working = true
        try {
            app.startForegroundService(Intent(app, DownloadService::class.java))
        } catch (error: IllegalStateException) {
            Log.w("nspotify", "Download service not allowed", error)
        }
        scope.launch {
            while (Network.online) {
                val next = entries.firstOrNull { it.state == DownloadState.Queued } ?: break
                run(next.item)
            }
            working = false
            service?.finish()
        }
    }

    fun isCancelled(uri: String) = cancelled == uri

    fun progress(uri: String, fraction: Float) {
        if (cancelled == uri) throw IOException("Cancelled")
        main.post {
            val entry = find(uri) ?: return@post
            if (entry.state != DownloadState.Active || fraction - entry.progress < 0.02f) return@post
            replace(uri) { it.copy(progress = fraction) }
            service?.update()
        }
    }

    private suspend fun run(item: Item) {
        cancelled = null
        replace(item.uri) { it.copy(state = DownloadState.Active, progress = 0f) }
        service?.update()
        val result = withContext(Dispatchers.IO) { runCatching { fetch(item) } }
        result.onFailure { Log.w("nspotify", "Download failed: ${item.title}", it) }
        if (find(item.uri) == null) {
            delete(item)
            return
        }
        replace(item.uri) {
            val state = when {
                result.isSuccess -> DownloadState.Done
                Network.online -> DownloadState.Failed
                else -> DownloadState.Queued
            }
            it.copy(state = state, progress = 0f)
        }
        save()
    }

    private fun fetch(item: Item) {
        val app = requireNotNull(context)
        if (!Python.isStarted()) Python.start(AndroidPlatform(app))
        val target = audio(item)
        val partial = File(folder(), "${name(item.uri)}.part.m4a")
        val artists = item.artists.map { it.name }.ifEmpty { listOf(item.subtitle) }
        Python.getInstance().getModule("fetch").callAttr(
            "fetch",
            item.title,
            JSONArray(artists).toString(),
            "",
            (item.duration / 1000).toInt(),
            item.explicit,
            partial.path,
            File(app.applicationInfo.nativeLibraryDir, "libqjs.so").path,
            DownloadListener(item.uri),
        )
        if (!partial.renameTo(target)) throw IOException("Could not save ${target.name}")
        item.image?.let { url ->
            runCatching {
                URL(url).openStream().use { input -> cover(item).outputStream().use(input::copyTo) }
            }.onFailure {
                cover(item).delete()
                Log.w("nspotify", "No cover for ${item.title}", it)
            }
        }
    }

    private fun replace(uri: String, change: (Download) -> Download) {
        val index = entries.indexOfFirst { it.item.uri == uri }
        if (index >= 0) entries[index] = change(entries[index])
    }

    private fun delete(item: Item) {
        audio(item).delete()
        cover(item).delete()
        File(folder(), "${name(item.uri)}.part.m4a").delete()
    }

    private fun save() {
        val array = JSONArray()
        entries.forEach { entry ->
            val item = entry.item
            val artists = JSONArray()
            item.artists.forEach { artists.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
            array.put(
                JSONObject()
                    .put("type", item.type)
                    .put("uri", item.uri)
                    .put("title", item.title)
                    .put("subtitle", item.subtitle)
                    .put("image", item.image ?: JSONObject.NULL)
                    .put("duration", item.duration)
                    .put("albumUri", item.albumUri ?: JSONObject.NULL)
                    .put("artists", artists)
                    .put("explicit", item.explicit)
                    .put("state", entry.state.name),
            )
        }
        val temporary = File(folder(), "index.json.tmp")
        temporary.writeText(array.toString())
        temporary.renameTo(File(folder(), "index.json"))
    }
}
