package me.kotwicha.nspotify.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import me.kotwicha.nspotify.MainActivity
import me.kotwicha.nspotify.R
import org.mozilla.geckoview.MediaSession.Feature
import kotlin.math.abs

private const val CHANNEL = "playback"
private const val NOTIFICATION = 1
private const val DRIFT_MILLIS = 1000L
private const val PLAY = "me.kotwicha.nspotify.PLAY"
private const val PAUSE = "me.kotwicha.nspotify.PAUSE"
private const val NEXT = "me.kotwicha.nspotify.NEXT"
private const val PREVIOUS = "me.kotwicha.nspotify.PREVIOUS"

class PlaybackService : Service() {
    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var chip: StatusChip
    private var shownMetadata: List<Any?>? = null
    private var shownNotification: List<Any?>? = null
    private var shownState: List<Any?>? = null
    private var shownPosition = 0L
    private var shownAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.playback), NotificationManager.IMPORTANCE_LOW),
        )
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nspotify:playback")
        wakeLock.setReferenceCounted(false)
        session = MediaSession(this, "nspotify")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = Playback.play()
            override fun onPause() = Playback.pause()
            override fun onStop() = Playback.pause()
            override fun onSkipToNext() = Playback.next()
            override fun onSkipToPrevious() = Playback.previous()
            override fun onSeekTo(pos: Long) = Playback.seekTo(pos / 1000.0)
        })
        session.isActive = true
        chip = StatusChip(this).also { it.start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (!Playback.active) {
            stop()
            return START_NOT_STICKY
        }
        Playback.attach(this)
        when (intent?.action) {
            PLAY -> Playback.play()
            PAUSE -> Playback.pause()
            NEXT -> Playback.next()
            PREVIOUS -> Playback.previous()
        }
        update()
        return START_NOT_STICKY
    }

    fun update() {
        if (Playback.playing != wakeLock.isHeld) {
            if (Playback.playing) wakeLock.acquire() else wakeLock.release()
        }
        updateMetadata()
        updateState()
        chip.update()
        val content = listOf(Playback.title, Playback.artist, Playback.artwork, Playback.playing, Playback.features)
        if (content == shownNotification) return
        shownNotification = content
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification())
    }

    private fun updateMetadata() {
        val content = listOf(Playback.title, Playback.artist, Playback.album, Playback.artwork, Playback.duration)
        if (content == shownMetadata) return
        shownMetadata = content
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, Playback.title ?: getString(R.string.app_name))
            .putString(MediaMetadata.METADATA_KEY_ARTIST, Playback.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, Playback.album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, millis(Playback.duration) ?: -1L)
        Playback.artwork?.let { metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
        session.setMetadata(metadata.build())
    }

    private fun updateState() {
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (has(Feature.NEXT_TRACK)) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (has(Feature.PREVIOUS_TRACK)) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (has(Feature.SEEK_TO)) actions = actions or PlaybackState.ACTION_SEEK_TO
        val state = if (Playback.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val speed = if (Playback.playing) Playback.rate.toFloat() else 0f
        val position = millis(Playback.position) ?: 0L
        val now = SystemClock.elapsedRealtime()
        val content = listOf(actions, state, speed, shownMetadata)
        val expected = shownPosition + ((now - shownAt) * speed).toLong()
        if (content == shownState && abs(position - expected) < DRIFT_MILLIS) return
        shownState = content
        shownPosition = position
        shownAt = now
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(state, position, speed, now)
                .build(),
        )
    }

    fun stop() {
        Playback.detach(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Playback.pause()
        stop()
    }

    override fun onDestroy() {
        Playback.detach(this)
        wakeLock.release()
        chip.stop()
        session.release()
        super.onDestroy()
    }

    private fun has(feature: Long) = Playback.features and feature != 0L

    private fun millis(seconds: Double): Long? =
        if (seconds.isFinite() && seconds > 0) (seconds * 1000).toLong() else null

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val actions = buildList {
            if (has(Feature.PREVIOUS_TRACK)) add(action(R.drawable.ic_previous, R.string.previous, PREVIOUS))
            if (Playback.playing) {
                add(action(R.drawable.ic_pause, R.string.pause, PAUSE))
            } else {
                add(action(R.drawable.ic_play, R.string.play, PLAY))
            }
            if (has(Feature.NEXT_TRACK)) add(action(R.drawable.ic_next, R.string.next, NEXT))
        }
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Playback.title ?: getString(R.string.app_name))
            .setContentText(Playback.artist)
            .setLargeIcon(Playback.artwork)
            .setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(Playback.playing)
            .setOnlyAlertOnce(true)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(*IntArray(actions.size) { it }),
            )
        actions.forEach { builder.addAction(it) }
        return builder.build()
    }

    private fun action(icon: Int, label: Int, name: String): Notification.Action {
        val intent = PendingIntent.getForegroundService(
            this,
            name.hashCode(),
            Intent(this, PlaybackService::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label), intent).build()
    }
}
