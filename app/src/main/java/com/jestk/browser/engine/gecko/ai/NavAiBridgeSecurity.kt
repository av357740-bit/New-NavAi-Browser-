package com.jestk.browser.engine.gecko.ai

import com.jestk.browser.engine.gecko.GeckoPrivacyAndCoexistence
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension
import java.util.Locale

/**
 * Security wall and protocol validation rules for the built-in `navai-bridge`
 * GeckoView native messaging channel (Phase 7.2 / Q11).
 *
 * Guarantees that:
 * - Only the bundled `navai-bridge@navai.browser` background script can bind `navai_ai`.
 * - Arbitrary `eval` execution is never accepted over GeckoView messaging.
 * - AI API keys and secret credentials are never transmitted across the JS boundary.
 * - Security challenge / CAPTCHA URLs remain completely untouched.
 * - Extension-modifying actions require explicit human approval.
 */
object NavAiBridgeSecurity {
    const val BUILT_IN_EXTENSION_ID = "navai-bridge@navai.browser"
    const val BUILT_IN_EXTENSION_URI = "resource://android/assets/extensions/navai-bridge/"
    const val NATIVE_APP_NAME = "navai_ai"
    const val DEFAULT_COMMAND_TIMEOUT_MS = 12_000L
    const val PLATFORM_ANDROID = "android"
    private const val MAX_ERROR_LENGTH = 240

    /** Safe structured DOM actions implemented by `assets/extensions/navai-bridge/content/`. */
    val ALLOWED_DOM_ACTIONS: Set<String> = setOf(
        "ping",
        "page_summary",
        "query_elements",
        "find_by_text",
        "form_safety",
        "click",
        "fill",
        "scroll",
        "set_zoom",
        "extract_table",
        "extract_cards",
        "extract_links_and_media",
        "fill_form",
        "select_option",
        "set_value",
        "press_key",
        "control_media",
        "check_condition",
        "read_pdf_or_canvas",
    )

    /** Actions that alter installed browser extensions and always require Human Pause approval. */
    val EXTENSION_MANAGEMENT_ACTIONS: Set<String> = setOf(
        "install_extension",
        "disable_extension",
        "uninstall_extension",
        "modify_extension",
    )

    private val ACTION_PATTERN = Regex("^[a-z][a-z0-9_]{0,63}$")

    private val FORBIDDEN_SECRET_KEYS: Set<String> = setOf(
        "apikey",
        "api_key",
        "authorization",
        "bearer",
        "privatekey",
        "private_key",
        "secret",
        "clientsecret",
        "client_secret",
        "seedphrase",
        "seed_phrase",
        "masterpassword",
        "master_password",
        "password",
    )

    /**
     * Verifies that a native message or port connection strictly originates from our built-in
     * background script on the expected native app channel.
     */
    fun isTrustedSender(
        extensionId: String?,
        nativeApp: String?,
        environmentType: Int,
    ): Boolean {
        return extensionId == BUILT_IN_EXTENSION_ID &&
            nativeApp == NATIVE_APP_NAME &&
            environmentType == WebExtension.MessageSender.ENV_TYPE_EXTENSION
    }

    /** True when [extensionId] matches the single bundled bridge extension ID. */
    fun isTrustedExtensionId(extensionId: String?): Boolean =
        extensionId == BUILT_IN_EXTENSION_ID

    /** True when [action] is syntactically valid and not a forbidden raw-eval command. */
    fun isValidAction(action: String): Boolean {
        val normalized = action.trim()
        if (normalized.isEmpty() || normalized == "eval") return false
        return ACTION_PATTERN.matches(normalized)
    }

    /** True when [action] modifies extensions and must trigger Human Pause before execution. */
    fun isExtensionManagementAction(action: String): Boolean =
        action.trim() in EXTENSION_MANAGEMENT_ACTIONS

    /** True when [action] is one of the built-in JS content-script actions from Phase 7.1. */
    fun isKnownDomAction(action: String): Boolean =
        action.trim() in ALLOWED_DOM_ACTIONS

    /** Delegates challenge/CAPTCHA detection to the shared Gecko privacy policy. */
    fun isChallengeUrl(url: String?): Boolean =
        GeckoPrivacyAndCoexistence.isSecurityChallengeUrl(url)

    /**
     * Recursively inspects a parsed JSON payload for forbidden credential/key field names
     * so AI API keys and raw passwords never cross into the browser extension process (Q11).
     */
    fun containsForbiddenSecretKey(payload: Any?): Boolean = when (payload) {
        is JSONObject -> {
            val keys = payload.keys()
            var found = false
            while (keys.hasNext()) {
                val key = keys.next()
                if (key.lowercase(Locale.US) in FORBIDDEN_SECRET_KEYS) {
                    found = true
                    break
                }
                if (containsForbiddenSecretKey(payload.opt(key))) {
                    found = true
                    break
                }
            }
            found
        }
        is JSONArray -> {
            var found = false
            for (i in 0 until payload.length()) {
                if (containsForbiddenSecretKey(payload.opt(i))) {
                    found = true
                    break
                }
            }
            found
        }
        else -> false
    }

    /** Bounds and sanitizes error text returned from the JS extension process. */
    fun sanitizeErrorMessage(raw: String?): String {
        val cleaned = raw
            ?.replace('\n', ' ')
            ?.replace('\r', ' ')
            ?.trim()
            .orEmpty()
        if (cleaned.isEmpty()) return "bridge_error"
        return if (cleaned.length <= MAX_ERROR_LENGTH) cleaned else cleaned.take(MAX_ERROR_LENGTH)
    }
}
