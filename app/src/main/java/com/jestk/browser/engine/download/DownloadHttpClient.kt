package com.jestk.browser.engine.download

import android.util.Log
import android.webkit.CookieManager
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private const val TAG = "HoriDownloadManager"
private const val MAX_REQUESTS = 64
private const val MAX_REQUESTS_PER_HOST = 16
private const val MAX_IDLE_CONNECTIONS = 24
private const val KEEP_ALIVE_MINUTES = 5L

/** Where a download's cookies live: the cookie store of the WebView profile its tab used. */
internal interface DownloadCookieStore {
    fun cookiesFor(url: String): String?
    fun save(url: String, setCookie: String)
}

private class WebViewCookieStore(private val manager: CookieManager) : DownloadCookieStore {
    override fun cookiesFor(url: String): String? = manager.getCookie(url)
    override fun save(url: String, setCookie: String) = manager.setCookie(url, setCookie)
}

/** The request tag that says which store a request uses; a null [store] sends and keeps no cookies. */
internal class DownloadCookies(val store: DownloadCookieStore?)

/**
 * The cookie store of [profileName]. Tabs keep cookies in their own WebView profile, not in the
 * default `CookieManager.getInstance()`, so a download that needs the page's login must read the
 * same profile. No profile (an old record, or a WebView without multi-profile support) means the
 * default store, as every tab then uses it; a profile that no longer exists means no cookies.
 */
internal suspend fun webViewCookieStore(profileName: String?): DownloadCookieStore? {
    val defaultStore = { WebViewCookieStore(CookieManager.getInstance()) }
    if (profileName == null) return runCatching(defaultStore).getOrNull()
    // ProfileStore is a UI-thread API; the cookie manager it returns works on any thread.
    return withContext(Dispatchers.Main) {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getProfile(profileName)?.cookieManager?.let(::WebViewCookieStore)
            } else {
                defaultStore()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read the cookie store of profile $profileName, continuing without cookies", t)
            null
        }
    }
}

/** Sends and keeps cookies per hop (redirects included) in the store the request is tagged with. */
private val cookieInterceptor = Interceptor { chain ->
    val request = chain.request()
    val store = request.tag(DownloadCookies::class.java)?.store ?: return@Interceptor chain.proceed(request)
    val url = request.url.toString()
    val cookies = try {
        store.cookiesFor(url)
    } catch (e: Throwable) {
        Log.w(TAG, "Failed to read cookies for request, continuing without cookies", e)
        null
    }
    val response = chain.proceed(if (cookies.isNullOrEmpty()) request else request.newBuilder().header("Cookie", cookies).build())
    try {
        response.headers("Set-Cookie").forEach { store.save(url, it) }
    } catch (e: Throwable) {
        Log.w(TAG, "Failed to keep cookies from response for ${request.url.host}", e)
    }
    response
}

internal fun createDownloadHttpClient(): OkHttpClient {
    val dispatcher = Dispatcher().apply {
        maxRequests = MAX_REQUESTS
        maxRequestsPerHost = MAX_REQUESTS_PER_HOST
    }
    val pool = ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_MINUTES, TimeUnit.MINUTES)
    return OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .connectionPool(pool)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .addNetworkInterceptor(cookieInterceptor)
        .build()
}
