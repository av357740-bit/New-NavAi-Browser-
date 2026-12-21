package com.jestk.browser.engine

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import androidx.webkit.UserAgentMetadata
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.domain.model.WebPrefs
import com.jestk.browser.domain.model.Workspace
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** PRO-444: the pool gives every WebView the switches of its tab's workspace. */
@RunWith(RobolectricTestRunner::class)
class WorkspaceWebPrefsTest {
    private lateinit var activity: Activity
    private lateinit var pool: WebViewPool

    private val desktopNoJs = WebPrefs(javaScript = false, desktopUa = true)

    @Before
    fun setUp() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        pool = WebViewPool(appContext)
    }

    @After
    fun tearDown() {
        SiteZoomStore.shared.clearIncognitoZoom()
        PageDesktopOverrides.clearAll()
        pool.clearAll()
        WebViewStateStore.deleteAll()
    }

    private fun mobileUa(): String = UserAgentSanitizer.sanitize(WebView(activity).settings.userAgentString)

    private fun assertDesktopWithoutJs(webView: WebView) {
        assertThat(webView.settings.javaScriptEnabled).isFalse()
        assertThat(webView.settings.userAgentString).isEqualTo(UserAgentSanitizer.desktop(mobileUa()))
        assertThat(webView.settings.userAgentString).contains("X11; Linux x86_64")
    }

    @Test
    fun desktopUserAgentIsChromeOnLinux() {
        val mobile = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/130.0.0.0 Mobile Safari/537.36"

        assertThat(UserAgentSanitizer.desktop(mobile)).isEqualTo(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36",
        )
    }

    @Test
    fun newWebViewGetsTheValues() {
        assertDesktopWithoutJs(pool.getOrCreateWebView("t", activity, webPrefs = desktopNoJs))
    }

    @Test
    fun defaultValuesKeepTheMobileUserAgentByteForByte() {
        val webView = pool.getOrCreateWebView("t", activity, webPrefs = WebPrefs())

        assertThat(webView.settings.javaScriptEnabled).isTrue()
        assertThat(webView.settings.userAgentString).isEqualTo(mobileUa())

        pool.getOrCreateWebView("t", activity, webPrefs = desktopNoJs)
        pool.getOrCreateWebView("t", activity, webPrefs = WebPrefs())

        assertThat(webView.settings.javaScriptEnabled).isTrue()
        assertThat(webView.settings.userAgentString).isEqualTo(mobileUa())
    }

    @Test
    fun adoptedSpareGetsTheValues() {
        var built = 0
        pool.isUserAgentMetadataSupported = { true }
        pool.userAgentMetadataGetter = { built++; null }
        pool.userAgentMetadataApplier = { _, _ -> }
        pool.warmUp(activity, "work")
        // Robolectric runs idle handlers only after it has dispatched a message.
        Handler(Looper.getMainLooper()).post {}
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(built).isEqualTo(1)

        val webView = pool.getOrCreateWebView("t", activity, profileName = "work", webPrefs = desktopNoJs)

        assertThat(built).isEqualTo(1)
        assertDesktopWithoutJs(webView)
    }

    @Test
    fun popupGetsTheValuesOfItsOpenersWorkspace() {
        WindowTransportHandler.gate = WindowTransportHandler.newGate()
        val transport = WebView(activity).WebViewTransport()
        val message = Handler(Looper.getMainLooper()).obtainMessage().also { it.obj = transport }

        WindowTransportHandler.handleCreateWindow(
            resultMsg = message,
            context = activity,
            webViewPool = pool,
            openerUrl = "https://news.example.org/",
            webPrefs = desktopNoJs,
        ) {}

        val popup = checkNotNull(transport.webView)
        assertDesktopWithoutJs(popup)
        WindowTransportHandler.releasePopup(popup.tag as String)
    }

    @Test
    fun otherValuesOnTheNextAttachReloadThePage() {
        val webView = pool.getOrCreateWebView("t", activity, profileName = "incognito-0", webPrefs = WebPrefs())
        webView.loadUrl("https://example.com/")

        pool.getOrCreateWebView("t", activity, profileName = "incognito-0", webPrefs = WebPrefs())
        pool.getOrCreateWebView("t", activity, profileName = "incognito-0")
        assertThat(shadowOf(webView).reloadInvocations).isEqualTo(0)

        val attached = pool.getOrCreateWebView("t", activity, profileName = "incognito-0", webPrefs = desktopNoJs)

        assertThat(attached).isSameInstanceAs(webView)
        assertDesktopWithoutJs(webView)
        assertThat(shadowOf(webView).reloadInvocations).isEqualTo(1)
    }

    @Test
    fun savedValuesReloadLiveTabsAndMarkTheUnloadedOnes() {
        val live = pool.getOrCreateWebView("live", activity)
        live.loadUrl("https://example.com/")
        val blank = pool.getOrCreateWebView("blank", activity)

        pool.applyTabWebPrefs(listOf("live", "blank", "unloaded").associateWith { desktopNoJs })
        shadowOf(Looper.getMainLooper()).idle()

        assertDesktopWithoutJs(live)
        assertThat(shadowOf(live).reloadInvocations).isEqualTo(1)
        assertDesktopWithoutJs(blank)
        assertThat(shadowOf(blank).reloadInvocations).isEqualTo(0)
        assertThat(pool.getWebView("unloaded")).isNull()
        assertThat(WebViewStateStore.takeReloadPending("unloaded")).isTrue()
        assertThat(WebViewStateStore.takeReloadPending("live")).isFalse()
    }

    @Test
    fun desktopMetadataChangesOnlyThePlatform() {
        val native = UserAgentMetadataProvider.buildFallbackMetadata(
            userAgent = "Mozilla/5.0 (Linux; Android 14) Chrome/131.0.1.2 Mobile",
            deviceModel = "Pixel",
        )
        var applied: UserAgentMetadata? = null
        pool.isUserAgentMetadataSupported = { true }
        pool.userAgentMetadataGetter = { native }
        pool.userAgentMetadataApplier = { _, metadata -> applied = metadata }

        pool.getOrCreateWebView("t", activity)
        val mobile = applied!!
        pool.getOrCreateWebView("t", activity, webPrefs = WebPrefs(desktopUa = true))
        val desktop = applied!!

        assertThat(desktop.isMobile).isFalse()
        assertThat(desktop.platform).isEqualTo("Linux")
        assertThat(desktop.model).isEmpty()
        assertThat(desktop.brandVersionList).isEqualTo(mobile.brandVersionList)
        assertThat(desktop.fullVersion).isEqualTo(mobile.fullVersion)

        pool.getOrCreateWebView("t", activity, webPrefs = WebPrefs())
        assertThat(applied).isEqualTo(mobile)
    }

    @Test
    fun incognitoTabsFollowTheirWorkspaceNotTheirProfile() {
        val work = Workspace.DEFAULT_WORK.copy(webPrefs = desktopNoJs)
        val workspaces = listOf(Workspace.DEFAULT_PERSONAL, work)

        assertThat(webPrefsFor(null, workspaces, work.id)).isEqualTo(desktopNoJs)
        assertThat(webPrefsFor(null, workspaces, Workspace.DEFAULT_PERSONAL_ID)).isEqualTo(WebPrefs())
        assertThat(webPrefsFor(null, workspaces, "ghost")).isEqualTo(WebPrefs())
    }

    @Test
    fun aTabsOwnSwitchWinsOverItsWorkspaces() {
        val work = Workspace.DEFAULT_WORK.copy(webPrefs = desktopNoJs)
        val tab = Tab(id = "t", workspaceId = work.id, javaScriptOverride = true)

        assertThat(webPrefsFor(tab, listOf(work), work.id)).isEqualTo(WebPrefs(javaScript = true, desktopUa = true))
    }

    @Test
    fun desktopToggleEnablesWideViewportAndRestoresMobileDefaults() {
        val webView = pool.getOrCreateWebView("vp", activity, webPrefs = WebPrefs())
        webView.settings.useWideViewPort = false
        webView.settings.loadWithOverviewMode = false

        pool.applyWebPrefs(webView, WebPrefs(desktopUa = true))
        assertThat(webView.settings.useWideViewPort).isTrue()
        assertThat(webView.settings.loadWithOverviewMode).isTrue()

        // Even when state.prefs already equals desktopUa, diverged viewport must trigger sync.
        webView.settings.useWideViewPort = false
        pool.applyWebPrefs(webView, WebPrefs(desktopUa = true))
        assertThat(webView.settings.useWideViewPort).isTrue()
    }

    @Test
    fun exemptSiteNeverSpoofsDesktopUserAgentOrMetadata() {
        var applied: UserAgentMetadata? = null
        pool.isUserAgentMetadataSupported = { true }
        pool.userAgentMetadataGetter = {
            UserAgentMetadataProvider.buildFallbackMetadata("Mozilla/5.0 (Linux; Android 14) Chrome/131.0.0.0 Mobile")
        }
        pool.userAgentMetadataApplier = { _, meta -> applied = meta }

        val webView = pool.getOrCreateWebView("g", activity, webPrefs = WebPrefs())
        webView.loadUrl("https://accounts.google.com/signin")

        pool.followWebPrefs(webView, WebPrefs(desktopUa = true))

        assertThat(webView.settings.userAgentString).isEqualTo(mobileUa())
        assertThat(applied?.isMobile).isTrue()
    }

    @Test
    fun redirectedMobilePageLoadsPreRedirectUrlInsteadOfBlindReload() {
        val webView = pool.getOrCreateWebView("redir", activity, webPrefs = WebPrefs()) as NestedWebView
        webView.recordPageStartedUrl("https://example.com/article")
        webView.recordPageStartedUrl("https://m.example.com/article")
        assertThat(webView.preRedirectUrl).isEqualTo("https://example.com/article")

        pool.followWebPrefs(webView, WebPrefs(desktopUa = true))

        assertThat(webView.settings.userAgentString).contains("X11; Linux x86_64")
        assertThat(shadowOf(webView).lastLoadedUrl).isEqualTo("https://example.com/article")
        assertThat(shadowOf(webView).reloadInvocations).isEqualTo(0)
    }

    @Test
    fun domainIdentityOverrideOff_neverResetsUserAgentToNullOrAndroidWebViewBrand() {
        val webView = pool.getOrCreateWebView("id-stable", activity, webPrefs = WebPrefs())
        val rawWv = "Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"
        val sanitized = UserAgentSanitizer.sanitize(rawWv)
        val rawMeta = UserAgentMetadata.Builder()
            .setBrandVersionList(
                listOf(
                    UserAgentMetadata.BrandVersion.Builder()
                        .setBrand("Android WebView").setMajorVersion("131").setFullVersion("131.0.0.0").build(),
                ),
            )
            .setMobile(true)
            .build()
        val stableMeta = UserAgentMetadataProvider.buildOrUpdateMetadata(rawMeta, sanitized, rawWv)
        var appliedMeta: UserAgentMetadata? = null

        DomainIdentityOverrides.applyForUrl(
            settings = webView.settings,
            url = "https://www.google.com/search?q=test",
            rawUserAgent = rawWv,
            nativeMetadata = rawMeta,
            applyMetadata = { _, meta -> appliedMeta = meta },
            fallbackMobileUa = sanitized,
            fallbackMobileMetadata = stableMeta,
        )

        assertThat(webView.settings.userAgentString).isEqualTo(sanitized)
        assertThat(webView.settings.userAgentString).doesNotContain("; wv")
        assertThat(webView.settings.userAgentString).doesNotContain("Version/4.0")
        assertThat(appliedMeta?.brandVersionList?.map { it.brand }).contains("Google Chrome")
        assertThat(appliedMeta?.brandVersionList?.map { it.brand }).doesNotContain("Android WebView")
    }

    @Test
    fun applyWebPrefs_appliesReflowTextZoomOnRegularSitesAndSkipsSearchEngines() {
        SiteZoomStore.shared.setIncognitoZoom("https://example.com/", 150)
        SiteZoomStore.shared.setIncognitoZoom("https://duckduckgo.com/", 150)

        val regular = pool.getOrCreateWebView("inc-reg", activity, profileName = "incognito-0", webPrefs = WebPrefs()) as NestedWebView
        regular.loadedUrl = "https://example.com/article"
        pool.applyWebPrefs(regular, WebPrefs())
        assertThat(regular.settings.textZoom).isEqualTo(150)

        val search = pool.getOrCreateWebView("inc-search", activity, profileName = "incognito-0", webPrefs = WebPrefs()) as NestedWebView
        search.loadedUrl = "https://duckduckgo.com/?q=navai"
        pool.applyWebPrefs(search, WebPrefs())
        assertThat(search.settings.textZoom).isEqualTo(100)
    }

    @Test
    fun needsDocumentStartViewportScript_gatesOffNormalMobileAndTurnsOnForDesktopOrLowZoom() {
        assertThat(needsDocumentStartViewportScript(emptyMap(), 100, forceDesktopUa = false)).isFalse()
        assertThat(needsDocumentStartViewportScript(mapOf("example.com" to 67), 100, forceDesktopUa = false)).isFalse()
        assertThat(needsDocumentStartViewportScript(mapOf("example.com" to 150), 100, forceDesktopUa = false)).isFalse()
        assertThat(needsDocumentStartViewportScript(emptyMap(), 100, forceDesktopUa = true)).isTrue()
        assertThat(needsDocumentStartViewportScript(emptyMap(), 50, forceDesktopUa = false)).isTrue()
        assertThat(needsDocumentStartViewportScript(mapOf("example.com" to 50), 100, forceDesktopUa = false)).isTrue()
    }

    @Test
    fun siteZoomStore_immediatePersistedUpdatesTakeEffectBeforeDbEmit() {
        val store = SiteZoomStore()
        store.setGlobalDefault(125)
        assertThat(store.resolveForUrl("https://example.com/page", isIncognito = false)).isEqualTo(125)

        store.setPersistedZoomImmediate("https://www.example.com/article", 80)
        assertThat(store.resolveForUrl("https://example.com/other", isIncognito = false)).isEqualTo(80)
        assertThat(store.getPersistedMap()["example.com"]).isEqualTo(80)

        store.setPersistedZoomImmediate("https://example.com/", 100)
        assertThat(store.resolveForUrl("https://example.com/", isIncognito = false)).isEqualTo(100)

        store.removePersistedZoomImmediate("https://example.com/")
        assertThat(store.resolveForUrl("https://example.com/", isIncognito = false)).isEqualTo(125)
    }
}
