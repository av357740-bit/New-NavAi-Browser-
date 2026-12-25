package com.jestk.browser.engine.gecko.userscript

import com.jestk.browser.domain.model.UserScript
import com.jestk.browser.domain.model.UserScriptRunAt
import com.jestk.browser.engine.gecko.GeckoPrivacyAndCoexistence

/** Platform-neutral metadata describing how a user script maps to GeckoView / Violentmonkey. */
data class GeckoUserScriptSpec(
    val id: String,
    val name: String,
    val matches: List<String>,
    val excludes: List<String>,
    val runAt: String,
    val allFrames: Boolean,
    val usesUnsupportedGrants: Boolean,
)

/**
 * Bridges existing `UserScript` entries to GeckoView and Violentmonkey `.user.js` imports (Phase 9).
 *
 * Ensures challenge/CAPTCHA URLs are always excluded and normalizes metadata headers cleanly
 * so scripts stay portable between Android and future desktop builds.
 */
object GeckoUserScriptBridge {
    private val MANDATORY_CHALLENGE_EXCLUDES = listOf(
        "*://*.challenges.cloudflare.com/*",
        "*://challenges.cloudflare.com/*",
        "*://*.cloudflarecaptcha.com/*",
        "*://cloudflarecaptcha.com/*",
        "*://*.hcaptcha.com/*",
        "*://hcaptcha.com/*",
        "*://*.recaptcha.net/*",
        "*://recaptcha.net/*",
        "*://*.arkoselabs.com/*",
        "*://arkoselabs.com/*",
        "*://*.arkose.com/*",
        "*://arkose.com/*",
        "*://*/cdn-cgi/challenge-platform/*",
    )

    /** Builds safe GeckoView/Violentmonkey execution metadata from a stored [UserScript]. */
    fun toSpec(script: UserScript): GeckoUserScriptSpec {
        val header = script.header
        val matches = if (header.runsEverywhere) {
            listOf("http://*/*", "https://*/*")
        } else {
            (header.matches + header.includes).distinct()
        }
        val excludes = (header.excludes + header.excludeMatches + MANDATORY_CHALLENGE_EXCLUDES).distinct()
        val runAt = when (header.runAt) {
            UserScriptRunAt.DOCUMENT_START -> "document-start"
            UserScriptRunAt.DOCUMENT_END -> "document-end"
            UserScriptRunAt.DOCUMENT_IDLE -> "document-idle"
        }
        return GeckoUserScriptSpec(
            id = script.id,
            name = header.name.ifBlank { "Untitled Script" },
            matches = matches,
            excludes = excludes,
            runAt = runAt,
            allFrames = !header.noFrames,
            usesUnsupportedGrants = header.needsUnsupported,
        )
    }

    /** True only when [script] is enabled in [workspaceId] and [pageUrl] is not a challenge page. */
    fun shouldRunOn(script: UserScript, workspaceId: String, pageUrl: String?): Boolean {
        if (!script.runsIn(workspaceId)) return false
        if (pageUrl.isNullOrBlank()) return false
        if (!pageUrl.startsWith("http://", ignoreCase = true) &&
            !pageUrl.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        return !GeckoPrivacyAndCoexistence.isSecurityChallengeUrl(pageUrl)
    }

    /**
     * Exports [script] as a Violentmonkey-compatible `.user.js` string.
     * Existing `==UserScript==` headers are preserved verbatim; missing headers get a minimal block.
     */
    fun exportToUserJs(script: UserScript): String {
        val trimmed = script.code.trim()
        if (trimmed.contains("==UserScript==") && trimmed.contains("==/UserScript==")) {
            return "$trimmed\n"
        }
        val safeName = script.header.name.ifBlank { "NavAI User Script" }
        return buildString {
            appendLine("// ==UserScript==")
            appendLine("// @name $safeName")
            appendLine("// @match http://*/*")
            appendLine("// @match https://*/*")
            MANDATORY_CHALLENGE_EXCLUDES.forEach { pattern ->
                appendLine("// @exclude $pattern")
            }
            appendLine("// @run-at document-idle")
            appendLine("// @grant none")
            appendLine("// ==/UserScript==")
            appendLine()
            append(trimmed)
            appendLine()
        }
    }
}
