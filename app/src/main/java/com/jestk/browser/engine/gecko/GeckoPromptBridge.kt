package com.jestk.browser.engine.gecko

import android.content.Context
import android.net.Uri
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import java.lang.ref.WeakReference

/**
 * UI-layer contract for rendering GeckoView prompts (`alert`, `confirm`, `prompt`, file picker,
 * HTTP basic auth, color, date/time) without binding dialogs directly to a [GeckoSession].
 */
interface GeckoPromptHandler {
    fun context(): Context? = null

    fun onAlert(title: String?, message: String?, onDismiss: () -> Unit) = onDismiss()

    fun onConfirm(title: String?, message: String?, onResult: (confirmed: Boolean) -> Unit) =
        onResult(false)

    fun onTextInput(
        title: String?,
        message: String?,
        defaultValue: String?,
        onResult: (value: String?) -> Unit,
    ) = onResult(null)

    fun onFilePicker(
        mimeTypes: List<String>,
        allowMultiple: Boolean,
        captureRequested: Boolean,
        onResult: (uris: List<Uri>?) -> Unit,
    ) = onResult(null)

    fun onBasicAuth(
        title: String?,
        message: String?,
        targetUri: String?,
        onResult: (username: String, password: String) -> Unit,
        onCancel: () -> Unit,
    ) = onCancel()

    fun onColor(defaultColor: String?, onResult: (color: String?) -> Unit) = onResult(null)

    fun onDateTime(type: Int, defaultValue: String?, onResult: (value: String?) -> Unit) =
        onResult(null)
}

/**
 * Leak-safe [PromptDelegate] that holds a [WeakReference] to the active [GeckoPromptHandler]
 * so Activity rotation never leaks dialogs or crashes live sessions (Q7).
 *
 * Autofill & WebAuthn/Passkeys (`onLoginSelect`, `onLoginSave`, `onWebAuthnRelatedOriginPrompt`)
 * intentionally fall through to default GeckoView / Android Autofill / `play-services-fido`.
 */
class GeckoPromptBridge(
    initialHandler: GeckoPromptHandler? = null,
) : PromptDelegate {
    @Volatile
    private var handlerRef: WeakReference<GeckoPromptHandler>? =
        initialHandler?.let { WeakReference(it) }

    /** Rebinds the UI prompt owner on Activity create/destroy (Q7). */
    fun rebindHandler(handler: GeckoPromptHandler?) {
        handlerRef = handler?.let { WeakReference(it) }
    }

    /** Returns the currently attached handler if still alive. */
    fun currentHandler(): GeckoPromptHandler? = handlerRef?.get()

    override fun onAlertPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.AlertPrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val handler = handlerRef?.get() ?: return null
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        handler.onAlert(prompt.title, prompt.message) {
            result.complete(prompt.dismiss())
        }
        return result
    }

    override fun onButtonPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.ButtonPrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val handler = handlerRef?.get() ?: return null
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        handler.onConfirm(prompt.title, prompt.message) { confirmed ->
            val response = if (confirmed) {
                prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE)
            } else {
                prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE)
            }
            result.complete(response)
        }
        return result
    }

    override fun onTextPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.TextPrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val handler = handlerRef?.get() ?: return null
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        handler.onTextInput(prompt.title, prompt.message, prompt.defaultValue) { value ->
            result.complete(if (value != null) prompt.confirm(value) else prompt.dismiss())
        }
        return result
    }

    override fun onFilePrompt(
        session: GeckoSession,
        prompt: PromptDelegate.FilePrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val handler = handlerRef?.get() ?: return null
        val ctx = handler.context() ?: return null
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        val mimeTypes = prompt.mimeTypes?.toList().orEmpty()
        val allowMultiple = prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE
        val captureRequested = prompt.capture != PromptDelegate.FilePrompt.Capture.NONE
        handler.onFilePicker(mimeTypes, allowMultiple, captureRequested) { uris ->
            val response = when {
                uris.isNullOrEmpty() -> prompt.dismiss()
                uris.size == 1 -> prompt.confirm(ctx, uris.first())
                else -> prompt.confirm(ctx, uris.toTypedArray())
            }
            result.complete(response)
        }
        return result
    }

    override fun onAuthPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.AuthPrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val handler = handlerRef?.get() ?: return null
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        handler.onBasicAuth(
            title = prompt.title,
            message = prompt.message,
            targetUri = prompt.authOptions?.uri,
            onResult = { user, pass -> result.complete(prompt.confirm(user, pass)) },
            onCancel = { result.complete(prompt.dismiss()) },
        )
        return result
    }

    override fun onColorPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.ColorPrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val handler = handlerRef?.get() ?: return null
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        handler.onColor(prompt.defaultValue) { color ->
            result.complete(if (color != null) prompt.confirm(color) else prompt.dismiss())
        }
        return result
    }

    override fun onDateTimePrompt(
        session: GeckoSession,
        prompt: PromptDelegate.DateTimePrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val handler = handlerRef?.get() ?: return null
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        handler.onDateTime(prompt.type, prompt.defaultValue) { value ->
            result.complete(if (value != null) prompt.confirm(value) else prompt.dismiss())
        }
        return result
    }
}
