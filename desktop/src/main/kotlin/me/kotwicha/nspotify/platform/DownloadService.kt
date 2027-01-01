package me.kotwicha.nspotify.platform

import me.kotwicha.nspotify.download.Downloads

class DownloadService : Runnable {
    override fun run() {
        Downloads.service = this
    }

    fun update() = Unit

    fun finish() {
        if (Downloads.service === this) Downloads.service = null
    }
}
