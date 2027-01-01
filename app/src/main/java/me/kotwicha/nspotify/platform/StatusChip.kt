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
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.kotwicha.nspotify.MainActivity
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.lyrics.Caption
import me.kotwicha.nspotify.lyrics.Captions
import me.kotwicha.nspotify.lyrics.LyricLine
import me.kotwicha.nspotify.lyrics.lyricsLibrary
import me.kotwicha.nspotify.model.Now
import kotlin.math.abs

private const val CHANNEL = "chip"
private const val NOTIFICATION = 3
private const val MIN_GAP_MILLIS = 350L
private const val TIMER_DRIFT_MILLIS = 1500L

private sealed interface Display {
    data object Timer : Display

    data object Blank : Display

    data class Words(val caption: Caption) : Display
}

private data class Frame(
    val playing: Boolean,
    val now: Now?,
    val offlinePosition: Long?,
    val title: String?,
    val artist: String?,
    val screenOn: Boolean,
) {
    val uri get() = now?.uri

    fun elapsed() = now?.positionNow() ?: offlinePosition ?: 0L
}

class StatusChip(private val service: Service) {
    private val manager = service.getSystemService(NotificationManager::class.java)
    private val power = service.getSystemService(PowerManager::class.java)
    private val scope = MainScope()
    private var ticker: Job? = null
    private var frame: Frame? = null
    private var shown: Pair<Frame, Display>? = null
    private var shownBase = 0L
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
        scope.launch { snapshotFlow { Spotify.now }.collect { update() } }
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
            ticker = scope.launch { show(next) }
        }
    }

    private fun capture(): Frame {
        val offline = Playback.offline
        return Frame(
            playing = Playback.playing,
            now = Spotify.now.takeUnless { offline },
            offlinePosition = if (offline) (Playback.position * 1000).toLong() else null,
            title = Playback.title,
            artist = Playback.artist,
            screenOn = screenOn,
        )
    }

    private suspend fun show(current: Frame) {
        val uri = current.uri
        val now = current.now
        if (uri == null || now == null) return post(current, Display.Timer)
        val lines = lyricsLibrary.cached(uri) ?: run {
            post(current, Display.Timer)
            fetch(uri)
        }
        val captions = Captions.of(lines)
        if (captions.isEmpty) return post(current, Display.Timer)
        while (true) {
            val position = now.positionNow()
            post(current, captions.at(position)?.let(Display::Words) ?: Display.Blank)
            val change = captions.nextChange(position) ?: return
            delay(maxOf(change - position, MIN_GAP_MILLIS))
        }
    }

    private suspend fun fetch(uri: String): List<LyricLine> = try {
        lyricsLibrary.linesOf(uri)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        emptyList()
    }

    private fun post(current: Frame, display: Display) {
        val base = System.currentTimeMillis() - current.elapsed()
        val previous = shown
        val sameTimer = display == Display.Timer && previous?.second == Display.Timer &&
            previous.first.title == current.title && previous.first.artist == current.artist &&
            abs(base - shownBase) < TIMER_DRIFT_MILLIS
        if (sameTimer || (previous != null && previous.first == current && previous.second == display)) return
        shown = current to display
        shownBase = base
        manager.notify(NOTIFICATION, build(current, display, base))
    }

    @SuppressLint("NewApi")
    private fun build(current: Frame, display: Display, base: Long): Notification {
        val open = PendingIntent.getActivity(
            service,
            0,
            Intent(service, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(service, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(current.title ?: service.getString(R.string.app_name))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setRequestPromotedOngoing(true)
        when (display) {
            is Display.Words -> builder
                .setContentText(display.caption.line)
                .setShortCriticalText(display.caption.text)
                .setShowWhen(false)
            Display.Blank -> builder.setContentText(current.artist).setShowWhen(false)
            Display.Timer -> builder
                .setContentText(current.artist)
                .setUsesChronometer(true)
                .setWhen(base)
                .setShowWhen(true)
        }
        return builder.build()
    }

    private companion object {
        @SuppressLint("NewApi")
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
            Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1
    }
}
