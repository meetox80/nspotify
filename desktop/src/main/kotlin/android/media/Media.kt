package android.media

import java.io.IOException
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

class AudioAttributes {
    class Builder {
        fun setUsage(usage: Int) = this
        fun setContentType(type: Int) = this
        fun build() = AudioAttributes()
    }

    companion object {
        const val USAGE_MEDIA = 1
        const val CONTENT_TYPE_MUSIC = 2
    }
}

class MediaPlayer {
    private var source: String? = null
    private var process: Process? = null
    private var channel: SocketChannel? = null
    private var socket: Path? = null
    private val pending = ConcurrentHashMap<Int, CompletableFuture<JSONObject>>()
    private val ids = AtomicInteger()
    private var completion: (() -> Unit)? = null
    private var seeked: (() -> Unit)? = null

    @Volatile
    private var released = false

    val currentPosition: Int get() = millis("time-pos")

    val duration: Int get() = millis("duration")

    fun setAudioAttributes(attributes: AudioAttributes) = Unit

    fun setDataSource(path: String) {
        if (!java.io.File(path).isFile) throw IOException("Missing $path")
        source = path
    }

    fun setOnCompletionListener(listener: (MediaPlayer) -> Unit) {
        completion = { listener(this) }
    }

    fun setOnSeekCompleteListener(listener: (MediaPlayer) -> Unit) {
        seeked = { listener(this) }
    }

    fun prepare() {
        val runtime = Path.of(System.getenv("XDG_RUNTIME_DIR") ?: System.getProperty("java.io.tmpdir"))
        val path = runtime.resolve("nspotify-mpv-${ProcessHandle.current().pid()}-${System.nanoTime()}.sock")
        socket = path
        process = ProcessBuilder(
            "mpv", "--no-config", "--no-video", "--no-terminal", "--pause", "--keep-open=no",
            "--audio-client-name=nspotify", "--input-ipc-server=$path", "--", source,
        ).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (channel == null) {
            if (Files.exists(path)) {
                runCatching {
                    SocketChannel.open(StandardProtocolFamily.UNIX).also { it.connect(UnixDomainSocketAddress.of(path)) }
                }.onSuccess { channel = it }
            }
            if (channel == null) {
                if (System.nanoTime() > deadline || process?.isAlive != true) throw IOException("mpv did not start")
                Thread.sleep(20)
            }
        }
        listen()
        while (millis("duration") == 0) {
            if (System.nanoTime() > deadline || process?.isAlive != true) throw IOException("mpv cannot read $source")
            Thread.sleep(20)
        }
    }

    fun start() = set("pause", false)

    fun pause() = set("pause", true)

    fun seekTo(position: Int) {
        command("seek", position / 1000.0, "absolute+exact")
    }

    fun release() {
        released = true
        process?.destroy()
        channel?.close()
        socket?.let(Files::deleteIfExists)
    }

    private fun set(property: String, value: Any) {
        command("set_property", property, value)
    }

    private fun millis(property: String): Int {
        val reply = command("get_property", property) ?: return 0
        return (reply.optDouble("data", 0.0) * 1000).toInt()
    }

    private fun command(vararg arguments: Any): JSONObject? {
        val output = channel ?: return null
        if (released) return null
        val id = ids.incrementAndGet()
        val reply = CompletableFuture<JSONObject>()
        pending[id] = reply
        val line = JSONObject().put("command", JSONArray(arguments)).put("request_id", id).toString() + "\n"
        return runCatching {
            val buffer = ByteBuffer.wrap(line.toByteArray())
            synchronized(this) { while (buffer.hasRemaining()) output.write(buffer) }
            reply.get(1, TimeUnit.SECONDS)
        }.getOrNull().also { pending.remove(id) }
    }

    private fun listen() {
        val input = Channels.newInputStream(channel!!).bufferedReader()
        thread(isDaemon = true, name = "mpv") {
            runCatching {
                input.forEachLine { line ->
                    val message = JSONObject(line)
                    if (message.has("request_id")) pending[message.getInt("request_id")]?.complete(message)
                    when (message.optString("event")) {
                        "playback-restart" -> SwingUtilities.invokeLater { if (!released) seeked?.invoke() }
                        "end-file" -> if (message.optString("reason") == "eof") {
                            SwingUtilities.invokeLater { if (!released) completion?.invoke() }
                        }
                    }
                }
            }
        }
    }
}
