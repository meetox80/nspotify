import java.net.URI
import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.w3c.dom.Element

plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

apply(from = "../gradle/spotdl/spotdl.gradle.kts")

val android = layout.projectDirectory.dir("../app/src/main")
val generatedKotlin = layout.buildDirectory.dir("generated/kotlin")
val generatedResources = layout.buildDirectory.dir("generated/resources")
val appVersion = Regex("versionName = \"(.+)\"").find(file("../app/build.gradle.kts").readText())!!.groupValues[1]

val generate = tasks.register("generate") {
    val res = android.dir("res")
    val kotlinOut = generatedKotlin
    val versionName = appVersion
    val desktopStrings = layout.projectDirectory.file("src/main/res/strings.xml")
    inputs.dir(res)
    val desktopDrawables = layout.projectDirectory.dir("src/main/res/drawable")
    inputs.file(desktopStrings)
    inputs.dir(desktopDrawables)
    inputs.property("version", versionName)
    outputs.dir(kotlinOut)
    doLast {
        fun elements(file: File): List<Element> {
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.childNodes
            return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
        }
        fun unescape(value: String) = value.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")
        fun literal(value: String) =
            "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n") + "\""

        val strings = elements(res.file("values/strings.xml").asFile)
        val overrides = elements(desktopStrings.asFile)
        val plain = (strings.filter { it.tagName == "string" } + overrides).associateBy { it.getAttribute("name") }.values
        val plurals = strings.filter { it.tagName == "plurals" }
        val colors = listOf("values", "values-night")
            .flatMap { res.dir(it).asFile.listFiles()!!.sortedBy(File::getName).flatMap(::elements) }
            .filter { it.tagName == "color" }
        val drawables = (res.dir("drawable").asFile.listFiles()!!.toList() + desktopDrawables.asFile.listFiles()!!)
            .map { it.nameWithoutExtension }.sorted()
        val colorNames = colors.map { it.getAttribute("name") }.distinct()

        val out = StringBuilder("package me.kotwicha.nspotify\n\n")
        var id = 0
        fun group(name: String, keys: List<String>) {
            out.append("    object $name {\n")
            keys.forEach { out.append("        const val $it = ${++id}\n") }
            out.append("    }\n")
        }
        out.append("object R {\n")
        group("string", plain.map { it.getAttribute("name") })
        group("plurals", plurals.map { it.getAttribute("name") })
        group("drawable", drawables)
        group("color", colorNames)
        out.append("}\n\nobject Resources {\n")
        out.append("    val strings = mapOf(\n")
        plain.forEach { out.append("        R.string.${it.getAttribute("name")} to ${literal(unescape(it.textContent))},\n") }
        out.append("    )\n    val plurals = mapOf(\n")
        plurals.forEach { plural ->
            val items = plural.getElementsByTagName("item")
            val forms = (0 until items.length).map { items.item(it) as Element }
                .joinToString { "${literal(it.getAttribute("quantity"))} to ${literal(unescape(it.textContent))}" }
            out.append("        R.plurals.${plural.getAttribute("name")} to mapOf($forms),\n")
        }
        out.append("    )\n    val drawables = mapOf(\n")
        drawables.forEach { out.append("        R.drawable.$it to \"drawable/$it.xml\",\n") }
        out.append("    )\n    val colors = mapOf(\n")
        colorNames.forEach { name ->
            val value = colors.last { it.getAttribute("name") == name }.textContent.trim().removePrefix("#")
            val argb = if (value.length == 6) "FF$value" else value
            out.append("        R.color.$name to 0x${argb}L,\n")
        }
        out.append("    )\n}\n\nobject BuildConfig {\n    const val VERSION_NAME = ${literal(versionName)}\n}\n")
        val target = kotlinOut.get().file("me/kotwicha/nspotify/Generated.kt").asFile
        target.parentFile.mkdirs()
        target.writeText(out.toString())
    }
}

val quickjsVersion = "0.12.0"
val quickjsSha256 = "30fbd0b6434b03d2955cfacf7715a15793ae5fb39a115090e042285f5b07a421"

val quickjs = tasks.register("quickjs") {
    val target = layout.buildDirectory.file("quickjs/libqjs.so")
    val version = quickjsVersion
    val expected = quickjsSha256
    inputs.property("sha256", expected)
    inputs.property("version", version)
    outputs.file(target)
    doLast {
        val bytes = URI("https://github.com/quickjs-ng/quickjs/releases/download/v$version/qjs-linux-x86_64").toURL().readBytes()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(digest == expected) { "quickjs-ng $version has an unexpected checksum: $digest" }
        target.get().asFile.writeBytes(bytes)
    }
}

val icon = tasks.register("icon") {
    val drawable = android.file("res/drawable/ic_launcher_foreground.xml").asFile
    val values = android.dir("res").asFileTree.matching { include("values*/*.xml") }
    val target = layout.buildDirectory.file("icon/icon.svg")
    inputs.file(drawable)
    inputs.files(values)
    outputs.file(target)
    doLast {
        val namespace = "http://schemas.android.com/apk/res/android"
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        fun parse(file: File) = factory.newDocumentBuilder().parse(file).documentElement
        val background = values.files.flatMap { file ->
            val nodes = parse(file).getElementsByTagName("color")
            (0 until nodes.length).map { nodes.item(it) as Element }
        }.first { it.getAttribute("name") == "icon_background" }.textContent.trim()
        fun convert(element: Element): String {
            fun read(name: String, fallback: String) = element.getAttributeNS(namespace, name).ifEmpty { fallback }
            if (element.tagName == "path") {
                return "<path fill=\"${read("fillColor", "none")}\" d=\"${read("pathData", "")}\"/>"
            }
            val children = (0 until element.childNodes.length).mapNotNull { element.childNodes.item(it) as? Element }
                .joinToString("") { convert(it) }
            if (element.tagName != "group") return children
            val transform = "translate(${read("translateX", "0")} ${read("translateY", "0")}) " +
                "scale(${read("scaleX", "1")} ${read("scaleY", "1")})"
            return "<g transform=\"$transform\">$children</g>"
        }
        target.get().asFile.writeText(
            "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"256\" height=\"256\" viewBox=\"18 18 72 72\">" +
                "<circle cx=\"54\" cy=\"54\" r=\"36\" fill=\"$background\"/>${convert(parse(drawable))}</svg>",
        )
    }
}

val bundle = tasks.register<Sync>("bundle") {
    dependsOn("spotdl")
    into(generatedResources)
    from(android.dir("res/drawable")) { into("drawable") }
    from("src/main/res/drawable") { into("drawable") }
    from(icon)
    from(android.dir("assets/bridge")) { into("payload/bridge") }
    from(android.dir("python")) {
        into("payload/python")
        exclude("**/__pycache__/**")
    }
    from(layout.buildDirectory.dir("generated/spotdl")) {
        into("payload/python")
    }
    from("src/main/python") {
        into("payload/python")
        exclude("**/__pycache__/**")
    }
    from(quickjs) {
        into("payload")
    }
    doLast {
        val root = destinationDir.resolve("payload")
        val files = root.walkTopDown().filter { it.isFile && it.name != "index" }
            .map { it.relativeTo(root).invariantSeparatorsPath }.sorted().toList()
        root.resolve("index").writeText(files.joinToString("\n"))
    }
}

val androidSources = tasks.register<Sync>("androidSources") {
    from(android.dir("java"))
    into(layout.buildDirectory.dir("generated/android"))
    filteringCharset = "UTF-8"
    filter { line: String ->
        if (line == "import androidx.compose.material3.ModalBottomSheet") {
            "import me.kotwicha.nspotify.ui.DialogSheet as ModalBottomSheet"
        } else {
            line
        }
    }
    exclude(
        "me/kotwicha/nspotify/Browser.kt",
        "me/kotwicha/nspotify/DownloadService.kt",
        "me/kotwicha/nspotify/MainActivity.kt",
        "me/kotwicha/nspotify/Network.kt",
        "me/kotwicha/nspotify/Playback.kt",
        "me/kotwicha/nspotify/PlaybackService.kt",
        "me/kotwicha/nspotify/Prompts.kt",
        "me/kotwicha/nspotify/ui/App.kt",
        "me/kotwicha/nspotify/ui/Browse.kt",
        "me/kotwicha/nspotify/ui/Detail.kt",
        "me/kotwicha/nspotify/ui/Home.kt",
        "me/kotwicha/nspotify/ui/Library.kt",
        "me/kotwicha/nspotify/ui/Player.kt",
        "me/kotwicha/nspotify/ui/Search.kt",
        "me/kotwicha/nspotify/ui/SignIn.kt",
        "me/kotwicha/nspotify/ui/Share.kt",
    )
}

sourceSets.main {
    kotlin.srcDir(generate)
    kotlin.srcDir(androidSources)
    resources.srcDir(bundle)
}

dependencies {
    implementation(compose.desktop.linux_x64)
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("org.jetbrains.compose.components:components-resources:1.13.0")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("com.materialkolor:material-kolor:5.0.1")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.json:json:20261213")
    implementation("org.java-websocket:Java-WebSocket:1.6.0")
    implementation("com.github.hypfvieh:dbus-java-core:5.2.2")
    implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.2.2")
    implementation("org.slf4j:slf4j-simple:2.0.17")
}

java {
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

compose.desktop {
    application {
        mainClass = "me.kotwicha.nspotify.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.AppImage)
            packageName = "nspotify"
            packageVersion = appVersion
            modules("java.net.http", "jdk.security.auth", "jdk.unsupported", "java.naming")
        }
        buildTypes.release.proguard.isEnabled.set(false)
    }
}
