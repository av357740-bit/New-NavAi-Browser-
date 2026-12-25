package com.jestk.browser.ui.overlays

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.jestk.browser.R
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.ui.components.ExtensionIconView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

internal const val EXTENSION_POPUP_HEIGHT_FRACTION = 0.77f
internal const val EXTENSION_POPUP_DISMISS_DRAG_DP = 110f

/**
 * 77%-height bottom sheet rendering an extension's **live interactive `GeckoView` popup session**.
 * - Tapping anywhere on the page scrim above the sheet closes it smoothly.
 * - Dragging downward from the top handle/header slides the sheet down in reverse and closes it.
 */
@Composable
internal fun ExtensionPopupSheetView(
    extension: BrowserExtensionSummary,
    iconBitmap: Bitmap?,
    livePopupSession: GeckoSession?,
    onRequestLivePopup: () -> Unit,
    onDisposeLivePopup: () -> Unit,
    optionsUrl: String?,
    onBackToList: () -> Unit,
    onOpenInTab: (String) -> Unit,
    onEnableExtension: () -> Unit,
    onManageExtensions: () -> Unit,
) {
    var isLoading by remember(extension.id) { mutableStateOf(extension.enabled) }
    val dragOffsetY = remember(extension.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dismissThresholdPx = with(LocalDensity.current) { EXTENSION_POPUP_DISMISS_DRAG_DP.dp.toPx() }
    val dismissDownward: () -> Unit = {
        scope.launch {
            dragOffsetY.animateTo(
                targetValue = dismissThresholdPx * 3.5f,
                animationSpec = tween(durationMillis = 190),
            )
            onBackToList()
        }
    }

    LaunchedEffect(extension.id, extension.enabled) {
        if (extension.enabled) {
            onRequestLivePopup()
            delay(450)
            isLoading = false
        }
    }

    DisposableEffect(extension.id) {
        onDispose { onDisposeLivePopup() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Tap-outside backdrop above the popup sheet.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissDownward,
                ),
        )

        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(EXTENSION_POPUP_HEIGHT_FRACTION)
                .graphicsLayer { translationY = dragOffsetY.value },
        ) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(extension.id, dismissThresholdPx) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY.value >= dismissThresholdPx) {
                                        dismissDownward()
                                    } else {
                                        scope.launch { dragOffsetY.animateTo(0f, tween(160)) }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { dragOffsetY.animateTo(0f, tween(160)) }
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    scope.launch { dragOffsetY.snapTo(next) }
                                },
                            )
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExtensionIconView(
                            extensionId = extension.id,
                            extensionName = extension.name,
                            bitmap = iconBitmap,
                            size = 28.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = extension.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (!optionsUrl.isNullOrBlank()) {
                                    onOpenInTab(optionsUrl)
                                } else {
                                    onManageExtensions()
                                }
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = stringResource(R.string.extensions_panel_open_in_tab),
                            )
                        }
                    }
                }
                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (extension.enabled && livePopupSession != null) {
                    AndroidView(
                        factory = { ctx ->
                            GeckoView(ctx).apply {
                                setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                                setSession(livePopupSession)
                            }
                        },
                        update = { view ->
                            if (view.session !== livePopupSession) {
                                view.releaseSession()
                                view.setSession(livePopupSession)
                            }
                        },
                        onRelease = { view -> view.releaseSession() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (!extension.enabled) {
                            Text(
                                text = stringResource(R.string.extensions_panel_disabled_message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onEnableExtension) {
                                Text(stringResource(R.string.extensions_panel_enable))
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.extensions_panel_popup_fallback),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = dismissDownward) {
                                    Text(stringResource(R.string.extensions_popup_close))
                                }
                                Button(
                                    onClick = {
                                        if (!optionsUrl.isNullOrBlank()) {
                                            onOpenInTab(optionsUrl)
                                        } else {
                                            onManageExtensions()
                                        }
                                    },
                                ) {
                                    Text(stringResource(R.string.extensions_panel_open_in_tab))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
