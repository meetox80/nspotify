package me.kotwicha.nspotify

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import me.kotwicha.nspotify.bridge.Spotify
import me.kotwicha.nspotify.download.Downloads
import me.kotwicha.nspotify.platform.Browser
import me.kotwicha.nspotify.platform.BrowserHost
import me.kotwicha.nspotify.platform.Network
import me.kotwicha.nspotify.platform.Page
import me.kotwicha.nspotify.platform.Prompts
import me.kotwicha.nspotify.ui.navigation.Nav
import me.kotwicha.nspotify.ui.screen.App
import org.mozilla.geckoview.GeckoView

private const val ACTION_UBLOCK = "me.kotwicha.nspotify.UBLOCK"
private val LINKABLE = setOf("track", "album", "artist", "playlist", "show", "episode")

class MainActivity : ComponentActivity(), BrowserHost {
    private lateinit var view: GeckoView
    private lateinit var native: ComposeView
    private val prompts = Prompts(this)

    override val promptDelegate get() = prompts

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        view = GeckoView(this)
        view.coverUntilFirstPaint(getColor(R.color.background))
        view.setAutofillEnabled(true)
        native = ComposeView(this)
        val web = FrameLayout(this)
        web.addView(view)
        val root = FrameLayout(this)
        root.addView(web)
        root.addView(native)
        ViewCompat.setOnApplyWindowInsetsListener(web) { target, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            target.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
        native.setContent {
            App()
            LaunchedEffect(Unit) {
                snapshotFlow { webVisible() to (Spotify.signedIn != true || !Spotify.ready) }.collect { (web, loading) ->
                    native.visibility = if (web) View.GONE else View.VISIBLE
                    Browser.render(web || loading)
                }
            }
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = back()
            },
        )
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }

        Downloads.start(this)
        Network.start(this)
        Browser.start(this)
        Browser.host = this
        if (savedInstanceState == null) handle(intent)
    }

    override fun onStart() {
        super.onStart()
        Browser.attend(true)
    }

    override fun onStop() {
        Browser.attend(false)
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.action == ACTION_UBLOCK) Browser.openUblockSettings()
        if (intent.action == Intent.ACTION_VIEW) intent.data?.let(::spotifyUri)?.let(Nav::link)
    }

    private fun spotifyUri(link: Uri): String? {
        if (link.scheme == "spotify") return link.toString()
        val parts = link.pathSegments.filterNot { it.startsWith("intl-") }
        if (parts.size < 2 || parts[0] !in LINKABLE) return null
        return "spotify:${parts[0]}:${parts[1]}"
    }

    private fun webVisible(): Boolean =
        Network.online && (Spotify.foreignPage || Spotify.webRequested || Spotify.form?.captcha == true)

    private fun back() {
        Snapshot.sendApplyNotifications()
        val handled = if (webVisible()) {
            Browser.goBack() || Spotify.webRequested.also { Spotify.webRequested = false }
        } else {
            Nav.back()
        }
        if (!handled) moveTaskToBack(true)
    }

    override fun show(page: Page) {
        if (view.session !== page.session) {
            view.releaseSession()
            view.setSession(page.session)
        }
        Browser.refresh()
        applyFullScreen(page.fullScreen)
    }

    override fun applyFullScreen(enabled: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enabled) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onDestroy() {
        if (Browser.host === this) Browser.host = null
        view.releaseSession()
        super.onDestroy()
    }
}
