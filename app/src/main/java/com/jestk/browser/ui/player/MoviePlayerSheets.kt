// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import com.jestk.browser.R
import kotlin.math.roundToInt

/** Renders the active bottom sheet or info dialog for Speed, Audio/EQ, Subtitles, More Tools, and Video Info. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun MoviePlayerSheetsHost(
    state: MoviePlayerUiState,
    controller: MoviePlayerController,
    onPickSubtitleFile: () -> Unit,
    onScreenshot: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val dismiss = { controller.setActiveSheet(MovieSheetType.NONE) }
    when (state.activeSheet) {
        MovieSheetType.NONE -> Unit
        MovieSheetType.SPEED -> ModalBottomSheet(onDismissRequest = dismiss) { SpeedSheetContent(state, controller) }
        MovieSheetType.AUDIO_EQ -> ModalBottomSheet(onDismissRequest = dismiss) { AudioEqSheetContent(state, controller) }
        MovieSheetType.SUBTITLES -> ModalBottomSheet(onDismissRequest = dismiss) { SubtitlesSheetContent(state, controller, onPickSubtitleFile) }
        MovieSheetType.MORE_TOOLS -> ModalBottomSheet(onDismissRequest = dismiss) {
            MoreToolsSheetContent(state, controller, onScreenshot, onOpenExternal, onShare, onDelete, dismiss)
        }
        MovieSheetType.VIDEO_INFO -> VideoInfoDialog(state.videoInfo, onDismiss = dismiss)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun SpeedSheetContent(state: MoviePlayerUiState, controller: MoviePlayerController) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState())) {
        SheetTitle(stringResource(R.string.player_speed_title, MoviePlayerUtils.formatSpeed(state.playbackSpeed)))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoviePlayerConstants.SPEED_PRESETS.forEach { sp ->
                FilterChip(
                    selected = kotlin.math.abs(state.playbackSpeed - sp) < 0.01f,
                    onClick = { controller.setPlaybackSpeed(sp) },
                    label = { Text(MoviePlayerUtils.formatSpeed(sp)) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.player_long_press_speed), fontWeight = FontWeight.Medium, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoviePlayerConstants.LONG_PRESS_SPEEDS.forEach { sp ->
                FilterChip(
                    selected = kotlin.math.abs(state.longPressSpeed - sp) < 0.01f,
                    onClick = { controller.setLongPressSpeed(sp) },
                    label = { Text(MoviePlayerUtils.formatSpeed(sp)) },
                )
            }
        }
        ToggleRow(stringResource(R.string.player_skip_silence), state.skipSilence) { controller.toggleSkipSilence() }
        Spacer(Modifier.height(20.dp))
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun AudioEqSheetContent(state: MoviePlayerUiState, controller: MoviePlayerController) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState())) {
        SheetTitle(stringResource(R.string.player_audio_eq))
        if (state.audioTracks.isNotEmpty()) {
            Text(stringResource(R.string.player_audio_tracks), fontWeight = FontWeight.Medium, fontSize = 13.sp)
            state.audioTracks.forEach { track ->
                Row(
                    Modifier.fillMaxWidth().clickable { controller.selectTrack(C.TRACK_TYPE_AUDIO, track) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (track.isSelected) "● " else "○ ", fontWeight = FontWeight.Bold)
                    Text(track.label, fontSize = 14.sp)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
        }
        Text(stringResource(R.string.player_volume_boost, state.volumeBoostPercent), fontSize = 13.sp)
        Slider(
            value = state.volumeBoostPercent.toFloat(),
            onValueChange = { controller.setVolumeBoost(it.roundToInt()) },
            valueRange = 100f..MoviePlayerConstants.MAX_VOLUME_BOOST_PERCENT.toFloat(),
        )
        Text(stringResource(R.string.player_eq_presets), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MovieEqPreset.entries.forEach { preset ->
                FilterChip(
                    selected = state.eqPreset == preset,
                    onClick = { controller.setEqPreset(preset) },
                    label = { Text(preset.name.replace('_', ' ')) },
                )
            }
        }
        Text(stringResource(R.string.player_bass_boost, state.bassBoostStrength / 10), fontSize = 13.sp)
        Slider(
            value = state.bassBoostStrength.toFloat(),
            onValueChange = { controller.setBassBoost(it.roundToInt()) },
            valueRange = 0f..1000f,
        )
        Text(stringResource(R.string.player_audio_delay, MoviePlayerUtils.formatSignedMs(state.audioDelayMs)), fontSize = 13.sp)
        Slider(
            value = state.audioDelayMs.toFloat(),
            onValueChange = { controller.setAudioDelayMs((it / 50f).roundToInt() * 50) },
            valueRange = -MoviePlayerConstants.MAX_AUDIO_DELAY_MS.toFloat()..MoviePlayerConstants.MAX_AUDIO_DELAY_MS.toFloat(),
        )
        ToggleRow(stringResource(R.string.player_mono_audio), state.isMonoAudio) { controller.toggleMonoAudio() }
        Spacer(Modifier.height(20.dp))
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun SubtitlesSheetContent(
    state: MoviePlayerUiState,
    controller: MoviePlayerController,
    onPickSubtitleFile: () -> Unit,
) {
    val style = state.subtitleStyle
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState())) {
        SheetTitle(stringResource(R.string.player_subtitles))
        ToggleRow(stringResource(R.string.player_subtitles_enabled), state.subtitlesEnabled) { controller.setSubtitlesEnabled(it) }
        Button(onClick = onPickSubtitleFile, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.player_load_external_sub))
        }
        state.externalSubtitleName?.let { name ->
            Text(stringResource(R.string.player_loaded_sub, name), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        if (state.subtitleTracks.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            state.subtitleTracks.forEach { track ->
                Row(
                    Modifier.fillMaxWidth().clickable { controller.selectTrack(C.TRACK_TYPE_TEXT, track) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (track.isSelected) "● " else "○ ", fontWeight = FontWeight.Bold)
                    Text(track.label, fontSize = 14.sp)
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.player_sub_delay, MoviePlayerUtils.formatSignedMs(state.subtitleDelayMs)), fontSize = 13.sp)
        Slider(
            value = state.subtitleDelayMs.toFloat(),
            onValueChange = { controller.setSubtitleDelayMs((it / 100f).roundToInt() * 100) },
            valueRange = -MoviePlayerConstants.MAX_SUBTITLE_DELAY_MS.toFloat()..MoviePlayerConstants.MAX_SUBTITLE_DELAY_MS.toFloat(),
        )
        Text(stringResource(R.string.player_sub_size, style.textSizeSp.roundToInt()), fontSize = 13.sp)
        Slider(
            value = style.textSizeSp,
            onValueChange = { controller.updateSubtitleStyle(style.copy(textSizeSp = it)) },
            valueRange = 14f..32f,
        )
        Text(stringResource(R.string.player_sub_bg_opacity, (style.backgroundOpacity * 100f).roundToInt()), fontSize = 13.sp)
        Slider(
            value = style.backgroundOpacity,
            onValueChange = { controller.updateSubtitleStyle(style.copy(backgroundOpacity = it)) },
            valueRange = 0f..0.85f,
        )
        Text(stringResource(R.string.player_sub_position, (style.bottomPaddingFraction * 100f).roundToInt()), fontSize = 13.sp)
        Slider(
            value = style.bottomPaddingFraction,
            onValueChange = { controller.updateSubtitleStyle(style.copy(bottomPaddingFraction = it)) },
            valueRange = 0.04f..0.28f,
        )
        Text(stringResource(R.string.player_sub_color), fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
            MoviePlayerConstants.SUBTITLE_COLORS.forEach { argb ->
                Box(
                    Modifier
                        .size(if (style.textColorArgb == argb) 34.dp else 28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .clickable { controller.updateSubtitleStyle(style.copy(textColorArgb = argb)) },
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun MoreToolsSheetContent(
    state: MoviePlayerUiState,
    controller: MoviePlayerController,
    onScreenshot: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState())) {
        SheetTitle(stringResource(R.string.player_more))
        Text(stringResource(R.string.player_sleep_timer), fontWeight = FontWeight.Medium, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MovieSleepTimer.entries.forEach { t ->
                val label = when (t) {
                    MovieSleepTimer.OFF -> stringResource(R.string.player_off)
                    MovieSleepTimer.END_OF_VIDEO -> stringResource(R.string.player_sleep_end)
                    else -> "${t.minutes}m"
                }
                FilterChip(selected = state.sleepTimer == t, onClick = { controller.setSleepTimer(t) }, label = { Text(label) })
            }
        }
        state.sleepRemainingSeconds?.let { sec ->
            Text(stringResource(R.string.player_sleep_remaining, MoviePlayerUtils.formatTime(sec * 1000L)), fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.player_skip_interval), fontWeight = FontWeight.Medium, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoviePlayerConstants.SKIP_SECOND_OPTIONS.forEach { s ->
                FilterChip(selected = state.skipSeconds == s, onClick = { controller.setSkipSeconds(s) }, label = { Text("${s}s") })
            }
        }
        ToggleRow(stringResource(R.string.player_auto_play_next), state.autoPlayNext) { controller.toggleAutoPlayNext() }
        ToggleRow(stringResource(R.string.player_bg_audio), state.isBackgroundAudioEnabled) { controller.toggleBackgroundAudio() }
        ToggleRow(stringResource(R.string.player_night_filter), state.isNightFilterEnabled) { controller.toggleNightFilter() }
        ToggleRow(stringResource(R.string.player_mirror), state.isMirrored) { controller.toggleMirrored() }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onDismiss(); onScreenshot() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.player_screenshot), maxLines = 1)
            }
            OutlinedButton(onClick = { controller.clearAbLoop() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.player_clear_ab), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onDismiss(); onOpenExternal() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.player_open_external), maxLines = 1)
            }
            OutlinedButton(onClick = { controller.setActiveSheet(MovieSheetType.VIDEO_INFO) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.player_info_short), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onDismiss(); onShare() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.player_share), maxLines = 1)
            }
            OutlinedButton(onClick = { onDismiss(); onDelete() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.player_delete), maxLines = 1)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun VideoInfoDialog(info: MovieVideoInfo, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.player_video_info_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                InfoRow(stringResource(R.string.player_info_name), info.title)
                InfoRow(stringResource(R.string.player_info_resolution), info.resolution)
                InfoRow(stringResource(R.string.player_info_codec), info.videoCodec)
                InfoRow(stringResource(R.string.player_info_fps), info.frameRate)
                InfoRow(stringResource(R.string.player_info_bitrate), info.bitrate)
                InfoRow(stringResource(R.string.player_info_audio), info.audioSummary)
                InfoRow(stringResource(R.string.player_info_size), MoviePlayerUtils.formatBytes(info.fileSizeBytes))
                InfoRow(stringResource(R.string.player_info_duration), MoviePlayerUtils.formatTime(info.durationMs))
                InfoRow(stringResource(R.string.player_info_download), "${info.downloadPercent}%")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.player_close)) } },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text("$label: ", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.width(104.dp))
        Text(value, fontSize = 13.sp)
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
