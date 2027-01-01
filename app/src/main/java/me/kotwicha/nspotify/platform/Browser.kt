package me.kotwicha.nspotify.platform

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.text.TextUtils
import android.util.Log
import me.kotwicha.nspotify.BuildConfig
import me.kotwicha.nspotify.R
import me.kotwicha.nspotify.bridge.Spotify
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebRequestError

private const val HOME = "https://open.spotify.com/"
private const val UBLOCK_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"
private const val UBLOCK_ID = "uBlock0@raymondhill.net"
private const val BRIDGE_URI = "resource://android/assets/bridge/"
private const val LOGIN = "https://accounts.spotify.com/en/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
private val OWN_HOSTS = setOf("open.spotify.com", "accounts.spotify.com", "challenge.spotify.com")

class Page(val session: GeckoSession) {
    var canGoBack = false
    var fullScreen = false
    var url = HOME
}

interface BrowserHost {
    val promptDelegate: GeckoSession.PromptDelegate
    fun show(page: Page)
    fun applyFullScreen(enabled: Boolean)
}

@SuppressLint("StaticFieldLeak")
object Browser {
    private lateinit var context: Context
    private lateinit var runtime: GeckoRuntime
    private var ublock: WebExtension? = null
    private var ublockRequested = false
    private var ublockPending = false
    private val pages = mutableListOf<Page>()

    private var visible = false
    private var onScreen = true

    var host: BrowserHost? = null
        set(value) {
            field = value
            if (value != null) {
                pages.forEach { it.session.promptDelegate = value.promptDelegate }
                pages.lastOrNull()?.let(value::show)
            }
        }

    fun start(appContext: Context) {
        if (::runtime.isInitialized) return
        context = appContext.applicationContext
        Playback.init(context)
        runtime = GeckoRuntime.create(
            context,
            GeckoRuntimeSettings.Builder().remoteDebuggingEnabled(BuildConfig.DEBUG).build(),
        )
        val main = createPage()
        main.session.open(runtime)
        runtime.webExtensionController.promptDelegate = installer
        runtime.webExtensionController.list().accept(
            { extensions ->
                val installed = extensions?.firstOrNull { it.id == UBLOCK_ID && !it.isBuiltIn }
                if (installed == null) {
                    installUblock { installBridge(main) }
                } else {
                    useUblock(installed)
                    installBridge(main)
                    updateUblock(installed)
                }
            },
            { error ->
                Log.e("nspotify", "Extensions failed to load", error)
                installBridge(main)
            },
        )
    }

    private fun installUblock(then: () -> Unit) {
        ublockPending = true
        runtime.webExtensionController.install(UBLOCK_URL).accept(
            { extension ->
                ublockPending = false
                extension?.let(::useUblock)
                then()
            },
            { error ->
                ublockPending = false
                Log.e("nspotify", "uBlock Origin failed to install", error)
                then()
            },
        )
    }

    private fun updateUblock(installed: WebExtension) {
        runtime.webExtensionController.update(installed).accept(
            { extension -> extension?.let(::useUblock) },
            { error -> Log.e("nspotify", "uBlock Origin failed to update", error) },
        )
    }

    private fun useUblock(extension: WebExtension) {
        ublock = extension
        attachTabDelegate(extension)
        if (ublockRequested) openUblockSettings()
    }

    fun ensureUblock() {
        if (ublock == null && !ublockPending) installUblock(::reload)
    }

    private val installer = object : WebExtensionController.PromptDelegate {
        override fun onInstallPromptRequest(
            extension: WebExtension,
            permissions: Array<String>,
            origins: Array<String>,
            dataCollectionPermissions: Array<String>,
        ): GeckoResult<WebExtension.PermissionPromptResponse> =
            GeckoResult.fromValue(WebExtension.PermissionPromptResponse(extension.id == UBLOCK_ID, false, false))

        override fun onUpdatePrompt(
            extension: WebExtension,
            newPermissions: Array<String>,
            newOrigins: Array<String>,
            newDataCollectionPermissions: Array<String>,
        ): GeckoResult<AllowOrDeny> =
            GeckoResult.fromValue(if (extension.id == UBLOCK_ID) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
    }

    private fun installBridge(main: Page) {
        runtime.webExtensionController.installBuiltIn(BRIDGE_URI).accept(
            { extension ->
                extension?.let(Spotify::attach)
                main.session.loadUri(HOME)
            },
            { error ->
                Log.e("nspotify", "Bridge failed to install", error)
                main.session.loadUri(HOME)
            },
        )
    }

    fun attend(shown: Boolean) {
        if (visible == shown) return
        visible = shown
        refresh()
        Spotify.send("watch", JSONObject().put("on", shown))
    }

    fun render(web: Boolean) {
        onScreen = web
        refresh()
    }

    fun refresh() {
        val priority = if (visible || Playback.playing) GeckoSession.PRIORITY_HIGH else GeckoSession.PRIORITY_DEFAULT
        pages.forEach { page ->
            page.session.setActive(visible && onScreen && page === pages.lastOrNull())
            page.session.setPriorityHint(priority)
        }
    }

    val foreignPage: Boolean
        get() = pages.size > 1 || pages.firstOrNull()?.url?.let(::isForeign) == true

    private fun isForeign(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        return Uri.parse(url).host !in OWN_HOSTS
    }

    fun signIn() {
        pages.firstOrNull()?.session?.loadUri(LOGIN)
    }

    fun reload() {
        Spotify.ready = false
        pages.firstOrNull()?.session?.reload()
    }

    fun signOut() {
        pages.firstOrNull()?.session?.loadUri("https://accounts.spotify.com/logout")
    }

    fun openUblockSettings() {
        val url = ublock?.metaData?.optionsPageUrl
        if (url == null) {
            ublockRequested = true
            return
        }
        ublockRequested = false
        if (pages.last().url.startsWith(url)) return
        val page = createPage()
        page.url = url
        page.session.open(runtime)
        page.session.loadUri(url)
        host?.show(page)
    }

    fun goBack(): Boolean {
        val page = pages.lastOrNull() ?: return false
        return when {
            page.fullScreen -> {
                page.session.exitFullScreen()
                true
            }
            page.canGoBack -> {
                page.session.goBack()
                true
            }
            pages.size > 1 -> {
                close(page)
                true
            }
            else -> false
        }
    }

    private fun close(page: Page) {
        val wasTop = pages.lastOrNull() === page
        if (!pages.remove(page)) return
        Playback.forget(page.session)
        if (wasTop) pages.lastOrNull()?.let { host?.show(it) }
        page.session.close()
        Spotify.pagesChanged()
    }

    private fun attachTabDelegate(extension: WebExtension) {
        extension.tabDelegate = object : WebExtension.TabDelegate {
            override fun onNewTab(
                source: WebExtension,
                createDetails: WebExtension.CreateTabDetails,
            ): GeckoResult<GeckoSession> {
                val page = createPage()
                host?.show(page)
                return GeckoResult.fromValue(page.session)
            }
        }
    }

    private fun createPage(): Page {
        val session = GeckoSession(
            GeckoSessionSettings.Builder()
                .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
                .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .suspendMediaWhenInactive(false)
                .build(),
        )
        val page = Page(session)
        session.permissionDelegate = permissions
        session.navigationDelegate = navigation(page)
        session.contentDelegate = content(page)
        session.mediaSessionDelegate = Playback
        session.promptDelegate = host?.promptDelegate
        pages.add(page)
        Spotify.pagesChanged()
        return page
    }

    private val permissions = object : PermissionDelegate {
        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: ContentPermission,
        ): GeckoResult<Int> {
            val allowed = when (perm.permission) {
                PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
                PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                -> true
                else -> false
            }
            return GeckoResult.fromValue(
                if (allowed) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY,
            )
        }
    }

    private fun navigation(page: Page) = object : GeckoSession.NavigationDelegate {
        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            page.canGoBack = canGoBack
        }

        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: List<ContentPermission>,
            hasUserGesture: Boolean,
        ) {
            if (url != null) page.url = url
            Spotify.pagesChanged()
        }

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny> {
            val scheme = request.uri.substringBefore(':').lowercase()
            val web = scheme in setOf("http", "https", "about", "data", "blob", "moz-extension")
            return GeckoResult.fromValue(if (web) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
            val popup = createPage()
            popup.url = uri
            host?.show(popup)
            return GeckoResult.fromValue(popup.session)
        }

        override fun onLoadError(
            session: GeckoSession,
            uri: String?,
            error: WebRequestError,
        ): GeckoResult<String> = GeckoResult.fromValue(errorPage(uri ?: HOME))
    }

    private fun content(page: Page) = object : GeckoSession.ContentDelegate {
        override fun onCloseRequest(session: GeckoSession) {
            if (pages.size > 1) close(page)
        }

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            page.fullScreen = fullScreen
            host?.applyFullScreen(fullScreen)
        }

        override fun onCrash(session: GeckoSession) = restore(page)

        override fun onKill(session: GeckoSession) = restore(page)
    }

    private fun restore(page: Page) {
        Playback.forget(page.session)
        Spotify.ready = false
        page.canGoBack = false
        page.session.open(runtime)
        page.session.loadUri(page.url)
        if (pages.lastOrNull() === page) host?.show(page)
    }

    private fun errorPage(uri: String): String {
        val href = TextUtils.htmlEncode(uri)
        val html = """<!doctype html><meta name="viewport" content="width=device-width">
            <body style="background:#121212;color:#fff;font-family:sans-serif;text-align:center;padding-top:40vh">
            <p>${context.getString(R.string.load_failed)}</p>
            <a style="color:#a99cff" href="$href">${context.getString(R.string.retry)}</a>"""
        return "data:text/html;charset=utf-8," + Uri.encode(html)
    }
}
