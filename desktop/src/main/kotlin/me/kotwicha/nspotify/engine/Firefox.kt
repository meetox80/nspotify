package me.kotwicha.nspotify.engine

import me.kotwicha.nspotify.host.Paths
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.util.concurrent.TimeUnit

private const val START_SECONDS = 30L
const val UBLOCK_UUID = "6c0f1a52-8d3e-4b7a-9a55-2f1b7c4e9d10"

private val PREFERENCES = mapOf<String, Any>(
    "media.eme.enabled" to true,
    "media.gmp-widevinecdm.enabled" to true,
    "media.gmp-manager.updateEnabled" to true,
    "media.autoplay.default" to 0,
    "media.hardwaremediakeys.enabled" to false,
    "media.suspend-bkgnd-video.enabled" to false,
    "devtools.debugger.remote-enabled" to true,
    "devtools.debugger.prompt-connection" to false,
    "devtools.chrome.enabled" to true,
    "browser.shell.checkDefaultBrowser" to false,
    "browser.aboutwelcome.enabled" to false,
    "browser.startup.homepage_override.mstone" to "ignore",
    "browser.startup.page" to 0,
    "browser.sessionstore.resume_from_crash" to false,
    "browser.tabs.warnOnClose" to false,
    "datareporting.policy.dataSubmissionEnabled" to false,
    "datareporting.healthreport.uploadEnabled" to false,
    "toolkit.telemetry.reportingpolicy.firstRun" to false,
    "trailhead.firstrun.didSeeAboutWelcome" to true,
    "extensions.webextensions.uuids" to """{"uBlock0@raymondhill.net":"$UBLOCK_UUID"}""",
)

class Firefox(val headless: Boolean, extensions: List<File>, installing: () -> Unit) {
    private val socket = File(Paths.runtime, "debugger.sock")
    private val process: Process
    private var channel: SocketChannel? = null

    init {
        clearStale()
        writePreferences()
        File(Paths.profile, "startupCache").deleteRecursively()
        Files.deleteIfExists(socket.toPath())
        val command = buildList {
            add("firefox")
            if (headless) add("--headless")
            addAll(listOf("--no-remote", "--profile", Paths.profile.path, "--window-size", "1280,900"))
            addAll(listOf("--start-debugger-server", socket.path, "about:blank"))
        }
        val builder = ProcessBuilder(command)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
        builder.environment()["PULSE_PROP_OVERRIDE"] = "application.name=nspotify application.icon_name=nspotify"
        process = builder.start()
        try {
            connect().also { channel = it }
            installing()
            install(extensions)
        } catch (error: Exception) {
            stop()
            throw error
        }
    }

    fun onExit(action: () -> Unit) {
        process.onExit().thenRun(action)
    }

    fun stop() {
        channel?.close()
        process.destroy()
        if (!process.waitFor(10, TimeUnit.SECONDS)) process.destroyForcibly().waitFor()
    }

    private fun clearStale() {
        val lock = File(Paths.profile, "lock").toPath()
        if (!Files.isSymbolicLink(lock)) return
        val pid = Files.readSymbolicLink(lock).toString().substringAfterLast('+').toLongOrNull() ?: return
        val stale = ProcessHandle.of(pid).orElse(null) ?: return
        val ours = runCatching { File("/proc/$pid/cmdline").readText().contains(Paths.profile.path) }.getOrDefault(false)
        if (!ours) return
        stale.destroy()
        runCatching { stale.onExit().get(10, TimeUnit.SECONDS) }.onFailure { stale.destroyForcibly() }
    }

    private fun writePreferences() {
        val lines = PREFERENCES.map { (name, value) ->
            val literal = if (value is String) JSONObject.quote(value) else value.toString()
            "user_pref(\"$name\", $literal);"
        }
        File(Paths.profile, "user.js").writeText(lines.joinToString("\n"))
    }

    private fun connect(): SocketChannel {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(START_SECONDS)
        while (System.nanoTime() < deadline) {
            if (!process.isAlive) throw IOException("Firefox exited while starting")
            if (socket.exists()) {
                runCatching {
                    SocketChannel.open(StandardProtocolFamily.UNIX).also {
                        it.connect(UnixDomainSocketAddress.of(socket.toPath()))
                    }
                }.onSuccess { return it }
            }
            Thread.sleep(50)
        }
        throw IOException("Firefox did not start")
    }

    private fun install(extensions: List<File>) {
        val connection = requireNotNull(channel)
        val input = Channels.newInputStream(connection)
        read(input)
        val root = request(connection, input, JSONObject().put("to", "root").put("type", "getRoot"))
        val addons = root.getString("addonsActor")
        extensions.forEach { folder ->
            request(
                connection,
                input,
                JSONObject().put("to", addons).put("type", "installTemporaryAddon").put("addonPath", folder.path),
            )
        }
    }

    private fun request(connection: SocketChannel, input: InputStream, message: JSONObject): JSONObject {
        val body = message.toString().toByteArray()
        val packet = ByteBuffer.wrap("${body.size}:".toByteArray() + body)
        while (packet.hasRemaining()) connection.write(packet)
        while (true) {
            val reply = read(input)
            if (reply.optString("from") != message.getString("to")) continue
            if (reply.has("error")) throw IOException("Firefox: ${reply.optString("message", reply.getString("error"))}")
            if (reply.has("type")) continue
            return reply
        }
    }

    private fun read(input: InputStream): JSONObject {
        var length = 0
        while (true) {
            val byte = input.read()
            if (byte < 0) throw IOException("Firefox closed the debugger connection")
            if (byte == ':'.code) break
            length = length * 10 + (byte - '0'.code)
        }
        return JSONObject(input.readNBytes(length).decodeToString())
    }
}
