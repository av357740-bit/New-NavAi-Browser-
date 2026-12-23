package com.jestk.browser.engine.gecko.userscript

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.UserScript
import com.jestk.browser.ui.screens.OpenSourceNoticeCatalog
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
class Phase9UserScriptsAndLicensesTest {

    @Test
    fun userScriptBridge_enforcesChallengeExcludesAndWorkspaceFilter() {
        val script = UserScript(
            id = "s1",
            code = """
                // ==UserScript==
                // @name Dark Helper
                // @match https://example.com/*
                // @run-at document-start
                // @noframes
                // ==/UserScript==
                console.log("ok");
            """.trimIndent(),
            isEnabled = true,
            workspaceIds = setOf("ws-work"),
        )
        val spec = GeckoUserScriptBridge.toSpec(script)
        assertThat(spec.name).isEqualTo("Dark Helper")
        assertThat(spec.runAt).isEqualTo("document-start")
        assertThat(spec.allFrames).isFalse()
        assertThat(spec.matches).contains("https://example.com/*")
        assertThat(spec.excludes.any { it.contains("challenges.cloudflare.com") }).isTrue()
        assertThat(spec.excludes.any { it.contains("/cdn-cgi/challenge-platform/") }).isTrue()

        assertThat(GeckoUserScriptBridge.shouldRunOn(script, "ws-work", "https://example.com/home")).isTrue()
        assertThat(GeckoUserScriptBridge.shouldRunOn(script, "ws-personal", "https://example.com/home")).isFalse()
        assertThat(
            GeckoUserScriptBridge.shouldRunOn(
                script,
                "ws-work",
                "https://challenges.cloudflare.com/turnstile",
            ),
        ).isFalse()
    }

    @Test
    fun userScriptBridge_exportsValidUserJsHeaderWhenMissing() {
        val bare = UserScript(id = "s2", code = "console.log(1);")
        val exported = GeckoUserScriptBridge.exportToUserJs(bare)
        assertThat(exported).contains("// ==UserScript==")
        assertThat(exported).contains("// ==/UserScript==")
        assertThat(exported).contains("challenges.cloudflare.com")
        assertThat(exported).contains("console.log(1);")
    }

    @Test
    fun openSourceNotices_includeGeckoView153Mpl2AndHttpsSource() {
        val gecko = OpenSourceNoticeCatalog.entries.firstOrNull { it.name.contains("GeckoView") }
        assertThat(gecko).isNotNull()
        assertThat(gecko!!.version).isEqualTo("153.0.20260810162159")
        assertThat(gecko.license).isEqualTo("MPL-2.0")
        assertThat(gecko.sourceUrl).startsWith("https://")
        assertThat(OpenSourceNoticeCatalog.entries.all { it.sourceUrl.startsWith("https://") }).isTrue()
    }

    @Test
    fun stringsXml_enAndRuHaveExactKeyParity() {
        val enKeys = readStringNames(File("src/main/res/values/strings.xml"))
        val ruKeys = readStringNames(File("src/main/res/values-ru/strings.xml"))
        assertThat(enKeys).isNotEmpty()
        assertThat(enKeys).containsExactlyElementsIn(ruKeys)
    }

    private fun readStringNames(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val keys = mutableSetOf<String>()
        for (i in 0 until nodes.length) {
            val name = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue
            if (!name.isNullOrBlank()) keys.add(name)
        }
        return keys
    }
}
