package com.chaquo.python

import com.chaquo.python.android.AndroidPlatform
import me.kotwicha.nspotify.download.DownloadListener
import me.kotwicha.nspotify.host.Paths
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val PACKAGES = listOf(
    "rapidfuzz==3.14.3",
    "yt-dlp==2026.12.12",
    "yt-dlp-ejs==0.9.0",
    "ytmusicapi==1.12.5",
    "pykakasi==2.3.0",
    "python-slugify[unidecode]==8.0.4",
    "requests==2.34.2",
    "rich==13.9.4",
    "typing-extensions==4.16.0",
)

class PyException(message: String) : RuntimeException(message)

class PyModule(private val name: String) {
    fun callAttr(function: String, vararg arguments: Any) {
        val listener = arguments.filterIsInstance<DownloadListener>().single()
        val values = JSONArray(arguments.filterNot { it === listener })
        val process = ProcessBuilder(
            Python.interpreter().path, "-B", File(Paths.payload, "python/run.py").path, name, function,
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        try {
            process.outputStream.bufferedWriter().use { it.write(values.toString()) }
            var failure: String? = null
            var done = false
            process.inputStream.bufferedReader().forEachLine { line ->
                val message = JSONObject(line)
                if (message.has("downloaded")) listener.progress(message.getLong("downloaded"), message.getLong("total"))
                if (message.has("log")) listener.log(message.getString("log"))
                if (message.has("error")) failure = message.getString("error")
                if (message.has("done")) done = true
            }
            val status = process.waitFor()
            failure?.let { throw PyException(it) }
            if (!done || status != 0) throw PyException("Python exited with status $status")
        } finally {
            process.destroy()
        }
    }
}

class Python private constructor() {
    fun getModule(name: String) = PyModule(name)

    companion object {
        private var instance: Python? = null

        fun isStarted() = instance != null

        fun start(platform: AndroidPlatform) {
            prepare()
            instance = Python()
        }

        fun getInstance() = requireNotNull(instance)

        fun interpreter() = File(Paths.data, "venv/bin/python")

        private fun prepare() {
            val marker = File(Paths.data, "venv/packages")
            val wanted = PACKAGES.joinToString("\n")
            if (marker.isFile && marker.readText() == wanted && interpreter().canExecute()) return
            run("python3", "-m", "venv", "--clear", File(Paths.data, "venv").path)
            run(interpreter().path, "-m", "pip", "install", "--quiet", *PACKAGES.toTypedArray())
            marker.writeText(wanted)
        }

        private fun run(vararg command: String) {
            val status = ProcessBuilder(*command).inheritIO().start().waitFor()
            if (status != 0) throw PyException("${command.first()} failed with status $status")
        }
    }
}
