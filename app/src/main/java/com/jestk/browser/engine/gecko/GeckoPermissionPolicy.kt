package com.jestk.browser.engine.gecko

import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate

/** Engine-agnostic site permission categories mapped from GeckoView 153 constants. */
enum class GeckoPermissionKind {
    LOCATION,
    NOTIFICATIONS,
    PERSISTENT_STORAGE,
    XR,
    AUTOPLAY_SILENT,
    AUTOPLAY_AUDIBLE,
    DRM_WIDEVINE,
    TRACKING,
    STORAGE_ACCESS,
    LOCAL_DEVICE,
    LOCAL_NETWORK,
    UNKNOWN,
}

/**
 * Pure permission decision engine for [GeckoPermissionBridge].
 *
 * Handles Widevine DRM (Q17), silent autoplay, tracking protection in private tabs, and
 * delegates sensitive site permissions to an injected UI/store decision lookup with safe deny
 * defaults when no user handler is attached.
 */
class GeckoPermissionPolicy(
    private val storedDecision: (origin: String, kind: GeckoPermissionKind) -> Boolean? = { _, _ -> null },
) {
    /** Translates a GeckoView `PermissionDelegate.PERMISSION_*` constant into [GeckoPermissionKind]. */
    fun kindOf(permission: Int): GeckoPermissionKind = when (permission) {
        PermissionDelegate.PERMISSION_GEOLOCATION -> GeckoPermissionKind.LOCATION
        PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> GeckoPermissionKind.NOTIFICATIONS
        PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> GeckoPermissionKind.PERSISTENT_STORAGE
        PermissionDelegate.PERMISSION_XR -> GeckoPermissionKind.XR
        PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> GeckoPermissionKind.AUTOPLAY_SILENT
        PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> GeckoPermissionKind.AUTOPLAY_AUDIBLE
        PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> GeckoPermissionKind.DRM_WIDEVINE
        PermissionDelegate.PERMISSION_TRACKING -> GeckoPermissionKind.TRACKING
        PermissionDelegate.PERMISSION_STORAGE_ACCESS -> GeckoPermissionKind.STORAGE_ACCESS
        PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS -> GeckoPermissionKind.LOCAL_DEVICE
        PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS -> GeckoPermissionKind.LOCAL_NETWORK
        else -> GeckoPermissionKind.UNKNOWN
    }

    /**
     * Resolves a content permission request to `ContentPermission.VALUE_ALLOW`, `VALUE_DENY`,
     * or `VALUE_PROMPT`.
     */
    fun decide(
        origin: String,
        permission: Int,
        isPrivateMode: Boolean,
    ): Int {
        val kind = kindOf(permission)
        storedDecision(origin, kind)?.let { allowed ->
            return if (allowed) {
                PermissionDelegate.ContentPermission.VALUE_ALLOW
            } else {
                PermissionDelegate.ContentPermission.VALUE_DENY
            }
        }
        return when (kind) {
            GeckoPermissionKind.AUTOPLAY_SILENT -> PermissionDelegate.ContentPermission.VALUE_ALLOW
            GeckoPermissionKind.TRACKING -> if (isPrivateMode) {
                PermissionDelegate.ContentPermission.VALUE_DENY
            } else {
                PermissionDelegate.ContentPermission.VALUE_PROMPT
            }
            GeckoPermissionKind.DRM_WIDEVINE,
            GeckoPermissionKind.LOCATION,
            GeckoPermissionKind.NOTIFICATIONS,
            GeckoPermissionKind.PERSISTENT_STORAGE,
            GeckoPermissionKind.AUTOPLAY_AUDIBLE,
            GeckoPermissionKind.XR,
            GeckoPermissionKind.STORAGE_ACCESS,
            GeckoPermissionKind.LOCAL_DEVICE,
            GeckoPermissionKind.LOCAL_NETWORK,
            -> PermissionDelegate.ContentPermission.VALUE_PROMPT
            GeckoPermissionKind.UNKNOWN -> PermissionDelegate.ContentPermission.VALUE_DENY
        }
    }
}

/** Callback surface for displaying site/Android/media permission dialogs in the UI layer. */
interface GeckoPermissionPromptHandler {
    fun onContentPermissionPrompt(
        origin: String,
        kind: GeckoPermissionKind,
        onResult: (allowed: Boolean) -> Unit,
    ) = onResult(false)

    fun onAndroidPermissionsRequest(
        permissions: Array<String>,
        onResult: (granted: Boolean) -> Unit,
    ) = onResult(false)

    fun onMediaPermissionRequest(
        origin: String,
        video: Array<PermissionDelegate.MediaSource>?,
        audio: Array<PermissionDelegate.MediaSource>?,
        callback: PermissionDelegate.MediaCallback,
    ) = callback.reject()
}

/**
 * [PermissionDelegate] wrapping [GeckoPermissionPolicy] and a rebindable UI prompt handler
 * (Activity-leak-safe across rotation, Q7).
 */
class GeckoPermissionBridge(
    private val policy: GeckoPermissionPolicy = GeckoPermissionPolicy(),
    private var promptHandler: GeckoPermissionPromptHandler? = null,
) : PermissionDelegate {

    fun rebindPromptHandler(handler: GeckoPermissionPromptHandler?) {
        promptHandler = handler
    }

    override fun onContentPermissionRequest(
        session: GeckoSession,
        perm: PermissionDelegate.ContentPermission,
    ): GeckoResult<Int> {
        val origin = perm.uri.orEmpty()
        val initial = policy.decide(
            origin = origin,
            permission = perm.permission,
            isPrivateMode = perm.privateMode,
        )
        if (initial != PermissionDelegate.ContentPermission.VALUE_PROMPT) {
            return GeckoResult.fromValue(initial)
        }
        val handler = promptHandler
            ?: return GeckoResult.fromValue(PermissionDelegate.ContentPermission.VALUE_DENY)
        val result = GeckoResult<Int>()
        handler.onContentPermissionPrompt(origin, policy.kindOf(perm.permission)) { allowed ->
            result.complete(
                if (allowed) PermissionDelegate.ContentPermission.VALUE_ALLOW
                else PermissionDelegate.ContentPermission.VALUE_DENY,
            )
        }
        return result
    }

    override fun onAndroidPermissionsRequest(
        session: GeckoSession,
        permissions: Array<String>?,
        callback: PermissionDelegate.Callback,
    ) {
        val requested = permissions ?: return callback.reject()
        val handler = promptHandler ?: return callback.reject()
        handler.onAndroidPermissionsRequest(requested) { granted ->
            if (granted) callback.grant() else callback.reject()
        }
    }

    override fun onMediaPermissionRequest(
        session: GeckoSession,
        uri: String,
        video: Array<PermissionDelegate.MediaSource>?,
        audio: Array<PermissionDelegate.MediaSource>?,
        callback: PermissionDelegate.MediaCallback,
    ) {
        val handler = promptHandler ?: return callback.reject()
        handler.onMediaPermissionRequest(uri, video, audio, callback)
    }
}
