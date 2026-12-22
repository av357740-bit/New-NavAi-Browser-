package com.jestk.browser.engine.gecko

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserTabEvent
import com.jestk.browser.engine.core.SslErrorKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GeckoNavigationSecurityTest {

    private val policy = GeckoNavigationPolicy()

    @Test
    fun evaluateLoad_allowsHttpAndHttpsServerRedirectsToAvoidLoops() {
        val decision = policy.evaluateLoad(
            uri = "https://serviceonline.bihar.gov.in/redirected",
            triggerUri = "https://serviceonline.bihar.gov.in/start",
            target = GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW,
            isRedirect = true,
            hasUserGesture = false,
        )

        assertThat(decision).isEqualTo(GeckoLoadDecision.Allow)
        assertThat(policy.toAllowOrDeny(decision)).isEqualTo(AllowOrDeny.ALLOW)
    }

    @Test
    fun evaluateLoad_routesExternalAppsAndBlocksJavascriptAndWebToFile() {
        val upi = policy.evaluateLoad(
            uri = "upi://pay?pa=test@upi&am=1",
            triggerUri = "https://shop.example",
            target = GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT,
            isRedirect = false,
            hasUserGesture = true,
        )
        assertThat(upi).isEqualTo(GeckoLoadDecision.OpenExternalApp("upi://pay?pa=test@upi&am=1", true))
        assertThat(policy.toAllowOrDeny(upi)).isEqualTo(AllowOrDeny.DENY)

        val intent = policy.evaluateLoad(
            uri = "intent://example#Intent;scheme=https;end",
            triggerUri = "https://example.com",
            target = GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT,
            isRedirect = false,
            hasUserGesture = true,
        )
        assertThat(intent).isInstanceOf(GeckoLoadDecision.OpenExternalApp::class.java)

        val tg = policy.evaluateLoad(
            uri = "tg://resolve?domain=navai",
            triggerUri = "https://example.com",
            target = GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT,
            isRedirect = false,
            hasUserGesture = true,
        )
        assertThat(tg).isInstanceOf(GeckoLoadDecision.OpenExternalApp::class.java)

        assertThat(
            policy.evaluateLoad("javascript:alert(1)", "https://example.com", 1, false, true),
        ).isEqualTo(GeckoLoadDecision.Deny)

        assertThat(
            policy.evaluateLoad("file:///etc/passwd", "https://evil.example", 1, false, false),
        ).isEqualTo(GeckoLoadDecision.Deny)

        assertThat(
            policy.evaluateLoad("moz-extension://abc/popup.html", null, 1, false, false),
        ).isEqualTo(GeckoLoadDecision.Allow)
    }

    @Test
    fun evaluateLoad_newWindowTargetOpensNewTab() {
        val decision = policy.evaluateLoad(
            uri = "https://example.org/docs",
            triggerUri = "https://example.org",
            target = GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW,
            isRedirect = false,
            hasUserGesture = true,
        )

        assertThat(decision).isEqualTo(GeckoLoadDecision.OpenNewTab("https://example.org/docs", true))
        assertThat(policy.toAllowOrDeny(decision)).isEqualTo(AllowOrDeny.DENY)
    }

    @Test
    fun upgradeGovInIfApplicable_upgradesTypedHttpOnly() {
        assertThat(policy.upgradeGovInIfApplicable("http://serviceonline.bihar.gov.in/", isRedirect = false))
            .isEqualTo("https://serviceonline.bihar.gov.in/")
        assertThat(policy.upgradeGovInIfApplicable("http://parivahan.nic.in/home", isRedirect = false))
            .isEqualTo("https://parivahan.nic.in/home")
        assertThat(policy.upgradeGovInIfApplicable("http://serviceonline.bihar.gov.in/", isRedirect = true))
            .isEqualTo("http://serviceonline.bihar.gov.in/")
        assertThat(policy.upgradeGovInIfApplicable("http://example.com/", isRedirect = false))
            .isEqualTo("http://example.com/")
    }

    @Test
    fun classifyError_neverBypassesCertificateErrors() {
        val badCert = WebRequestError(
            WebRequestError.ERROR_SECURITY_BAD_CERT,
            WebRequestError.ERROR_CATEGORY_SECURITY,
        )
        val classified = policy.classifyError(badCert)

        assertThat(classified.kind).isEqualTo(GeckoLoadErrorKind.CERT_ERROR)
        assertThat(classified.sslError).isEqualTo(SslErrorKind.UNTRUSTED_CHAIN)
        assertThat(classified.isBypassAllowed).isFalse()

        val redirectLoop = WebRequestError(
            WebRequestError.ERROR_REDIRECT_LOOP,
            WebRequestError.ERROR_CATEGORY_NETWORK,
        )
        assertThat(policy.classifyError(redirectLoop).kind).isEqualTo(GeckoLoadErrorKind.REDIRECT_LOOP)

        val phishing = WebRequestError(
            WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI,
            WebRequestError.ERROR_CATEGORY_SAFEBROWSING,
        )
        assertThat(policy.classifyError(phishing).kind).isEqualTo(GeckoLoadErrorKind.SAFE_BROWSING)
    }

    @Test
    fun toDownloadEvent_extractsHeadersSafely() {
        val response = WebResponse.Builder("https://example.com/file.pdf")
            .statusCode(200)
            .addHeader("Content-Type", "application/pdf; charset=binary")
            .addHeader("Content-Disposition", "attachment; filename=\"doc.pdf\"")
            .addHeader("Content-Length", "4096")
            .addHeader("User-Agent", "NavAI")
            .build()

        val event = policy.toDownloadEvent(response)
        assertThat(event.url).isEqualTo("https://example.com/file.pdf")
        assertThat(event.mimeType).isEqualTo("application/pdf")
        assertThat(event.contentDisposition).isEqualTo("attachment; filename=\"doc.pdf\"")
        assertThat(event.contentLength).isEqualTo(4096L)
        assertThat(event.userAgent).isEqualTo("NavAI")
    }

    @Test
    fun crashRecovery_stopsLoopAfterMaxRecoveriesAndResetsOnPageLoad() {
        var now = 1_000L
        val recovery = GeckoCrashRecovery(
            clockMs = { now },
            maxAutoRecoveries = 2,
            windowMs = 30_000L,
        )

        assertThat(recovery.onCrash("t1")).isEqualTo(CrashRecoveryAction.RECOVER)
        now += 5_000L
        assertThat(recovery.onCrash("t1")).isEqualTo(CrashRecoveryAction.RECOVER)
        now += 5_000L
        assertThat(recovery.onCrash("t1")).isEqualTo(CrashRecoveryAction.SHOW_CRASH_UI)

        // After the 30s sliding window expires, recovery is allowed again.
        now += 40_000L
        assertThat(recovery.onCrash("t1")).isEqualTo(CrashRecoveryAction.RECOVER)

        // Clean page load resets the tab's crash counter immediately.
        recovery.onPageLoaded("t1")
        assertThat(recovery.onCrash("t1")).isEqualTo(CrashRecoveryAction.RECOVER)
        assertThat(recovery.onCrash("t1")).isEqualTo(CrashRecoveryAction.RECOVER)
        assertThat(recovery.onCrash("t1")).isEqualTo(CrashRecoveryAction.SHOW_CRASH_UI)
    }

    @Test
    fun geckoTabController_loadErrorEmitsSecurityChangedWithoutBypass() = runTest {
        var classifiedResult: GeckoClassifiedError? = null
        val session = GeckoSession(GeckoSessionSettings.Builder().build())
        val controller = GeckoTabController(
            tabId = "tab-sec",
            session = session,
            isIncognito = false,
            contextId = null,
            onLoadErrorClassified = { _, err -> classifiedResult = err },
        )

        var emitted: BrowserTabEvent? = null
        val job = backgroundScope.launch {
            emitted = controller.events.first()
        }
        runCurrent()

        val error = WebRequestError(
            WebRequestError.ERROR_SECURITY_BAD_CERT,
            WebRequestError.ERROR_CATEGORY_SECURITY,
        )
        val result = session.navigationDelegate!!.onLoadError(session, "https://expired.badssl.com", error)
        runCurrent()

        assertThat(result).isNull()
        assertThat(classifiedResult?.isBypassAllowed).isFalse()
        assertThat(emitted).isEqualTo(BrowserTabEvent.SecurityChanged(isSecure = false, sslError = SslErrorKind.UNTRUSTED_CHAIN))
        job.cancel()
    }
}
