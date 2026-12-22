package com.jestk.browser.engine.gecko

import android.net.Uri
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSessionSettings
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeckoPromptsPermissionsExtrasTest {

    @Test
    fun permissionPolicy_mapsAllGeckoConstantsAndEnforcesSafeDefaults() {
        val policy = GeckoPermissionPolicy()

        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_GEOLOCATION)).isEqualTo(GeckoPermissionKind.LOCATION)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION)).isEqualTo(GeckoPermissionKind.NOTIFICATIONS)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_PERSISTENT_STORAGE)).isEqualTo(GeckoPermissionKind.PERSISTENT_STORAGE)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_XR)).isEqualTo(GeckoPermissionKind.XR)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE)).isEqualTo(GeckoPermissionKind.AUTOPLAY_SILENT)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE)).isEqualTo(GeckoPermissionKind.AUTOPLAY_AUDIBLE)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS)).isEqualTo(GeckoPermissionKind.DRM_WIDEVINE)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_TRACKING)).isEqualTo(GeckoPermissionKind.TRACKING)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_STORAGE_ACCESS)).isEqualTo(GeckoPermissionKind.STORAGE_ACCESS)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS)).isEqualTo(GeckoPermissionKind.LOCAL_DEVICE)
        assertThat(policy.kindOf(PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS)).isEqualTo(GeckoPermissionKind.LOCAL_NETWORK)
        assertThat(policy.kindOf(9999)).isEqualTo(GeckoPermissionKind.UNKNOWN)

        // Silent autoplay allowed; tracking denied in incognito; DRM prompts.
        assertThat(policy.decide("https://example.com", PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE, false))
            .isEqualTo(ContentPermission.VALUE_ALLOW)
        assertThat(policy.decide("https://tracker.example", PermissionDelegate.PERMISSION_TRACKING, true))
            .isEqualTo(ContentPermission.VALUE_DENY)
        assertThat(policy.decide("https://netflix.com", PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS, false))
            .isEqualTo(ContentPermission.VALUE_PROMPT)
    }

    @Test
    fun permissionPolicy_honorsStoredUserDecision() {
        val policy = GeckoPermissionPolicy { origin, kind ->
            if (origin == "https://maps.example" && kind == GeckoPermissionKind.LOCATION) true
            else if (origin == "https://spam.example" && kind == GeckoPermissionKind.NOTIFICATIONS) false
            else null
        }

        assertThat(policy.decide("https://maps.example", PermissionDelegate.PERMISSION_GEOLOCATION, false))
            .isEqualTo(ContentPermission.VALUE_ALLOW)
        assertThat(policy.decide("https://spam.example", PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION, false))
            .isEqualTo(ContentPermission.VALUE_DENY)
        assertThat(policy.decide("https://other.example", PermissionDelegate.PERMISSION_GEOLOCATION, false))
            .isEqualTo(ContentPermission.VALUE_PROMPT)
    }

    @Test
    fun permissionBridge_rejectsWhenNoHandlerBound() {
        var granted: Boolean? = null
        val bridge = GeckoPermissionBridge()
        val session = GeckoSession(GeckoSessionSettings.Builder().build())

        bridge.onAndroidPermissionsRequest(
            session,
            arrayOf(android.Manifest.permission.CAMERA),
            object : PermissionDelegate.Callback {
                override fun grant() {
                    granted = true
                }

                override fun reject() {
                    granted = false
                }
            },
        )
        assertThat(granted).isFalse()
    }

    @Test
    fun promptBridge_rebindsSafelyAndDetachesCleanly() {
        val bridge = GeckoPromptBridge()
        assertThat(bridge.currentHandler()).isNull()

        val handler = object : GeckoPromptHandler {
            override fun onFilePicker(
                mimeTypes: List<String>,
                allowMultiple: Boolean,
                captureRequested: Boolean,
                onResult: (uris: List<Uri>?) -> Unit,
            ) = onResult(emptyList())
        }
        bridge.rebindHandler(handler)
        assertThat(bridge.currentHandler()).isSameInstanceAs(handler)

        bridge.rebindHandler(null)
        assertThat(bridge.currentHandler()).isNull()
    }

    @Test
    fun extrasHelper_faviconGuardViewportAndColorScheme() {
        // Theme mapping
        assertThat(GeckoExtrasHelper.colorSchemeFor(true)).isEqualTo(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
        assertThat(GeckoExtrasHelper.colorSchemeFor(false)).isEqualTo(GeckoRuntimeSettings.COLOR_SCHEME_LIGHT)

        // Same-domain favicon safety (www. stripped by SiteZoomPolicy.normalizeHost)
        assertThat(GeckoExtrasHelper.shouldAcceptFavicon("https://www.example.com/a", "https://example.com/b")).isTrue()
        assertThat(GeckoExtrasHelper.shouldAcceptFavicon("https://example.com/a", "https://evil.org/b")).isFalse()
        assertThat(GeckoExtrasHelper.shouldAcceptFavicon("about:blank", "https://example.com")).isFalse()

        // Zoom < 67% automatically enables 1024px desktop viewport; exempt sites keep mobile UA.
        val zoomedOut = GeckoExtrasHelper.resolveViewport(
            pageOverride = null,
            siteRule = null,
            workspaceDesktop = false,
            pageZoomPercent = 50,
            isExempt = false,
        )
        assertThat(zoomedOut.desktopUserAgent).isFalse()
        assertThat(zoomedOut.forceDesktopViewport).isTrue()
        assertThat(zoomedOut.clampedZoomPercent).isEqualTo(50)

        val exemptSite = GeckoExtrasHelper.resolveViewport(
            pageOverride = true,
            siteRule = true,
            workspaceDesktop = true,
            pageZoomPercent = 250,
            isExempt = true,
        )
        assertThat(exemptSite.desktopUserAgent).isFalse()
        assertThat(exemptSite.clampedZoomPercent).isEqualTo(200)
    }

    @Test
    fun geckoTabController_wiresPermissionAndPromptDelegates() {
        val session = GeckoSession(GeckoSessionSettings.Builder().build())
        val controller = GeckoTabController(
            tabId = "tab-p9",
            session = session,
            isIncognito = false,
            contextId = null,
        )

        assertThat(session.permissionDelegate).isSameInstanceAs(controller.permissionBridge)
        assertThat(session.promptDelegate).isSameInstanceAs(controller.promptBridge)
    }
}
