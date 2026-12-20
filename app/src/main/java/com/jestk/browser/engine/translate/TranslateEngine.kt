package com.jestk.browser.engine.translate

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import android.webkit.WebView
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.jestk.browser.util.UrlForLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "TranslateEngine"

/**
 * On-device ML Kit translator engine (`com.google.mlkit:translate:17.0.3`).
 * - Single active Translator call guarded by [Mutex].
 * - Translator constructed on `Dispatchers.IO` and closed on language change / [close].
 * - Every ML Kit call wrapped in `runCatching`.
 * - In-memory string cache across batches to keep navigation/bylines instant.
 * - Never calls `translate.googleapis.com` silently; fallback URL is surfaced for user tap only.
 */
class TranslateEngine(private val context: Context) {

    private val mutex = Mutex()
    private val cache = ConcurrentHashMap<String, String>()
    private val drainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val drainJobs = ConcurrentHashMap<Int, Job>()
    private val modelManager: RemoteModelManager by lazy { RemoteModelManager.getInstance() }

    @Volatile
    private var activeTranslator: Translator? = null

    @Volatile
    private var activePair: Pair<String, String>? = null

    /** True when the device currently has a Wi-Fi transport connected. */
    fun isOnWifi(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching false
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)

    /** True when the device has any validated/active internet transport. */
    fun isOnline(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching false
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    /** Returns whether the ML Kit language model is already stored on disk. */
    suspend fun isModelDownloaded(langCode: String): Boolean = withContext(Dispatchers.IO) {
        val mlCode = toMlKitLang(langCode) ?: return@withContext false
        if (mlCode == TranslateLanguage.ENGLISH) return@withContext true
        runCatching {
            val model = TranslateRemoteModel.Builder(mlCode).build()
            modelManager.isModelDownloaded(model).awaitTask()
        }.getOrDefault(false)
    }

    /** Downloads the ~30 MB language model (indeterminate progress — ML Kit has no progress callback). */
    suspend fun downloadModel(langCode: String, requireWifi: Boolean = false): Result<Unit> =
        withContext(Dispatchers.IO) {
            val mlCode = toMlKitLang(langCode)
                ?: return@withContext Result.failure(IllegalArgumentException("Unsupported language: $langCode"))
            if (!isOnline()) {
                return@withContext Result.failure(IllegalStateException("Offline"))
            }
            runCatching {
                val model = TranslateRemoteModel.Builder(mlCode).build()
                val conditions = DownloadConditions.Builder().apply {
                    if (requireWifi) requireWifi()
                }.build()
                modelManager.download(model, conditions).awaitTask()
                Unit
            }.onFailure {
                Log.w(TAG, "Model download failed for $langCode", it)
            }
        }

    /**
     * Translates the live page in [webView] in place via `evaluateJavascript`.
     * Caller should verify Reader mode is NOT active before invoking.
     */
    suspend fun translateWebView(
        webView: WebView,
        pageUrl: String,
        targetLang: String,
        allowModelDownload: Boolean,
        isReaderActive: Boolean,
        onState: (TabTranslationState) -> Unit,
    ): TabTranslationState {
        if (isReaderActive) {
            return TabTranslationState.Failed(targetLang, TranslateFailureReason.READER_ACTIVE).also(onState)
        }
        val cleanTarget = TranslateLanguages.normalizeCode(targetLang).ifEmpty { TranslateLanguages.DEFAULT_TARGET }
        val fallbackUrl = if (pageUrl.startsWith("http")) {
            TranslatePolicy.buildGoogleTranslateFallbackUrl(pageUrl, cleanTarget)
        } else {
            null
        }
        if (!TranslateLanguages.isSupportedOffline(cleanTarget)) {
            return TabTranslationState.Failed(
                targetLang = cleanTarget,
                reason = TranslateFailureReason.UNSUPPORTED_LANGUAGE,
                fallbackUrl = fallbackUrl,
                originalUrl = pageUrl,
            ).also(onState)
        }

        val hasModel = isModelDownloaded(cleanTarget)
        if (!hasModel) {
            if (!allowModelDownload) {
                return TabTranslationState.Failed(
                    targetLang = cleanTarget,
                    reason = if (isOnline()) TranslateFailureReason.MODEL_DOWNLOAD_REQUIRED else TranslateFailureReason.OFFLINE,
                    fallbackUrl = fallbackUrl,
                    originalUrl = pageUrl,
                ).also(onState)
            }
            onState(TabTranslationState.Downloading(cleanTarget))
            val dl = downloadModel(cleanTarget, requireWifi = false)
            if (dl.isFailure) {
                return TabTranslationState.Failed(
                    targetLang = cleanTarget,
                    reason = if (isOnline()) TranslateFailureReason.MODEL_DOWNLOAD_FAILED else TranslateFailureReason.OFFLINE,
                    fallbackUrl = fallbackUrl,
                    originalUrl = pageUrl,
                ).also(onState)
            }
        }

        val scanRaw = evaluateJs(webView, TranslateJsAgent.buildInstallAndScanScript(cleanTarget))
        val scanObj = runCatching { JSONObject(unwrapJsString(scanRaw)) }.getOrNull()
        val detectedLang = TranslateLanguages.normalizeCode(scanObj?.optString("lang")).ifEmpty { "en" }
        val sourceLang = if (toMlKitLang(detectedLang) != null && detectedLang != cleanTarget) detectedLang else "en"

        onState(TabTranslationState.Translating(cleanTarget, sourceLang))
        Log.d(TAG, "Translating ${UrlForLog.redact(pageUrl)} ($sourceLang -> $cleanTarget)")

        val totalTranslated = drainUpTo(webView, sourceLang, cleanTarget, maxBatches = 6)

        val finalState = TabTranslationState.Translated(cleanTarget, sourceLang, totalTranslated)
        onState(finalState)
        startDrainLoop(webView, sourceLang, cleanTarget)
        return finalState
    }

    /** Drains up to [maxBatches] pending text-node batches from the JS agent. */
    private suspend fun drainUpTo(
        webView: WebView,
        sourceLang: String,
        targetLang: String,
        maxBatches: Int,
    ): Int {
        var total = 0
        repeat(maxBatches) {
            val batchRaw = evaluateJs(webView, TranslateJsAgent.buildNextBatchScript(TranslatePolicy.MAX_BATCH_NODES))
            val arr = runCatching { JSONArray(unwrapJsString(batchRaw)) }.getOrNull() ?: return total
            if (arr.length() == 0) return total

            val translatedPairs = mutableListOf<Pair<Int, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optInt("id", -1)
                val text = obj.optString("text")
                if (id < 0 || text.isBlank()) continue
                val translated = translateString(text, sourceLang, targetLang)
                if (translated != null && translated != text) {
                    translatedPairs.add(id to translated)
                }
            }
            if (translatedPairs.isNotEmpty()) {
                evaluateJs(webView, TranslateJsAgent.buildApplyBatchScript(translatedPairs))
                total += translatedPairs.size
            }
        }
        return total
    }

    /** Keeps translating nodes queued later by `MutationObserver` / `IntersectionObserver` on scroll. */
    private fun startDrainLoop(webView: WebView, sourceLang: String, targetLang: String) {
        val key = System.identityHashCode(webView)
        drainJobs.remove(key)?.cancel()
        val ref = WeakReference(webView)
        val job = drainScope.launch {
            while (isActive) {
                delay(700L)
                val wv = ref.get() ?: break
                val pending = evaluateJs(wv, TranslateJsAgent.buildPendingCountScript())
                    ?.trim()
                    ?.toIntOrNull()
                    ?: break
                if (pending < 0) break
                if (pending > 0) {
                    drainUpTo(wv, sourceLang, targetLang, maxBatches = 2)
                }
            }
            drainJobs.remove(key)
        }
        drainJobs[key] = job
    }

    /** Stops background scroll-drain work for [webView]. */
    fun cancelDrain(webView: WebView) {
        drainJobs.remove(System.identityHashCode(webView))?.cancel()
    }

    /** Restores original page text nodes from the JS `Map` without reloading or cloning DOM. */
    suspend fun restoreOriginal(webView: WebView): Boolean {
        cancelDrain(webView)
        val result = evaluateJs(webView, TranslateJsAgent.buildRestoreScript())
        return result?.trim() == "true"
    }

    private suspend fun translateString(text: String, sourceLang: String, targetLang: String): String? {
        val cacheKey = "$sourceLang|$targetLang|$text"
        cache[cacheKey]?.let { return it }

        val chunks = TranslatePolicy.chunkText(text)
        if (chunks.isEmpty()) return null

        val result = withContext(Dispatchers.IO) {
            mutex.withLock {
                val translator = ensureTranslatorLocked(sourceLang, targetLang) ?: return@withLock null
                val out = StringBuilder()
                for (chunk in chunks) {
                    val piece = runCatching { translator.translate(chunk).awaitTask() }
                        .onFailure { Log.w(TAG, "Chunk translate failed", it) }
                        .getOrNull() ?: return@withLock null
                    if (out.isNotEmpty()) out.append(' ')
                    out.append(piece)
                }
                out.toString()
            }
        }
        if (result != null) {
            cache[cacheKey] = result
        }
        return result
    }

    private fun ensureTranslatorLocked(sourceLang: String, targetLang: String): Translator? {
        val mlSource = toMlKitLang(sourceLang) ?: TranslateLanguage.ENGLISH
        val mlTarget = toMlKitLang(targetLang) ?: return null
        if (mlSource == mlTarget) return null
        val desired = mlSource to mlTarget
        if (activePair == desired && activeTranslator != null) {
            return activeTranslator
        }
        runCatching { activeTranslator?.close() }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(mlSource)
            .setTargetLanguage(mlTarget)
            .build()
        return runCatching { Translation.getClient(options) }
            .onFailure { Log.w(TAG, "Failed to create ML Kit Translator", it) }
            .getOrNull()
            ?.also {
                activeTranslator = it
                activePair = desired
            }
    }

    fun close() {
        drainJobs.values.forEach { it.cancel() }
        drainJobs.clear()
        runCatching { activeTranslator?.close() }
        activeTranslator = null
        activePair = null
        cache.clear()
    }

    private fun toMlKitLang(code: String): String? =
        TranslateLanguage.fromLanguageTag(TranslateLanguages.normalizeCode(code))

    private suspend fun evaluateJs(webView: WebView, script: String): String? =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    webView.evaluateJavascript(script) { value ->
                        if (cont.isActive) cont.resume(value)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private fun unwrapJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching { JSONObject("{\"v\":$raw}").getString("v") }
            .getOrElse { raw.trim('"') }
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { error ->
                if (cont.isActive) cont.resumeWithException(error)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }
}
