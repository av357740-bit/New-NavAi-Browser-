package com.jestk.browser.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Visual fallback descriptor for known extensions when a decoded bitmap is not yet cached. */
internal enum class ExtensionBrandIconKind {
    SHIELD_ADBLOCK,
    DARK_MODE,
    PASSWORD_KEY,
    SKIP_SPONSOR,
    USERSCRIPT_CODE,
    DISLIKE,
    PRIVACY_BADGER,
    COOKIE,
    SINGLE_FILE,
    REDIRECTOR,
    GENERIC,
}

internal data class ExtensionBrandStyle(
    val kind: ExtensionBrandIconKind,
    val backgroundArgb: Long,
    val tintArgb: Long = 0xFFFFFFFF,
)

/**
 * Maps known Mozilla/Quetta extension IDs and names to crisp, unmistakable vector styling.
 * Pure Kotlin so unit tests verify icon mapping without Robolectric.
 */
internal fun resolveExtensionBrandStyle(id: String, name: String): ExtensionBrandStyle {
    val key = "${id.lowercase()} ${name.lowercase()}"
    return when {
        "ublock" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.SHIELD_ADBLOCK, 0xFF8B1111)
        "adguard" in key || "adblock" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.SHIELD_ADBLOCK, 0xFF1F7A5C)
        "darkreader" in key || "dark reader" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.DARK_MODE, 0xFF1E293B, 0xFFFDE047)
        "bitwarden" in key || "446900e4-71c2" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.PASSWORD_KEY, 0xFF175DDC)
        "sponsorblock" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.SKIP_SPONSOR, 0xFFDC2626)
        "violentmonkey" in key || "tampermonkey" in key || "aecec67f-0d10" in key ->
            ExtensionBrandStyle(ExtensionBrandIconKind.USERSCRIPT_CODE, 0xFF334155)
        "dislike" in key || "762f9885-5a13" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.DISLIKE, 0xFF0F172A)
        "badger" in key || "privacy" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.PRIVACY_BADGER, 0xFFD97706)
        "cookie" in key || "idcac" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.COOKIE, 0xFF92400E)
        "singlefile" in key || "single-file" in key || "531906d3-e22f" in key ->
            ExtensionBrandStyle(ExtensionBrandIconKind.SINGLE_FILE, 0xFF0284C7)
        "redirector" in key -> ExtensionBrandStyle(ExtensionBrandIconKind.REDIRECTOR, 0xFF4F46E5)
        else -> ExtensionBrandStyle(ExtensionBrandIconKind.GENERIC, 0xFF475569)
    }
}

private fun ExtensionBrandIconKind.toVector(): ImageVector = when (this) {
    ExtensionBrandIconKind.SHIELD_ADBLOCK -> Icons.Outlined.Shield
    ExtensionBrandIconKind.DARK_MODE -> Icons.Outlined.DarkMode
    ExtensionBrandIconKind.PASSWORD_KEY -> Icons.Outlined.Key
    ExtensionBrandIconKind.SKIP_SPONSOR -> Icons.Outlined.FastForward
    ExtensionBrandIconKind.USERSCRIPT_CODE -> Icons.Outlined.Code
    ExtensionBrandIconKind.DISLIKE -> Icons.Outlined.ThumbDown
    ExtensionBrandIconKind.PRIVACY_BADGER -> Icons.Outlined.VerifiedUser
    ExtensionBrandIconKind.COOKIE -> Icons.Outlined.Cookie
    ExtensionBrandIconKind.SINGLE_FILE -> Icons.Outlined.Description
    ExtensionBrandIconKind.REDIRECTOR -> Icons.Outlined.SwapHoriz
    ExtensionBrandIconKind.GENERIC -> Icons.Outlined.Extension
}

/**
 * Renders the genuine WebExtension icon [bitmap] decoded from GeckoView when available,
 * falling back to a recognizable brand vector icon (never a plain letter circle).
 */
@Composable
internal fun ExtensionIconView(
    extensionId: String,
    extensionName: String,
    bitmap: Bitmap? = null,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val shape = RoundedCornerShape(8.dp)
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = extensionName,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
    } else {
        val style = remember(extensionId, extensionName) {
            resolveExtensionBrandStyle(extensionId, extensionName)
        }
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Color(style.backgroundArgb)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = style.kind.toVector(),
                contentDescription = extensionName,
                tint = Color(style.tintArgb),
                modifier = Modifier.size(size * 0.64f),
            )
        }
    }
}
