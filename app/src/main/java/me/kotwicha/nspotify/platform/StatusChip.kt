package me.kotwicha.nspotify.platform

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.kotwicha.nspotify.MainActivity
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.playback.Marquee

private const val CHANNEL = "chip"
private const val NOTIFICATION = 3
private const val CHIP_SYMBOLS = 7
private const val HOLD_MILLIS = 2_000L
private const val STEP_MILLIS = 450L
private const val TITLE_SEPARATOR = " - "

private data class Frame(
    val playing: Boolean,
    val title: String?,
    val artist: String?,
    val screenOn: Boolean,
)

class StatusChip(private val service: Service) {
    private val manager = service.getSystemService(NotificationManager::class.java)
    private val power = service.getSystemService(PowerManager::class.java)
    private val scope = MainScope()
    private var ticker: Job? = null
    private var frame: Frame? = null
    private var shown: Pair<Frame, String>? = null
    private var screenOn = power.isInteractive

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOn = intent.action == Intent.ACTION_SCREEN_ON
            update()
        }
    }

    fun start() {
        if (!supported) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, service.getString(R.string.status_chip), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(service, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun stop() {
        if (!supported) return
        scope.cancel()
        service.unregisterReceiver(screen)
        manager.cancel(NOTIFICATION)
    }

    fun update() {
        if (!supported) return
        val next = capture()
        if (next == frame) return
        frame = next
        ticker?.cancel()
        if (!next.playing) {
            shown = null
            manager.cancel(NOTIFICATION)
        } else if (screenOn) {
            ticker = scope.launch { scroll(next) }
        }
    }

    private fun capture() = Frame(
        playing = Playback.playing,
        title = Playback.title,
        artist = Playback.artist,
        screenOn = screenOn,
    )

    private suspend fun scroll(current: Frame) {
        val marquee = Marquee(headline(current), CHIP_SYMBOLS)
        var step = 0
        while (true) {
            post(current, marquee.frame(step))
            if (!marquee.scrolls) return
            delay(if (step == 0) HOLD_MILLIS else STEP_MILLIS)
            step = (step + 1) % marquee.steps
        }
    }

    private fun headline(current: Frame): String =
        listOfNotNull(current.artist, current.title)
            .filter(String::isNotBlank)
            .joinToString(TITLE_SEPARATOR)
            .ifEmpty { service.getString(R.string.app_name) }

    private fun post(current: Frame, window: String) {
        if (shown == current to window) return
        shown = current to window
        manager.notify(NOTIFICATION, build(current, window))
    }

    @SuppressLint("NewApi")
    private fun build(current: Frame, window: String): Notification {
        val open = PendingIntent.getActivity(
            service,
            0,
            Intent(service, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(service, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(current.title ?: service.getString(R.string.app_name))
            .setContentText(current.artist)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(window)
            .setShowWhen(false)
            .build()
    }

    private companion object {
        @SuppressLint("NewApi")
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
            Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1
    }
}
