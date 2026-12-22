package com.jestk.browser.ui.screens.extensions

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.core.ExtensionSource
import com.jestk.browser.engine.gecko.extensions.StarterExtensionCatalog
import org.junit.Test
import java.io.File

class ExtensionsUiLogicTest {

    @Test
    fun all11InstallErrorsMapToDistinctStringResources() {
        val mapped = ExtensionInstallError.entries.map { it.messageRes() }
        assertThat(mapped).hasSize(11)
        assertThat(mapped.toSet()).hasSize(11)
        mapped.forEach { resId -> assertThat(resId).isNotEqualTo(0) }
    }

    @Test
    fun filterExtensions_matchesNameDescriptionAndIdAndSortsInstalledLastInCatalog() {
        val installed = listOf(
            BrowserExtensionSummary(
                id = "uBlock0@raymondhill.net",
                name = "uBlock Origin",
                version = "1.62.0",
                source = ExtensionSource.AMO,
                enabled = true,
            ),
        )

        val all = filterExtensions("", installed, StarterExtensionCatalog.TOP_EXTENSIONS)
        assertThat(all.installed).hasSize(1)
        assertThat(all.catalog.last().id).isEqualTo("uBlock0@raymondhill.net")

        val byDesc = filterExtensions("sponsor segments", installed, StarterExtensionCatalog.TOP_EXTENSIONS)
        assertThat(byDesc.installed).isEmpty()
        assertThat(byDesc.catalog.map { it.name }).containsExactly("SponsorBlock")

        val byName = filterExtensions("ublock", installed, StarterExtensionCatalog.TOP_EXTENSIONS)
        assertThat(byName.installed).hasSize(1)
        assertThat(byName.catalog).hasSize(1)
    }

    @Test
    fun isChromeWebStoreUrl_detectsBothDomainsOnly() {
        assertThat(isChromeWebStoreUrl("https://chromewebstore.google.com/detail/ublock/abc")).isTrue()
        assertThat(isChromeWebStoreUrl("https://chrome.google.com/webstore/category/extensions")).isTrue()
        assertThat(isChromeWebStoreUrl("https://addons.mozilla.org/en-US/android/")).isFalse()
        assertThat(isChromeWebStoreUrl("https://example.com")).isFalse()
        assertThat(isChromeWebStoreUrl(null)).isFalse()
    }

    @Test
    fun extensionStringsHaveExactEnglishAndRussianParity() {
        val en = File("src/main/res/values/strings.xml").readText()
        val ru = File("src/main/res/values-ru/strings.xml").readText()
        val regex = Regex("""name="(extensions_[a-z0-9_]+)"""")
        val enKeys = regex.findAll(en).map { it.groupValues[1] }.toSet()
        val ruKeys = regex.findAll(ru).map { it.groupValues[1] }.toSet()

        assertThat(enKeys).isNotEmpty()
        assertThat(ruKeys).isEqualTo(enKeys)
    }
}
