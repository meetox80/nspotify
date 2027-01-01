package me.kotwicha.nspotify.download

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.kotwicha.nspotify.bridge.objects
import me.kotwicha.nspotify.bridge.parseItem
import me.kotwicha.nspotify.model.Item
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.platform.DownloadService
import me.kotwicha.nspotify.platform.Network
import me.kotwicha.nspotify.playback.Offline
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL

enum class DownloadState { Queued, Active, Done, Failed }

enum class DownloadEventKind { Queued, Started, Finished, Failed, Cancelled, Removed, Waiting, Note }

data class Download(
    val item: Item,
    val state: DownloadState,
    val progress: Float = 0f,
    val bytes: Long = 0L,
    val total: Long = 0L,
    val speed: Long = 0L,
)

data class DownloadEvent(
    val time: Long,
    val title: String,
    val kind: DownloadEventKind,
    val bytes: Long = 0L,
    val reason: String = "",
)

private class Sample(val time: Long, val bytes: Long, val speed: Long)

private const val LOG_LIMIT = 500
private const val SAMPLE_MILLIS = 500L

class DownloadListener(private val uri: String) {
    fun progress(downloaded: Long, total: Long) = Downloads.progress(uri, downloaded, total)

    fun cancelled(): Boolean = Downloads.isCancelled(uri)

    fun log(message: String) = Downloads.note(uri, message)
}

@SuppressLint("StaticFieldLeak")
object Downloads {
    val entries = mutableStateListOf<Download>()
    val log = mutableStateListOf<DownloadEvent>()
    private var context: Context? = null
    private val scope = MainScope()
    private val main = Handler(Looper.getMainLooper())
    private val samples = HashMap<String, Sample>()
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
        items.filter { it.type == ItemType.Track }.forEach { item ->
            val index = entries.indexOfFirst { it.item.uri == item.uri }
            val entry = Download(item.copy(image = item.image ?: image), DownloadState.Queued)
            if (index < 0) {
                entries.add(entry)
                record(item, DownloadEventKind.Queued)
            } else if (entries[index].state == DownloadState.Failed) {
                entries[index] = entry
                record(item, DownloadEventKind.Queued)
            }
        }
        save()
        resume()
    }

    fun remove(uri: String) {
        val entry = find(uri) ?: return
        val active = entry.state == DownloadState.Active
        if (active) cancelled = uri
        entries.remove(entry)
        record(entry.item, if (active) DownloadEventKind.Cancelled else DownloadEventKind.Removed)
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

    fun note(uri: String, message: String) {
        main.post {
            val entry = find(uri) ?: return@post
            record(entry.item, DownloadEventKind.Note, reason = message)
        }
    }

    fun progress(uri: String, downloaded: Long, total: Long) {
        if (cancelled == uri) throw IOException("Cancelled")
        val now = System.currentTimeMillis()
        main.post {
            val entry = find(uri) ?: return@post
            if (entry.state != DownloadState.Active) return@post
            val last = samples[uri] ?: Sample(now, 0L, 0L)
            val sample = if (now - last.time >= SAMPLE_MILLIS) {
                Sample(now, downloaded, (downloaded - last.bytes) * 1000 / (now - last.time))
            } else {
                last
            }
            samples[uri] = sample
            val fraction = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
            replace(uri) { it.copy(progress = fraction, bytes = downloaded, total = total, speed = sample.speed) }
            if (fraction - entry.progress >= 0.02f || fraction >= 1f) service?.update()
        }
    }

    private suspend fun run(item: Item) {
        cancelled = null
        replace(item.uri) { it.copy(state = DownloadState.Active, progress = 0f, bytes = 0L, total = 0L, speed = 0L) }
        samples[item.uri] = Sample(System.currentTimeMillis(), 0L, 0L)
        record(item, DownloadEventKind.Started)
        service?.update()
        val result = withContext(Dispatchers.IO) { runCatching { fetch(item) } }
        samples.remove(item.uri)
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
            it.copy(state = state, progress = 0f, speed = 0L)
        }
        when {
            result.isSuccess -> record(item, DownloadEventKind.Finished, bytes = audio(item).length())
            Network.online -> record(item, DownloadEventKind.Failed, reason = result.exceptionOrNull()?.message.orEmpty())
            else -> record(item, DownloadEventKind.Waiting)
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
            app.applicationInfo.nativeLibraryDir,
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

    private fun record(item: Item, kind: DownloadEventKind, bytes: Long = 0L, reason: String = "") {
        log.add(0, DownloadEvent(System.currentTimeMillis(), item.title, kind, bytes, reason))
        if (log.size > LOG_LIMIT) log.removeAt(log.lastIndex)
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
                    .put("type", item.type.wire)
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
