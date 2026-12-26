package com.jestk.browser.engine.gecko

import android.content.Context
import com.jestk.browser.engine.AdBlockerEngine
import com.jestk.browser.engine.adblock.HostListMatcher
import com.jestk.browser.engine.core.BrowserExtensionSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean

/** Parsed EasyList/RuAdList/uBO/Prosto host buckets pushed to GeckoView's built-in blocker. */
internal data class GeckoAdblockRuleSet(
    val globalHosts: List<String>,
    val thirdPartyHosts: List<String>,
)

/**
 * Wires the built-in NavAI Ad & Tracker Blocker (NOT a user-installed extension) into GeckoView:
 * 1. Applies native [GeckoPrivacyAndCoexistence] ETP + SafeBrowsing + cookie isolation + query stripping.
 * 2. Streams all 55k+ generated `assets/adblock_domains.txt` rules and live allowlist/toggles to
 *    the bundled `navai-bridge` `webRequest.onBeforeRequest` listener.
 * 3. Auto-pauses host filtering when uBlock Origin / AdGuard is active (no double-blocking).
 */
object GeckoAdBlockerSync {

    private const val THIRD_PARTY_SUFFIX = "\$third-party"
    private const val CHUNK_SIZE = 4_000
    private const val MAX_REPORTED_BATCH = 50

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rulesSentForCurrentConnection = AtomicBoolean(false)

    @Volatile
    private var cachedRules: GeckoAdblockRuleSet? = null

    @Volatile
    private var adsEnabled: Boolean = true

    @Volatile
    private var trackersEnabled: Boolean = true

    @Volatile
    private var allowlistHosts: Set<String> = emptySet()

    @Volatile
    private var extensions: List<BrowserExtensionSummary> = emptyList()

    @Volatile
    private var controlSender: ((JSONObject) -> Boolean)? = null

    /** Installs the bridge transport used to push `adblock_config` and rule chunks. */
    fun bindControlSender(sender: (JSONObject) -> Boolean) {
        controlSender = sender
    }

    /** Clears cached "already pushed" state so reconnects immediately resend config and rules. */
    fun onBridgeConnected(context: Context?) {
        rulesSentForCurrentConnection.set(false)
        pushConfigOnly()
        if (context != null) {
            scope.launch { pushAllRulesIfNeeded(context.applicationContext) }
        }
    }

    /** Parses `adblock_domains.txt` stream into global and third-party host lists. */
    internal fun parseRuleStream(inputStream: InputStream): GeckoAdblockRuleSet {
        val globals = ArrayList<String>(48_000)
        val thirdParty = ArrayList<String>(10_000)
        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).useLines { lines ->
            lines.forEach { raw ->
                val trimmed = raw.trim().lowercase()
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!")) return@forEach
                if (trimmed.endsWith(THIRD_PARTY_SUFFIX)) {
                    val host = trimmed.removeSuffix(THIRD_PARTY_SUFFIX).trim()
                    if (host.isNotEmpty()) thirdParty.add(host)
                } else {
                    globals.add(trimmed)
                }
            }
        }
        return GeckoAdblockRuleSet(globalHosts = globals, thirdPartyHosts = thirdParty)
    }

    /** Computes the active blocking plan balancing built-in rules against external blockers. */
    fun currentPlan(): GeckoBlockingPlan {
        val mode = when {
            trackersEnabled && adsEnabled -> GeckoEtpMode.STRICT
            trackersEnabled -> GeckoEtpMode.STANDARD
            else -> GeckoEtpMode.OFF
        }
        return GeckoPrivacyAndCoexistence.computePlan(
            mode = mode,
            builtInBlockerRequested = adsEnabled || trackersEnabled,
            extensions = extensions,
        )
    }

    /** Updates ad/tracker toggles and pushes immediately to GeckoView runtime & bridge. */
    fun updateSettings(adsEnabled: Boolean, trackersEnabled: Boolean) {
        this.adsEnabled = adsEnabled
        this.trackersEnabled = trackersEnabled
        GeckoRuntimeHolder.peek()?.let { applyToRuntime(it) }
        pushConfigOnly()
    }

    /** Updates site allowlist hosts (domains where built-in blocking is paused). */
    fun updateAllowlist(hosts: Collection<String>) {
        allowlistHosts = hosts.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        pushConfigOnly()
    }

    /** Updates installed extension summaries so uBlock Origin / AdGuard auto-pause built-in rules. */
    fun updateExtensions(extensions: List<BrowserExtensionSummary>) {
        this.extensions = extensions
        GeckoRuntimeHolder.peek()?.let { applyToRuntime(it) }
        pushConfigOnly()
    }

    /** Applies native GeckoView ETP, cookie isolation, SafeBrowsing, and query stripping settings. */
    fun applyToRuntime(runtime: GeckoRuntime) {
        runCatching {
            GeckoPrivacyAndCoexistence.applyPlan(runtime.settings.contentBlocking, currentPlan())
        }
    }

    /** Records blocked ad/tracker counts reported by the bundled `navai-bridge` webRequest listener. */
    fun onTelemetryEvent(type: String, payload: JSONObject) {
        if (type != "adblock_blocked") return
        val count = payload.optInt("count", 0).coerceIn(0, MAX_REPORTED_BATCH)
        val isTracker = payload.optBoolean("isTracker", false)
        repeat(count) {
            AdBlockerEngine.recordBlockedRequest(isTracker)
        }
    }

    internal fun buildConfigMessage(plan: GeckoBlockingPlan = currentPlan()): JSONObject =
        JSONObject()
            .put("type", "adblock_config")
            .put("enabled", plan.shouldRunBuiltInAdBlocker)
            .put("adsEnabled", adsEnabled)
            .put("trackersEnabled", trackersEnabled)
            .put("allowlist", JSONArray(allowlistHosts.toList()))
            .put("defaultHosts", JSONArray(HostListMatcher.DEFAULT_HOSTS.toList()))

    private fun pushConfigOnly() {
        controlSender?.invoke(buildConfigMessage())
    }

    private fun pushAllRulesIfNeeded(appContext: Context) {
        val sender = controlSender ?: return
        if (!rulesSentForCurrentConnection.compareAndSet(false, true)) return
        val rules = cachedRules ?: runCatching {
            appContext.assets.open(HostListMatcher.PRECOMPILED_ASSET).use { parseRuleStream(it) }
        }.getOrNull()?.also { cachedRules = it } ?: run {
            rulesSentForCurrentConnection.set(false)
            return
        }

        val maxLen = maxOf(rules.globalHosts.size, rules.thirdPartyHosts.size)
        var offset = 0
        var chunkIdx = 0
        while (offset < maxLen) {
            val gEnd = (offset + CHUNK_SIZE).coerceAtMost(rules.globalHosts.size)
            val tEnd = (offset + CHUNK_SIZE).coerceAtMost(rules.thirdPartyHosts.size)
            val globalSlice = if (offset < gEnd) rules.globalHosts.subList(offset, gEnd) else emptyList()
            val thirdSlice = if (offset < tEnd) rules.thirdPartyHosts.subList(offset, tEnd) else emptyList()
            val msg = JSONObject()
                .put("type", "adblock_rules_chunk")
                .put("reset", chunkIdx == 0)
                .put("globalHosts", JSONArray(globalSlice))
                .put("thirdPartyHosts", JSONArray(thirdSlice))
            if (!sender(msg)) {
                rulesSentForCurrentConnection.set(false)
                return
            }
            offset += CHUNK_SIZE
            chunkIdx++
        }
    }

    internal fun resetForTests() {
        adsEnabled = true
        trackersEnabled = true
        allowlistHosts = emptySet()
        extensions = emptyList()
        rulesSentForCurrentConnection.set(false)
        controlSender = null
    }
}
