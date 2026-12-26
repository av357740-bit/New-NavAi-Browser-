// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R
import kotlin.math.roundToInt

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun MoviePlayerControlsOverlay(
    state: MoviePlayerUiState,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenExternal: () -> Unit,
    onRotateClick: () -> Unit,
    onScreenshotClick: () -> Unit,
    controller: MoviePlayerController,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (state.isBuffering && !state.hasError) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = PlayerAccentCyan, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                if (!state.downloadComplete && state.downloadTotalBytes > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.player_buffering_download_pct, (state.downloadFraction * 100f).roundToInt()),
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        if (state.gestureHud.kind != MovieGestureHudKind.NONE) {
            GestureHudCard(hud = state.gestureHud, modifier = Modifier.align(Alignment.Center))
        }

        if (state.isControlsLocked) {
            AnimatedVisibility(
                visible = state.controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp),
            ) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.7f), onClick = { controller.toggleControlsLocked() }) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, stringResource(R.string.player_unlock), tint = PlayerAccentCyan)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.player_unlock), color = Color.White, fontSize = 13.sp)
                    }
                }
            }
            return@Box
        }

        AnimatedVisibility(visible = state.controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                TopPlayerBar(state, onBack, onEnterPip, onOpenExternal, { controller.setActiveSheet(MovieSheetType.MORE_TOOLS) }, Modifier.align(Alignment.TopCenter))
                CenterPlaybackCluster(state, controller, Modifier.align(Alignment.Center))
                BottomPlayerBar(state, controller, onRotateClick, onScreenshotClick, onOpenExternal, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun CenterPlaybackCluster(state: MoviePlayerUiState, controller: MoviePlayerController, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        if (state.canPlayPrevious) {
            IconButton(
                onClick = { controller.switchQueueIndex(state.queueIndex - 1) },
                modifier = Modifier.size(46.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) { Icon(Icons.Default.SkipPrevious, stringResource(R.string.player_previous), tint = Color.White) }
        }
        IconButton(
            onClick = { controller.skipBy(-state.skipSeconds * 1000L, isDoubleTap = true) },
            modifier = Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
        ) { Icon(Icons.Default.FastRewind, stringResource(R.string.player_rewind), tint = Color.White) }
        IconButton(
            onClick = { controller.togglePlayPause() },
            modifier = Modifier.size(64.dp).background(Color.Black.copy(alpha = 0.62f), CircleShape),
        ) {
            Icon(
                if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                tint = Color.White,
                modifier = Modifier.size(38.dp),
            )
        }
        IconButton(
            onClick = { controller.skipBy(state.skipSeconds * 1000L, isDoubleTap = true) },
            modifier = Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
        ) { Icon(Icons.Default.FastForward, stringResource(R.string.player_forward), tint = Color.White) }
        if (state.canPlayNext) {
            IconButton(
                onClick = { controller.switchQueueIndex(state.queueIndex + 1) },
                modifier = Modifier.size(46.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) { Icon(Icons.Default.SkipNext, stringResource(R.string.player_next), tint = Color.White) }
        }
    }
}

@Composable
private fun TopPlayerBar(
    state: MoviePlayerUiState,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenExternal: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.player_back), tint = Color.White) }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                state.title.ifBlank { stringResource(R.string.player_default_title) },
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!state.downloadComplete) {
                Text(
                    stringResource(R.string.player_downloading_live, (state.downloadFraction * 100f).roundToInt()),
                    color = PlayerDownloadedGreen, fontSize = 11.sp, maxLines = 1,
                )
            }
        }
        IconButton(onClick = onEnterPip) { Icon(Icons.Default.PictureInPictureAlt, stringResource(R.string.player_pip), tint = Color.White) }
        IconButton(onClick = onOpenExternal) { Icon(Icons.Default.OpenInNew, stringResource(R.string.player_open_external), tint = Color.White) }
        IconButton(onClick = onMoreClick) { Icon(Icons.Default.MoreVert, stringResource(R.string.player_more), tint = Color.White) }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun BottomPlayerBar(
    state: MoviePlayerUiState,
    controller: MoviePlayerController,
    onRotateClick: () -> Unit,
    onScreenshotClick: () -> Unit,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        DualProgressSeekBar(
            state.positionMs, state.bufferedPositionMs, state.durationMs,
            state.downloadTotalBytes, state.downloadRanges, state.downloadComplete,
            state.loopStartMs, state.loopEndMs, { controller.seekTo(it) },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(MoviePlayerUtils.formatTime(state.positionMs), color = Color.White, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton({ controller.toggleControlsLocked() }, Modifier.size(36.dp)) { Icon(Icons.Default.LockOpen, stringResource(R.string.player_lock), tint = Color.White, modifier = Modifier.size(20.dp)) }
                IconButton({ controller.setActiveSheet(MovieSheetType.AUDIO_EQ) }, Modifier.size(36.dp)) { Icon(Icons.Default.Equalizer, stringResource(R.string.player_audio_eq), tint = Color.White, modifier = Modifier.size(20.dp)) }
                IconButton({ controller.setActiveSheet(MovieSheetType.SUBTITLES) }, Modifier.size(36.dp)) { Icon(Icons.Default.ClosedCaption, stringResource(R.string.player_subtitles), tint = if (state.subtitlesEnabled) PlayerAccentCyan else Color.White, modifier = Modifier.size(20.dp)) }
                IconButton({ controller.setActiveSheet(MovieSheetType.SPEED) }, Modifier.size(36.dp)) { Text(MoviePlayerUtils.formatSpeed(state.playbackSpeed), color = PlayerAccentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                IconButton({ controller.cycleResizeMode() }, Modifier.size(36.dp)) { Icon(Icons.Default.AspectRatio, stringResource(R.string.player_aspect_mode), tint = Color.White, modifier = Modifier.size(20.dp)) }
                IconButton(onRotateClick, Modifier.size(36.dp)) { Icon(Icons.Default.ScreenRotation, stringResource(R.string.player_rotate), tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            Text(MoviePlayerUtils.formatTime(state.durationMs), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickChip(Icons.Default.Speed, MoviePlayerUtils.formatSpeed(state.playbackSpeed), state.playbackSpeed != 1f) { controller.setActiveSheet(MovieSheetType.SPEED) }
            QuickChip(Icons.Default.AspectRatio, resizeModeLabel(state.resizeMode), state.resizeMode != MovieResizeMode.FIT) { controller.cycleResizeMode() }
            QuickChip(Icons.Default.Headphones, stringResource(R.string.player_bg_audio), state.isBackgroundAudioEnabled) { controller.toggleBackgroundAudio() }
            QuickChip(Icons.Default.NightlightRound, stringResource(R.string.player_night_filter), state.isNightFilterEnabled) { controller.toggleNightFilter() }
            QuickChip(Icons.Default.Flip, stringResource(R.string.player_mirror), state.isMirrored) { controller.toggleMirrored() }
            QuickChip(Icons.Default.CameraAlt, stringResource(R.string.player_screenshot), false, onScreenshotClick)
            QuickChip(
                if (state.repeatMode == MovieRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                stringResource(when (state.repeatMode) { MovieRepeatMode.OFF -> R.string.player_repeat_off; MovieRepeatMode.ONE -> R.string.player_repeat_one; MovieRepeatMode.ALL -> R.string.player_repeat_all }),
                state.repeatMode != MovieRepeatMode.OFF,
            ) { controller.cycleRepeatMode() }
            QuickChip(
                Icons.Default.Repeat,
                when { state.hasAbLoop -> stringResource(R.string.player_ab_active); state.loopStartMs != null -> stringResource(R.string.player_ab_set_b); else -> stringResource(R.string.player_ab_loop) },
                state.loopStartMs != null,
            ) { controller.setAbLoopPoint() }
            QuickChip(Icons.Default.Timer, stringResource(R.string.player_sleep_timer), state.sleepTimer != MovieSleepTimer.OFF) { controller.setActiveSheet(MovieSheetType.MORE_TOOLS) }
            QuickChip(Icons.Default.OpenInNew, stringResource(R.string.player_external_short), false, onOpenExternal)
            QuickChip(Icons.Default.Info, stringResource(R.string.player_info_short), false) { controller.setActiveSheet(MovieSheetType.VIDEO_INFO) }
        }
    }
}

@Composable
private fun QuickChip(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        leadingIcon = { Icon(icon, null, modifier = Modifier.size(15.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.White.copy(alpha = 0.12f),
            labelColor = Color.White,
            iconColor = Color.White,
            selectedContainerColor = PlayerAccentCyan.copy(alpha = 0.28f),
            selectedLabelColor = PlayerAccentCyan,
            selectedLeadingIconColor = PlayerAccentCyan,
        ),
        border = null,
    )
}
