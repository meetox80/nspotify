package me.kotwicha.nspotify.platform

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.playback.Offline
import org.json.JSONObject
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.MediaSession

private const val GAP_MILLIS = 60_000L

@SuppressLint("StaticFieldLeak")
object Playback : MediaSession.Delegate {
    private var context: Context? = null
    private var owner: GeckoSession? = null
    private var media: MediaSession? = null
    private var service: PlaybackService? = null
    private var starting = false
    private var focus: AudioFocusRequest? = null
    private var resumeOnFocus = false
    private var noisyRegistered = false
    private val handler = Handler(Looper.getMainLooper())
    private val expire = Runnable { end() }
    private var gap = false
    private var pauseNext = false

    var title: String? = null
        private set
    var artist: String? = null
        private set
    var album: String? = null
        private set
    var artwork: Bitmap? = null
        private set
    var playing = false
        private set
    var duration = 0.0
        private set
    var position = 0.0
        private set
    var rate = 1.0
        private set
    var features = 0L
        private set

    private var local = false

    val offline get() = local

    val active get() = local || gap || media != null

    fun init(appContext: Context) {
        context = appContext.applicationContext
    }

    fun play() {
        when {
            local -> Offline.resume()
            gap -> pauseInGap(false)
            else -> media?.play()
        }
    }

    fun pause() {
        resumeOnFocus = false
        when {
            local -> Offline.pause()
            gap -> pauseInGap(true)
            else -> media?.pause()
        }
    }

    private fun pauseInGap(paused: Boolean) {
        pauseNext = paused
        playing = !paused
        Browser.refresh()
        service?.update()
    }

    fun next() {
        if (local) Offline.next() else media?.nextTrack()
    }

    fun previous() {
        if (local) Offline.previous() else media?.previousTrack()
    }

    fun seekTo(seconds: Double) {
        if (local) Offline.seek((seconds * 1000).toLong()) else media?.seekTo(seconds, false)
    }

    fun showLocal(title: String, artist: String, artwork: Bitmap?, duration: Double, position: Double, playing: Boolean) {
        closeGap()
        local = true
        this.title = title
        this.artist = artist
        this.album = null
        this.artwork = artwork
        this.duration = duration
        this.position = position
        this.playing = playing
        rate = 1.0
        features = MediaSession.Feature.NEXT_TRACK or MediaSession.Feature.PREVIOUS_TRACK or MediaSession.Feature.SEEK_TO
        if (playing) {
            requestFocus()
            listenForNoisy()
            startService()
        } else {
            service?.update()
        }
    }

    fun endLocal() {
        if (!local) return
        local = false
        end()
    }

    private fun startService() {
        val app = context ?: return
        val running = service
        if (running != null) {
            running.update()
        } else if (!starting) {
            starting = true
            try {
                app.startForegroundService(Intent(app, PlaybackService::class.java))
            } catch (error: IllegalStateException) {
                starting = false
                Log.w("nspotify", "Playback service not allowed", error)
            }
        }
    }

    fun attach(playbackService: PlaybackService) {
        service = playbackService
        starting = false
    }

    fun detach(playbackService: PlaybackService) {
        if (service === playbackService) service = null
        starting = false
    }

    fun forget(session: GeckoSession) {
        if (!local && owner === session) end()
    }

    override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
        adopt(session, mediaSession)
    }

    override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
        if (!local && media === mediaSession) openGap()
    }

    override fun onMetadata(session: GeckoSession, mediaSession: MediaSession, meta: MediaSession.Metadata) {
        if (local) return
        adopt(session, mediaSession)
        title = meta.title
        artist = meta.artist
        album = meta.album
        artwork = null
        val image = meta.artwork
        if (image != null) {
            val expected = meta.title
            image.getBitmap(512).accept(
                { bitmap ->
                    if (title == expected) {
                        artwork = bitmap
                        service?.update()
                    }
                },
                { error -> Log.w("nspotify", "No artwork", error) },
            )
        }
        service?.update()
    }

    override fun onFeatures(session: GeckoSession, mediaSession: MediaSession, features: Long) {
        if (local) return
        adopt(session, mediaSession)
        this.features = features
        service?.update()
    }

    override fun onPositionState(
        session: GeckoSession,
        mediaSession: MediaSession,
        state: MediaSession.PositionState,
    ) {
        if (local) return
        adopt(session, mediaSession)
        duration = state.duration
        position = state.position
        rate = state.playbackRate
        service?.update()
    }

    override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
        if (local) return
        adopt(session, mediaSession)
        val pause = pauseNext
        closeGap()
        if (pause) {
            mediaSession.pause()
            return
        }
        playing = true
        resumeOnFocus = false
        sounding(true)
        Browser.refresh()
        requestFocus()
        listenForNoisy()
        startService()
    }

    override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
        if (local || media !== mediaSession) return
        playing = false
        sounding(false)
        Browser.refresh()
        service?.update()
    }

    override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
        if (!local && media === mediaSession) openGap()
    }

    private fun openGap() {
        if (service == null && !starting) {
            end()
            return
        }
        media = null
        gap = true
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, GAP_MILLIS)
    }

    private fun closeGap() {
        handler.removeCallbacks(expire)
        gap = false
        pauseNext = false
    }

    private fun adopt(session: GeckoSession, mediaSession: MediaSession) {
        handler.removeCallbacks(expire)
        owner = session
        media = mediaSession
    }

    private fun sounding(on: Boolean) = Spotify.send("sounding", JSONObject().put("on", on))

    private fun end() {
        closeGap()
        sounding(false)
        owner = null
        media = null
        playing = false
        title = null
        artist = null
        album = null
        artwork = null
        duration = 0.0
        position = 0.0
        features = 0L
        Browser.refresh()
        abandonFocus()
        ignoreNoisy()
        service?.stop()
    }

    private fun audioManager() = context?.getSystemService(AudioManager::class.java)

    private fun requestFocus() {
        if (focus != null) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener(::onFocusChange)
            .build()
        if (audioManager()?.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focus = request
        } else {
            pause()
        }
    }

    private fun abandonFocus() {
        focus?.let { audioManager()?.abandonAudioFocusRequest(it) }
        focus = null
        resumeOnFocus = false
    }

    private fun onFocusChange(change: Int) {
        val current = media.takeUnless { local }
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                current?.notifySystemAudioFocusChange(MediaSession.SYSTEM_AUDIO_FOCUS_PERMANENT_LOSS)
                abandonFocus()
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val resume = playing
                current?.notifySystemAudioFocusChange(MediaSession.SYSTEM_AUDIO_FOCUS_TRANSIENT_LOSS)
                pause()
                resumeOnFocus = resume
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                current?.notifySystemAudioFocusChange(MediaSession.SYSTEM_AUDIO_FOCUS_GAIN)
                if (resumeOnFocus) play()
                resumeOnFocus = false
            }
        }
    }

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pause()
    }

    private fun listenForNoisy() {
        if (noisyRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        context?.registerReceiver(noisy, filter) ?: return
        noisyRegistered = true
    }

    private fun ignoreNoisy() {
        if (!noisyRegistered) return
        context?.unregisterReceiver(noisy)
        noisyRegistered = false
    }
}
