import java.io.File
import java.net.URI
import java.security.MessageDigest

val quickjsVersion = "0.12.0"
val quickjsBase = "https://github.com/quickjs-ng/quickjs/releases/download/v$quickjsVersion"
val quickjsBinaries = listOf(
    Triple("android/arm64-v8a/libqjs.so", "qjs-linux-aarch64", "e3dbfa1ca39fd72b51e26b1ce2f72078ee683366bcda1bd6e881ae70c085034d"),
    Triple("android/x86_64/libqjs.so", "qjs-linux-x86_64", "30fbd0b6434b03d2955cfacf7715a15793ae5fb39a115090e042285f5b07a421"),
    Triple("desktop/libqjs.so", "qjs-linux-x86_64", "30fbd0b6434b03d2955cfacf7715a15793ae5fb39a115090e042285f5b07a421"),
)

tasks.register("quickjs") {
    val output = layout.buildDirectory.dir("generated/quickjs")
    val version = quickjsVersion
    val base = quickjsBase
    val binaries = quickjsBinaries
    inputs.property("version", version)
    inputs.property("binaries", binaries.joinToString { it.third })
    outputs.dir(output)
    doLast {
        val root = output.get().asFile
        root.deleteRecursively()
        binaries.forEach { (target, asset, expected) ->
            val bytes = URI("$base/$asset").toURL().readBytes()
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            check(digest == expected) { "quickjs-ng $version $asset has an unexpected checksum: $digest" }
            File(root, target).apply {
                parentFile.mkdirs()
                writeBytes(bytes)
                setExecutable(true)
            }
        }
    }
}
