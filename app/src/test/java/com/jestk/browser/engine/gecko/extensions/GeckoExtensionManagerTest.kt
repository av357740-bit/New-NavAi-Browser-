package com.jestk.browser.engine.gecko.extensions

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.BrowserExtension
import com.jestk.browser.domain.repository.ExtensionRepository
import com.jestk.browser.engine.core.ExtensionActionState
import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.core.ExtensionInstallResult
import com.jestk.browser.engine.core.ExtensionSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.WebExtension
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeckoExtensionManagerTest {

    private class FakeExtensionRepository : ExtensionRepository {
        private val items = MutableStateFlow<LinkedHashMap<String, BrowserExtension>>(linkedMapOf())

        override fun observeAll(): Flow<List<BrowserExtension>> =
            items.map { it.values.toList() }

        override suspend fun getAll(): List<BrowserExtension> = items.value.values.toList()

        override suspend fun getById(id: String): BrowserExtension? = items.value[id]

        override suspend fun upsert(extension: BrowserExtension) {
            items.value = LinkedHashMap(items.value).apply { put(extension.id, extension) }
        }

        override suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long) {
            val current = items.value[id] ?: return
            upsert(current.copy(enabled = enabled, updatedAt = updatedAt))
        }

        override suspend fun setAllowedInPrivateBrowsing(id: String, allowed: Boolean, updatedAt: Long) {
            val current = items.value[id] ?: return
            upsert(current.copy(allowPrivateBrowsing = allowed, updatedAt = updatedAt))
        }

        override suspend fun setPinnedToMenu(id: String, pinned: Boolean, updatedAt: Long) {
            val current = items.value[id] ?: return
            upsert(current.copy(pinnedToMenu = pinned, updatedAt = updatedAt))
        }

        override suspend fun deleteById(id: String) {
            items.value = LinkedHashMap(items.value).apply { remove(id) }
        }

        override suspend fun deleteAll() {
            items.value = linkedMapOf()
        }
    }

    @Test
    fun errorMapper_mapsEveryGeckoErrorCodeToAll11Reasons() {
        val codes = WebExtension.InstallException.ErrorCodes::class.java
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_NETWORK_FAILURE))
            .isEqualTo(ExtensionInstallError.DOWNLOAD_ERROR)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_CORRUPT_FILE))
            .isEqualTo(ExtensionInstallError.PACKAGE_CORRUPT)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_INCORRECT_HASH))
            .isEqualTo(ExtensionInstallError.PACKAGE_CORRUPT)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_FILE_ACCESS))
            .isEqualTo(ExtensionInstallError.STORAGE_ERROR)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_SIGNEDSTATE_REQUIRED))
            .isEqualTo(ExtensionInstallError.SIGNATURE_INVALID)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_INVALID_DOMAIN))
            .isEqualTo(ExtensionInstallError.SIGNATURE_INVALID)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_INCORRECT_ID))
            .isEqualTo(ExtensionInstallError.IDENTITY_MISMATCH)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_UNEXPECTED_ADDON_TYPE))
            .isEqualTo(ExtensionInstallError.IDENTITY_MISMATCH)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_UNEXPECTED_ADDON_VERSION))
            .isEqualTo(ExtensionInstallError.IDENTITY_MISMATCH)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_INCOMPATIBLE))
            .isEqualTo(ExtensionInstallError.INCOMPATIBLE_VERSION)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_UNSUPPORTED_ADDON_TYPE))
            .isEqualTo(ExtensionInstallError.UNSUPPORTED_PLATFORM)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_BLOCKLISTED))
            .isEqualTo(ExtensionInstallError.BLOCKLISTED)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_SOFT_BLOCKED))
            .isEqualTo(ExtensionInstallError.BLOCKLISTED)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_ADMIN_INSTALL_ONLY))
            .isEqualTo(ExtensionInstallError.ENTERPRISE_ONLY)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_USER_CANCELED))
            .isEqualTo(ExtensionInstallError.USER_CANCELLED)
        assertThat(GeckoExtensionErrorMapper.fromGeckoCode(WebExtension.InstallException.ErrorCodes.ERROR_POSTPONED))
            .isEqualTo(ExtensionInstallError.RESTART_REQUIRED)
        assertThat(codes.name).isNotEmpty()
    }

    @Test
    fun errorMapper_classifiesSourcesAndValidatesUris() {
        assertThat(GeckoExtensionErrorMapper.classifySource("https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"))
            .isEqualTo(ExtensionSource.AMO)
        assertThat(GeckoExtensionErrorMapper.classifySource("resource://android/assets/extensions/navai-bridge/"))
            .isEqualTo(ExtensionSource.BUILTIN)
        assertThat(GeckoExtensionErrorMapper.classifySource("content://com.android.providers/ext.xpi"))
            .isEqualTo(ExtensionSource.LOCAL_FILE)
        assertThat(GeckoExtensionErrorMapper.classifySource("https://example.org/custom.xpi"))
            .isEqualTo(ExtensionSource.URL)

        assertThat(GeckoExtensionErrorMapper.isAllowedRemoteInstallUrl("https://addons.mozilla.org/a.xpi")).isTrue()
        assertThat(GeckoExtensionErrorMapper.isAllowedRemoteInstallUrl("http://insecure.example/a.xpi")).isFalse()
        assertThat(GeckoExtensionErrorMapper.isAllowedRemoteInstallUrl("javascript:alert(1)")).isFalse()

        assertThat(GeckoExtensionErrorMapper.isAllowedLocalFileUri("file:///sdcard/ext.xpi")).isTrue()
        assertThat(GeckoExtensionErrorMapper.isAllowedLocalFileUri("content://doc/1")).isTrue()
        assertThat(GeckoExtensionErrorMapper.isAllowedLocalFileUri("https://example.com/a.xpi")).isFalse()
    }

    @Test
    fun starterCatalog_has10UniqueHttpsAmoEntriesAndBuildsSearchUrl() {
        val list = StarterExtensionCatalog.TOP_EXTENSIONS
        assertThat(list).hasSize(10)
        assertThat(list.map { it.id }.toSet()).hasSize(10)
        list.forEach { entry ->
            assertThat(entry.downloadUrl).startsWith("https://addons.mozilla.org/")
            assertThat(entry.listingUrl).startsWith("https://addons.mozilla.org/")
            assertThat(entry.downloadUrl).endsWith(".xpi")
        }
        assertThat(StarterExtensionCatalog.amoSearchUrl("uBlock Origin"))
            .isEqualTo("https://addons.mozilla.org/en-US/android/search/?q=uBlock+Origin")
        assertThat(StarterExtensionCatalog.amoSearchUrl("   "))
            .isEqualTo("https://addons.mozilla.org/en-US/android/")
    }

    @Test
    fun manager_rejectsUnsafeUrlsProtectsBuiltInsAndTracksFlagsAndBadges() = runTest {
        val repo = FakeExtensionRepository()
        var runtimeTouched = false
        var openedPopup: Pair<String, String>? = null
        var openedOptions: String? = null
        var now = 1_000L

        val manager = GeckoExtensionManager(
            repository = repo,
            controllerProvider = {
                runtimeTouched = true
                error("Should not initialize GeckoRuntime for validation or cached ops")
            },
            clockMs = { now },
            onOpenPopupRequested = { id, tabId -> openedPopup = id to tabId },
            onOpenOptionsRequested = { id -> openedOptions = id },
        )

        // Unsafe remote/local inputs fail cleanly before touching GeckoRuntime.
        val httpFail = manager.installFromUrl("http://example.com/bad.xpi")
        assertThat(httpFail).isInstanceOf(ExtensionInstallResult.Failure::class.java)
        assertThat((httpFail as ExtensionInstallResult.Failure).reason)
            .isEqualTo(ExtensionInstallError.SIGNATURE_INVALID)
        val localFail = manager.installFromFile("https://example.com/not-local.xpi")
        assertThat((localFail as ExtensionInstallResult.Failure).reason)
            .isEqualTo(ExtensionInstallError.STORAGE_ERROR)
        assertThat(runtimeTouched).isFalse()

        // Seed cached rows (one built-in, one user extension).
        repo.upsert(
            BrowserExtension(
                id = "navai-bridge@navai.browser",
                name = "NavAI Bridge",
                version = "1.0.0",
                source = ExtensionSource.BUILTIN,
                installUri = "resource://android/assets/extensions/navai-bridge/",
                isBuiltIn = true,
            ),
        )
        repo.upsert(
            BrowserExtension(
                id = "uBlock0@raymondhill.net",
                name = "uBlock Origin",
                version = "1.62.0",
                source = ExtensionSource.AMO,
                installUri = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi",
            ),
        )
        manager.loadCachedFromRepository()
        assertThat(manager.extensions.value).hasSize(2)

        // Built-in extension cannot be uninstalled.
        assertThat(manager.uninstall("navai-bridge@navai.browser")).isFalse()
        assertThat(repo.getById("navai-bridge@navai.browser")).isNotNull()

        // Flags and live action badges update cleanly.
        now = 2_000L
        assertThat(manager.setEnabled("uBlock0@raymondhill.net", false)).isTrue()
        assertThat(manager.setAllowedInPrivateBrowsing("uBlock0@raymondhill.net", true)).isTrue()
        assertThat(manager.setPinnedToMenu("uBlock0@raymondhill.net", true)).isTrue()
        manager.updateActionState(
            "uBlock0@raymondhill.net",
            ExtensionActionState(title = "uBlock", badgeText = "7", badgeBackgroundColorArgb = 0xFFCC0000.toInt()),
        )

        val ublock = manager.extensions.value.first { it.id == "uBlock0@raymondhill.net" }
        assertThat(ublock.enabled).isFalse()
        assertThat(ublock.allowPrivateBrowsing).isTrue()
        assertThat(ublock.pinnedToMenu).isTrue()
        assertThat(ublock.action?.badgeText).isEqualTo("7")

        manager.openPopup("uBlock0@raymondhill.net", "tab-42")
        manager.openOptions("uBlock0@raymondhill.net")
        assertThat(openedPopup).isEqualTo("uBlock0@raymondhill.net" to "tab-42")
        assertThat(openedOptions).isEqualTo("uBlock0@raymondhill.net")

        // User extension can be uninstalled cleanly.
        assertThat(manager.uninstall("uBlock0@raymondhill.net")).isTrue()
        assertThat(manager.extensions.value.map { it.id }).containsExactly("navai-bridge@navai.browser")
    }
}
