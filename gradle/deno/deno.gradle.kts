import java.io.ByteArrayInputStream
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream

val denoVersion = "2.9.10"
val denoAsset = "deno-x86_64-unknown-linux-gnu.zip"
val denoSha256 = "8ce63c0f2940d01c56d01c24669876398f2308ace98791f0648e882e09cb2b63"

tasks.register("deno") {
    val output = layout.buildDirectory.dir("generated/deno")
    val version = denoVersion
    val asset = denoAsset
    val sha256 = denoSha256
    inputs.property("version", version)
    inputs.property("sha256", sha256)
    outputs.dir(output)
    doLast {
        val root = output.get().asFile
        root.deleteRecursively()
        val bytes = URI("https://github.com/denoland/deno/releases/download/v$version/$asset").toURL().readBytes()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(digest == sha256) { "deno $version has an unexpected checksum: $digest" }
        var found = false
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (entry.name == "deno") {
                    root.mkdirs()
                    java.io.File(root, "deno").apply {
                        writeBytes(zip.readBytes())
                        setExecutable(true)
                    }
                    found = true
                }
            }
        }
        check(found) { "deno $version archive has no deno binary" }
    }
}
