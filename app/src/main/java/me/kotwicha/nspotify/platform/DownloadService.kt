package me.kotwicha.nspotify.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import me.kotwicha.nspotify.MainActivity
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.download.DownloadState
import me.kotwicha.nspotify.download.Downloads

private const val CHANNEL = "downloads"
private const val NOTIFICATION = 2

class DownloadService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.downloads), NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        Downloads.service = this
        if (Downloads.entries.none { it.state == DownloadState.Queued || it.state == DownloadState.Active }) finish()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) = finish()

    override fun onDestroy() {
        if (Downloads.service === this) Downloads.service = null
        super.onDestroy()
    }

    fun update() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification())
    }

    fun finish() {
        if (Downloads.service === this) Downloads.service = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notification(): Notification {
        val active = Downloads.entries.firstOrNull { it.state == DownloadState.Active }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.downloading))
            .setContentText(active?.item?.title)
            .setProgress(100, ((active?.progress ?: 0f) * 100).toInt(), active == null)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }
}
