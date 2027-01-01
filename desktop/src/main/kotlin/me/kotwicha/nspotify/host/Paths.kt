package me.kotwicha.nspotify.host

import java.io.File

object Paths {
    private val home = System.getProperty("user.home")

    private fun base(variable: String, fallback: String): File =
        File(System.getenv(variable)?.takeIf { it.startsWith("/") } ?: "$home/$fallback", "nspotify")

    val data = base("XDG_DATA_HOME", ".local/share")
    val cache = base("XDG_CACHE_HOME", ".cache")
    val runtime = base("XDG_RUNTIME_DIR", ".cache/run")
    val payload = File(data, "payload")
    val profile = File(data, "profile")
    val extensions = File(data, "extensions")

    fun prepare() {
        listOf(data, runtime, profile).forEach { folder ->
            folder.mkdirs()
            folder.setReadable(false, false)
            folder.setExecutable(false, false)
            folder.setReadable(true, true)
            folder.setExecutable(true, true)
        }
        unpack()
    }

    private fun resource(name: String) =
        requireNotNull(Paths::class.java.classLoader.getResourceAsStream(name)) { "Missing resource $name" }

    private fun unpack() {
        payload.deleteRecursively()
        resource("payload/index").bufferedReader().readLines().forEach { name ->
            val target = File(payload, name)
            target.parentFile.mkdirs()
            resource("payload/$name").use { input -> target.outputStream().use(input::copyTo) }
        }
        listOf("libqjs.so", "deno").forEach { File(payload, it).setExecutable(true) }
    }
}
