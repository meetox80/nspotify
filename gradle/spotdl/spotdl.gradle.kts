import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream

val spotdlVersion = "4.6.0"
val spotdlWheel = "https://files.pythonhosted.org/packages/cd/a2/c71454e225ae5e17f2cd061b9a4997d29dae2929470b1246a58cfbad9f23/spotdl-4.6.0-py3-none-any.whl"
val spotdlSha256 = "1b58d23446e2318c04f36bf7fa3da673afb9c38a333479a4be1b5859f7eb0cda"
val spotdlFiles = listOf(
    "spotdl/_version.py",
    "spotdl/providers/__init__.py",
    "spotdl/providers/audio/base.py",
    "spotdl/providers/audio/ytmusic.py",
    "spotdl/types/__init__.py",
    "spotdl/types/options.py",
    "spotdl/types/result.py",
    "spotdl/types/song.py",
    "spotdl/utils/__init__.py",
    "spotdl/utils/config.py",
    "spotdl/utils/deno.py",
    "spotdl/utils/formatter.py",
    "spotdl/utils/logging.py",
    "spotdl/utils/matching.py",
    "spotdl-$spotdlVersion.dist-info/licenses/LICENSE",
)
val spotdlOverlay = projectDir.resolve("../gradle/spotdl/overlay").canonicalFile

tasks.register("spotdl") {
    val output = layout.buildDirectory.dir("generated/spotdl")
    val version = spotdlVersion
    val wheel = spotdlWheel
    val sha256 = spotdlSha256
    val files = spotdlFiles
    val overlay: File = spotdlOverlay
    inputs.dir(overlay)
    inputs.property("version", sha256)
    outputs.dir(output)
    doLast {
        val root = output.get().asFile
        root.deleteRecursively()
        val bytes = URI(wheel).toURL().readBytes()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(digest == sha256) { "spotdl $version has an unexpected checksum: $digest" }
        val missing = files.toMutableSet()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (missing.remove(entry.name)) {
                    val target = if (entry.name.endsWith("/licenses/LICENSE")) "spotdl/LICENSE" else entry.name
                    File(root, target).apply { parentFile.mkdirs() }.writeBytes(zip.readBytes())
                }
            }
        }
        check(missing.isEmpty()) { "spotdl $version wheel is missing $missing" }
        overlay.walkTopDown().filter { it.isFile }.forEach { file ->
            File(root, file.relativeTo(overlay).invariantSeparatorsPath).apply { parentFile.mkdirs() }.writeBytes(file.readBytes())
        }
    }
}
