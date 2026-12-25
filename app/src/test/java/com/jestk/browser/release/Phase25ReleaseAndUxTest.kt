package com.jestk.browser.release

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.PageEnhancementPolicy
import com.jestk.browser.ui.screens.AddressBarShortcut
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
class Phase25ReleaseAndUxTest {

    @Test
    fun desktopViewportOverride_worksOnChromeWebStoreButStillSkipsSearchAndAuth() {
        assertThat(
            PageEnhancementPolicy.shouldSkipViewportOverride("https://chromewebstore.google.com/detail/ublock"),
        ).isFalse()
        assertThat(
            PageEnhancementPolicy.shouldSkipViewportOverride("https://www.google.com/search?q=navai"),
        ).isTrue()
        assertThat(
            PageEnhancementPolicy.shouldSkipViewportOverride("https://accounts.google.com/signin"),
        ).isTrue()
        assertThat(
            PageEnhancementPolicy.shouldSkipViewportOverride("https://challenges.cloudflare.com/turnstile"),
        ).isTrue()
    }

    @Test
    fun networkSecurityConfig_pinsSectigoIntermediateStrictlyToGovtDomains() {
        val pem = File("src/main/res/raw/sectigo_dv_r36.pem")
        assertThat(pem.exists()).isTrue()
        assertThat(pem.readText()).contains("BEGIN CERTIFICATE")

        val xml = File("src/main/res/xml/network_security_config.xml").readText()
        assertThat(xml).contains("cleartextTrafficPermitted=\"false\"")
        assertThat(xml).contains("gov.in")
        assertThat(xml).contains("nic.in")
        assertThat(xml).contains("@raw/sectigo_dv_r36")
    }

    @Test
    fun addressBarShortcut_containsAllSevenOptionsWithSafeFallback() {
        val keys = AddressBarShortcut.entries.map { it.storageKey }
        assertThat(keys).containsExactly(
            "home",
            "back",
            "forward",
            "new_tab",
            "refresh",
            "extension",
            "favorites",
        )
        assertThat(AddressBarShortcut.fromStorageKey("refresh")).isEqualTo(AddressBarShortcut.REFRESH)
        assertThat(AddressBarShortcut.fromStorageKey("unknown")).isEqualTo(AddressBarShortcut.DEFAULT)
    }

    @Test
    fun stringsXml_enAndRuMaintainExactKeyParity() {
        val en = readNames(File("src/main/res/values/strings.xml"))
        val ru = readNames(File("src/main/res/values-ru/strings.xml"))
        assertThat(en).containsExactlyElementsIn(ru)
    }

    private fun readNames(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        return buildSet {
            for (i in 0 until nodes.length) {
                val name = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue
                if (!name.isNullOrBlank()) add(name)
            }
        }
    }
}
