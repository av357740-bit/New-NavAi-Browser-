package com.jestk.browser.engine.gecko.ai

import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class NavAiBridgeAssetsTest {

    private val baseDir = File("src/main/assets/extensions/navai-bridge")

    @Test
    fun manifest_hasExactBuiltInIdPermissionsAndChallengeExclusions() {
        val manifestFile = File(baseDir, "manifest.json")
        assertThat(manifestFile.exists()).isTrue()
        val manifest = JSONObject(manifestFile.readText())

        assertThat(manifest.getInt("manifest_version")).isEqualTo(2)
        assertThat(
            manifest.getJSONObject("browser_specific_settings")
                .getJSONObject("gecko")
                .getString("id"),
        ).isEqualTo("navai-bridge@navai.browser")

        val perms = manifest.getJSONArray("permissions")
        val permList = (0 until perms.length()).map { perms.getString(it) }
        assertThat(permList).containsAtLeast("nativeMessaging", "tabs", "activeTab")

        val bgScripts = manifest.getJSONObject("background").getJSONArray("scripts")
        for (i in 0 until bgScripts.length()) {
            assertThat(File(baseDir, bgScripts.getString(i)).exists()).isTrue()
        }

        val contentScript = manifest.getJSONArray("content_scripts").getJSONObject(0)
        val excludes = contentScript.getJSONArray("exclude_matches")
        val excludeList = (0 until excludes.length()).map { excludes.getString(it) }
        assertThat(excludeList.any { it.contains("challenges.cloudflare.com") }).isTrue()
        assertThat(excludeList.any { it.contains("cloudflarecaptcha.com") }).isTrue()
        assertThat(excludeList.any { it.contains("hcaptcha.com") }).isTrue()
        assertThat(excludeList.any { it.contains("recaptcha.net") }).isTrue()
        assertThat(excludeList.any { it.contains("arkoselabs.com") }).isTrue()
        assertThat(excludeList.any { it.contains("/cdn-cgi/challenge-platform/") }).isTrue()

        val jsFiles = contentScript.getJSONArray("js")
        for (i in 0 until jsFiles.length()) {
            assertThat(File(baseDir, jsFiles.getString(i)).exists()).isTrue()
        }
    }

    @Test
    fun scripts_leaveNoWindowGlobalsAndDoNotPatchNatives() {
        val jsFiles = baseDir.walkTopDown().filter { it.isFile && it.extension == "js" }.toList()
        assertThat(jsFiles).hasSize(5)

        for (file in jsFiles) {
            val content = file.readText()
            assertThat(content).doesNotContain("window.")
            assertThat(content).doesNotContain("Function.prototype")
            assertThat(content).doesNotContain("Object.defineProperty(navigator")
            assertThat(content).doesNotContain("eval(")
        }
    }
}
