package com.jestk.browser.debug

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import com.jestk.browser.engine.gecko.GeckoRuntimeHolder
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

private const val TAG = "GeckoSmokeActivity"
private const val SMOKE_URL = "https://example.com"

/**
 * Debug-only proof-of-life screen for Phase 1.3.
 * Excluded from release builds (lives strictly under src/debug).
 */
class GeckoSmokeActivity : Activity() {
    private var geckoView: GeckoView? = null
    private var session: GeckoSession? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = GeckoView(this)
        val root = FrameLayout(this).apply {
            addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        setContentView(root)
        geckoView = view

        val runtime = GeckoRuntimeHolder.getOrCreate(this)
        runtime.webExtensionController.list().accept(
            { extensions ->
                Log.i(TAG, "WebExtensionController ready; installed=${extensions?.size ?: 0}")
            },
            { error ->
                Log.w(TAG, "WebExtensionController list failed", error)
            },
        )

        val geckoSession = GeckoSession()
        geckoSession.open(runtime)
        view.setSession(geckoSession)
        geckoSession.loadUri(SMOKE_URL)
        session = geckoSession
    }

    override fun onDestroy() {
        geckoView?.releaseSession()
        session?.close()
        session = null
        geckoView = null
        super.onDestroy()
    }
}
