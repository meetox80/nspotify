package me.kotwicha.nspotify.system

import me.kotwicha.nspotify.host.Preferences
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.Variant

private const val PATH = "/org/mpris/MediaPlayer2"
private const val ROOT = "org.mpris.MediaPlayer2"
private const val PLAYER = "org.mpris.MediaPlayer2.Player"
private const val JUMP_MICROS = 1_500_000L

data class NowPlayingInfo(
    val id: String,
    val title: String,
    val artists: List<String>,
    val art: String?,
    val length: Long,
    val position: Long,
    val playing: Boolean,
    val at: Long = System.nanoTime(),
) {
    fun positionNow(): Long {
        val elapsed = if (playing) (System.nanoTime() - at) / 1000 else 0
        return (position + elapsed).coerceIn(0, length.coerceAtLeast(0))
    }
}

interface Controls {
    fun play()
    fun pause()
    fun toggle()
    fun next()
    fun previous()
    fun seekTo(micros: Long)
    fun raise()
    fun quit()
    fun open(uri: String)
}

@DBusInterfaceName(ROOT)
interface MediaPlayer2 : DBusInterface {
    fun Raise()
    fun Quit()
}

@DBusInterfaceName(PLAYER)
interface MediaPlayer2Player : DBusInterface {
    fun Next()
    fun Previous()
    fun Pause()
    fun PlayPause()
    fun Stop()
    fun Play()
    fun Seek(offset: Long)
    fun SetPosition(track: DBusPath, position: Long)
    fun OpenUri(uri: String)

    class Seeked(path: String, val position: Long) : DBusSignal(path, position)
}

class Mpris private constructor(private val controls: Controls) : MediaPlayer2, MediaPlayer2Player, Properties {
    private var connection: DBusConnection? = null

    @Volatile
    private var info: NowPlayingInfo? = null

    fun publish(next: NowPlayingInfo?) {
        val bus = connection ?: return
        val previous = info
        info = next
        val changed = mutableMapOf<String, Variant<*>>()
        if (previous?.copy(position = 0, playing = false, at = 0) != next?.copy(position = 0, playing = false, at = 0)) {
            changed["Metadata"] = metadata()
        }
        if (previous == null || next == null || previous.playing != next.playing) changed["PlaybackStatus"] = status()
        if ((previous == null) != (next == null)) {
            listOf("CanPlay", "CanPause", "CanGoNext", "CanGoPrevious", "CanSeek").forEach { changed[it] = Variant(next != null) }
        }
        if (changed.isNotEmpty()) bus.sendMessage(Properties.PropertiesChanged(PATH, PLAYER, changed, emptyList()))
        if (previous != null && next != null && previous.id == next.id &&
            kotlin.math.abs(next.positionNow() - previous.positionNow()) > JUMP_MICROS
        ) {
            bus.sendMessage(MediaPlayer2Player.Seeked(PATH, next.positionNow()))
        }
    }

    private fun track(id: String) = DBusPath("/me/kotwicha/nspotify/track/" + id.replace(Regex("[^A-Za-z0-9]"), "_"))

    private fun metadata(): Variant<*> {
        val current = info
        val map = mutableMapOf<String, Variant<*>>()
        if (current != null) {
            map["mpris:trackid"] = Variant(track(current.id))
            map["mpris:length"] = Variant(current.length)
            map["xesam:title"] = Variant(current.title)
            map["xesam:artist"] = Variant(current.artists, "as")
            current.art?.let { map["mpris:artUrl"] = Variant(it) }
        }
        return Variant(map, "a{sv}")
    }

    private fun status(): Variant<*> = Variant(
        when (info?.playing) {
            true -> "Playing"
            false -> "Paused"
            null -> "Stopped"
        },
    )

    private fun properties(name: String): Map<String, Variant<*>> = when (name) {
        ROOT -> mapOf(
            "CanQuit" to Variant(true),
            "CanRaise" to Variant(true),
            "HasTrackList" to Variant(false),
            "Identity" to Variant("nspotify"),
            "DesktopEntry" to Variant("nspotify"),
            "SupportedUriSchemes" to Variant(listOf("spotify"), "as"),
            "SupportedMimeTypes" to Variant(emptyList<String>(), "as"),
        )
        PLAYER -> mapOf(
            "PlaybackStatus" to status(),
            "Metadata" to metadata(),
            "Position" to Variant(info?.positionNow() ?: 0L),
            "Rate" to Variant(1.0),
            "MinimumRate" to Variant(1.0),
            "MaximumRate" to Variant(1.0),
            "Volume" to Variant(1.0),
            "CanGoNext" to Variant(info != null),
            "CanGoPrevious" to Variant(info != null),
            "CanPlay" to Variant(info != null),
            "CanPause" to Variant(info != null),
            "CanSeek" to Variant(info != null),
            "CanControl" to Variant(true),
        )
        else -> emptyMap()
    }

    @Suppress("UNCHECKED_CAST")
    override fun <A : Any?> Get(interfaceName: String, propertyName: String): A =
        properties(interfaceName).getValue(propertyName) as A

    override fun <A : Any?> Set(interfaceName: String, propertyName: String, value: A) = Unit

    override fun GetAll(interfaceName: String): Map<String, Variant<*>> = properties(interfaceName)

    override fun getObjectPath() = PATH

    override fun Raise() = controls.raise()

    override fun Quit() = controls.quit()

    override fun Next() = controls.next()

    override fun Previous() = controls.previous()

    override fun Pause() {
        if (Preferences.bluetoothPause) controls.pause()
    }

    override fun PlayPause() = controls.toggle()

    override fun Stop() = controls.pause()

    override fun Play() = controls.play()

    override fun Seek(offset: Long) {
        val current = info ?: return
        controls.seekTo(current.positionNow() + offset)
    }

    override fun SetPosition(track: DBusPath, position: Long) {
        val current = info ?: return
        if (track.path == track(current.id).path) controls.seekTo(position)
    }

    override fun OpenUri(uri: String) = controls.open(uri)

    companion object {
        fun start(controls: Controls): Mpris {
            val service = Mpris(controls)
            runCatching {
                val bus = DBusConnectionBuilder.forSessionBus().build()
                bus.exportObject(PATH, service)
                bus.requestBusName("$ROOT.nspotify")
                service.connection = bus
            }.onFailure { System.err.println("nspotify: media keys unavailable: ${it.message}") }
            return service
        }
    }
}
