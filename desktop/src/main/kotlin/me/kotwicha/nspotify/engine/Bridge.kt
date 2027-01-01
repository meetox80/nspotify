package me.kotwicha.nspotify.engine

import me.kotwicha.nspotify.host.Paths
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities

class Bridge(
    private val connected: (WebSocket) -> Unit,
    private val received: (WebSocket, JSONObject) -> Unit,
    private val disconnected: (WebSocket) -> Unit,
) : WebSocketServer(InetSocketAddress("127.0.0.1", 0)) {
    private val token = ByteArray(24).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    private val ready = CompletableFuture<Unit>()

    fun extension(): File {
        isDaemon = true
        start()
        ready.get(10, TimeUnit.SECONDS)
        val folder = File(Paths.extensions, "bridge")
        folder.deleteRecursively()
        File(Paths.payload, "bridge").copyRecursively(folder)
        File(folder, "config.js").writeText("self.nspotifyTransport = ${JSONObject().put("port", port).put("token", token)};\n")
        File(folder, "transport.js").outputStream().use { output ->
            Bridge::class.java.classLoader.getResourceAsStream("transport.js")!!.use { it.copyTo(output) }
        }
        adapt(File(folder, "manifest.json"))
        return folder
    }

    private fun adapt(file: File) {
        val manifest = JSONObject(file.readText())
        val dropped = setOf("nativeMessaging", "nativeMessagingFromContent", "geckoViewAddons")
        val original = manifest.getJSONArray("permissions")
        val permissions = JSONArray()
        (0 until original.length()).map(original::getString).filterNot { it in dropped }.forEach(permissions::put)
        permissions.put("tabs")
        manifest.put("permissions", permissions)
        val scripts = manifest.getJSONObject("background").getJSONArray("scripts")
        val ordered = JSONArray().put("config.js").put("transport.js")
        (0 until scripts.length()).forEach { ordered.put(scripts.getString(it)) }
        manifest.getJSONObject("background").put("scripts", ordered)
        file.writeText(manifest.toString())
    }

    override fun onStart() {
        ready.complete(Unit)
    }

    override fun onOpen(socket: WebSocket, handshake: ClientHandshake) {
        if (handshake.resourceDescriptor != "/$token") {
            socket.close()
            return
        }
        socket.setAttachment(true)
        SwingUtilities.invokeLater { connected(socket) }
    }

    override fun onMessage(socket: WebSocket, message: String) {
        if (socket.getAttachment<Boolean>() != true) return
        val json = JSONObject(message)
        SwingUtilities.invokeLater { received(socket, json) }
    }

    override fun onClose(socket: WebSocket, code: Int, reason: String, remote: Boolean) {
        if (socket.getAttachment<Boolean>() == true) SwingUtilities.invokeLater { disconnected(socket) }
    }

    override fun onError(socket: WebSocket?, error: Exception) {
        System.err.println("nspotify: bridge: ${error.message}")
        if (socket == null) ready.completeExceptionally(error)
    }
}
