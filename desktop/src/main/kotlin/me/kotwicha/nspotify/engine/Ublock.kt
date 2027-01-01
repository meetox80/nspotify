package me.kotwicha.nspotify.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kotwicha.nspotify.host.Paths
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

private const val LATEST = "https://addons.mozilla.org/api/v5/addons/addon/ublock-origin/"
private const val CONNECT_MILLIS = 5_000
private const val READ_MILLIS = 15_000

object Ublock {
    private val folder = File(Paths.data, "ublock")
    private val archive = File(folder, "ublock.xpi")
    private val installed = File(folder, "version")
    private var checked = false

    var available by mutableStateOf(archive.isFile)
        private set

    fun prepare(progress: (Float) -> Unit): File? {
        if (!checked) {
            runCatching { update(progress) }
                .onSuccess { checked = true }
                .onFailure { it.printStackTrace() }
        }
        available = archive.isFile
        return archive.takeIf { available }
    }

    private fun open(address: String): HttpURLConnection {
        val connection = URI(address).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_MILLIS
        connection.readTimeout = READ_MILLIS
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("$address: ${connection.responseCode}")
        return connection
    }

    private fun update(progress: (Float) -> Unit) {
        val latest = JSONObject(open(LATEST).inputStream.use { it.readBytes().decodeToString() })
            .getJSONObject("current_version")
        val version = latest.getString("version")
        if (archive.isFile && installed.isFile && installed.readText() == version) return
        val file = latest.getJSONObject("file")
        val size = file.getLong("size")
        val digest = MessageDigest.getInstance("SHA-256")
        folder.mkdirs()
        val partial = File(folder, "ublock.part")
        progress(0f)
        open(file.getString("url")).inputStream.use { input ->
            partial.outputStream().use { output ->
                val buffer = ByteArray(65536)
                var done = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    done += count
                    progress((done.toFloat() / size).coerceAtMost(1f))
                }
            }
        }
        val found = "sha256:" + digest.digest().joinToString("") { "%02x".format(it) }
        if (found != file.getString("hash")) throw IOException("uBlock Origin download is damaged")
        Files.move(partial.toPath(), archive.toPath(), StandardCopyOption.REPLACE_EXISTING)
        installed.writeText(version)
    }
}
