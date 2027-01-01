package me.kotwicha.nspotify

class DownloadService : Runnable {
    override fun run() {
        Downloads.service = this
    }

    fun update() = Unit

    fun finish() {
        if (Downloads.service === this) Downloads.service = null
    }
}
