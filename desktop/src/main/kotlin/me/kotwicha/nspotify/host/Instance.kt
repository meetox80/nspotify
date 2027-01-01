package me.kotwicha.nspotify.host

import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

object Instance {
    private val socket = File(Paths.runtime, "instance.sock").toPath()
    private var lock: FileChannel? = null

    fun claim(): Boolean {
        Paths.runtime.mkdirs()
        val channel = FileChannel.open(
            File(Paths.runtime, "instance.lock").toPath(),
            StandardOpenOption.CREATE,
            StandardOpenOption.WRITE,
        )
        if (channel.tryLock() == null) {
            channel.close()
            return false
        }
        lock = channel
        return true
    }

    fun forward(message: String) {
        runCatching {
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                channel.connect(UnixDomainSocketAddress.of(socket))
                val buffer = ByteBuffer.wrap(message.toByteArray())
                while (buffer.hasRemaining()) channel.write(buffer)
            }
        }.onFailure { System.err.println("nspotify: already running: ${it.message}") }
    }

    fun listen(received: (String) -> Unit) {
        Files.deleteIfExists(socket)
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
        server.bind(UnixDomainSocketAddress.of(socket))
        thread(isDaemon = true, name = "instance") {
            while (true) {
                server.accept().use { client ->
                    val message = Channels.newInputStream(client).readBytes().decodeToString()
                    SwingUtilities.invokeLater { received(message) }
                }
            }
        }
    }
}
