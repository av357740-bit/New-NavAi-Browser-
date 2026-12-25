package com.jestk.browser.engine.gecko

import android.content.Context
import android.graphics.Bitmap
import android.widget.FrameLayout
import kotlinx.coroutines.suspendCancellableCoroutine
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import kotlin.coroutines.resume

/**
 * Host container wrapping Mozilla's [GeckoView] for Compose/Android integration.
 *
 * Defaults to [GeckoView.BACKEND_TEXTURE_VIEW] so Gecko composes cleanly inside Jetpack Compose
 * `Box` / `graphicsLayer` / opaque dark `.background()` without SurfaceView punch-through turning
 * loaded search results solid black. Exposes dynamic toolbar / clipping controls for clean IME
 * keyboard handling (Q6), and supports [rebind] across Activity recreation (Q7).
 */
class GeckoViewHost(
    context: Context,
    val backend: Int = GeckoView.BACKEND_TEXTURE_VIEW,
    val geckoView: GeckoView = GeckoView(context),
) : FrameLayout(context) {
    private var activityContextProvider: (() -> Context?)? = null

    init {
        geckoView.setViewBackend(backend)
        if (geckoView.parent == null) {
            addView(
                geckoView,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
        }
    }

    /**
     * Rebinds the Activity context delegate without recreating [geckoView] or the attached
     * [GeckoSession], preventing leaks across configuration changes (Q7).
     */
    fun rebind(activityProvider: () -> Context?) {
        activityContextProvider = activityProvider
        geckoView.setActivityContextDelegate(
            GeckoView.ActivityContextDelegate { activityContextProvider?.invoke() },
        )
    }

    /** Attaches [session], safely releasing any previously attached session first. */
    fun attachSession(session: GeckoSession) {
        val current = geckoView.session
        if (current === session) return
        if (current != null) {
            geckoView.releaseSession()
        }
        geckoView.setSession(session)
    }

    /** Releases the currently attached [GeckoSession] without closing it. */
    fun detachSession(): GeckoSession? =
        if (geckoView.session != null) geckoView.releaseSession() else null

    /** Applies the maximum dynamic toolbar height for smooth scroll and IME layout (Q6). */
    fun setDynamicToolbarMaxHeight(heightPx: Int) {
        geckoView.setDynamicToolbarMaxHeight(heightPx.coerceAtLeast(0))
    }

    /** Applies vertical clipping so Gecko content never jumps under the IME keyboard (Q6). */
    fun setVerticalClipping(clipPx: Int) {
        geckoView.setVerticalClipping(clipPx)
    }

    /** Captures a thumbnail bitmap from the SurfaceView-backed [GeckoView] (Q5). */
    suspend fun capturePixels(): Bitmap? = suspendCancellableCoroutine { cont ->
        runCatching {
            geckoView.capturePixels().accept(
                { bitmap -> if (cont.isActive) cont.resume(bitmap) },
                { if (cont.isActive) cont.resume(null) },
            )
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }
}
