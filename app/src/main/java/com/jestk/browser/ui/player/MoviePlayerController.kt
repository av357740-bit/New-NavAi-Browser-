// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.view.TextureView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.SubtitleView
import com.jestk.browser.engine.download.DownloadLocations
import com.jestk.browser.engine.download.DownloadRangeTracker
import com.jestk.browser.engine.download.GrowingDownloadDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Owns Media3 [ExoPlayer], AudioFX, live download tracking, sleep timer, and A-B loop
 * for the standalone NavAI movie player.
 */
@UnstableApi
class MoviePlayerController(
    private val context: Context,
    initialQueue: List<MovieQueueEntry>,
    initialIndex: Int,
) {
    val prefs = MoviePlayerPreferences(context)
    private val effects = MovieAudioEffectsController()
    private val audioProcessor = NavAiAudioProcessor().apply { monoEnabled = prefs.monoAudio }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var downloadObserverJob: Job? = null
    private var tickerJob: Job? = null
    private var hudClearJob: Job? = null
    private var controlsHideJob: Job? = null
    private var lastSavedMs = 0L
    private var externalSubSourceUri: Uri? = null
    private var attachedTextureView: TextureView? = null
    private var attachedSubtitleView: SubtitleView? = null
    private var sleepDeadlineMs: Long? = null
    private var savedBeforeTempSpeed: Float = prefs.playbackSpeed

    private val safeIndex = initialIndex.coerceIn(0, (initialQueue.size - 1).coerceAtLeast(0))
    private val entry = initialQueue.getOrElse(safeIndex) { MovieQueueEntry(-1L, "", "") }

    private val _state = MutableStateFlow(
        MoviePlayerUiState(
            downloadId = entry.downloadId, filePath = entry.filePath, title = entry.title,
            mimeType = entry.mimeType, queue = initialQueue, queueIndex = safeIndex,
            playbackSpeed = prefs.playbackSpeed, longPressSpeed = prefs.longPressSpeed,
            skipSeconds = prefs.skipSeconds, resizeMode = prefs.resizeMode,
            autoPlayNext = prefs.autoPlayNext, skipSilence = prefs.skipSilence,
            isNightFilterEnabled = prefs.nightFilter, volumeBoostPercent = prefs.volumeBoostPercent,
            bassBoostStrength = prefs.bassBoostStrength, eqPreset = prefs.eqPreset,
            isMonoAudio = prefs.monoAudio, subtitleStyle = prefs.subtitleStyle,
            systemVolumeFraction = MoviePlayerSystemActions.currentVolumeFraction(context),
        ),
    )
    val state: StateFlow<MoviePlayerUiState> = _state.asStateFlow()

    private val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            ctx: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = DefaultAudioSink.Builder(ctx)
            .setAudioProcessors(arrayOf(audioProcessor))
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
    }

    private val routingDataSourceFactory = DataSource.Factory {
        val st = _state.value
        val tracked = st.downloadId > 0L && DownloadRangeTracker.snapshotFor(st.downloadId) != null
        if (tracked) GrowingDownloadDataSource(st.downloadId, st.filePath)
        else DefaultDataSource.Factory(context).createDataSource()
    }

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)
        .setMediaSourceFactory(DefaultMediaSourceFactory(routingDataSourceFactory))
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 60_000, 1_500, 3_000).build())
        .build()
        .apply {
            setAudioAttributes(
                AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).setUsage(C.USAGE_MEDIA).build(),
                /* handleAudioFocus = */ true,
            )
            skipSilenceEnabled = prefs.skipSilence
            playbackParameters = PlaybackParameters(prefs.playbackSpeed)
            addListener(createPlayerListener())
        }

    init {
        loadCurrentEntry(startPositionOverride = null)
        startTicker()
    }

    private fun createPlayerListener() = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isEnded = playbackState == Player.STATE_ENDED,
                    hasError = false,
                    errorMessage = null,
                )
            }
            if (playbackState == Player.STATE_READY) {
                effects.attach(exoPlayer.audioSessionId)
                applyAllAudioEffects()
                refreshTracksAndInfo()
            }
            if (playbackState == Player.STATE_ENDED) {
                saveResumeNow(forceClear = true)
                handlePlaybackEnded()
            }
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) scheduleAutoHide() else controlsHideJob?.cancel()
        }
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _state.update { it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height) }
            }
        }
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            effects.attach(audioSessionId)
            applyAllAudioEffects()
        }
        override fun onTracksChanged(tracks: Tracks) = refreshTracksAndInfo()
        override fun onCues(cueGroup: CueGroup) { attachedSubtitleView?.setCues(cueGroup.cues) }
        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(isBuffering = false, hasError = true, errorMessage = error.message ?: error.errorCodeName) }
        }
    }

    fun attachTextureView(view: TextureView?) { attachedTextureView = view; exoPlayer.setVideoTextureView(view) }
    fun attachSubtitleView(view: SubtitleView?) { attachedSubtitleView = view }

    private fun loadCurrentEntry(startPositionOverride: Long?) {
        val st = _state.value
        val tracked = st.downloadId > 0L && DownloadRangeTracker.snapshotFor(st.downloadId) != null
        val uri = when {
            tracked -> GrowingDownloadDataSource.uriFor(st.downloadId)
            DownloadLocations.isDocument(st.filePath) -> Uri.parse(st.filePath)
            else -> Uri.fromFile(File(st.filePath))
        }
        val builder = MediaItem.Builder().setUri(uri)
        if (!st.mimeType.isNullOrBlank()) builder.setMimeType(st.mimeType)
        externalSubSourceUri?.let { subUri ->
            MoviePlayerTrackHelper.buildExternalSubtitleConfig(
                context, subUri, st.externalSubtitleName ?: "subtitle.srt", st.subtitleDelayMs,
            )?.let { builder.setSubtitleConfigurations(listOf(it)) }
        }
        exoPlayer.setMediaItem(builder.build(), startPositionOverride ?: prefs.getResumePosition(videoKey(st)))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        observeDownload(st.downloadId)
    }

    private fun observeDownload(downloadId: Long) {
        downloadObserverJob?.cancel()
        if (downloadId <= 0L) {
            _state.update { it.copy(downloadComplete = true, downloadFailed = false, downloadRanges = emptyList()) }
            return
        }
        downloadObserverJob = scope.launch {
            DownloadRangeTracker.snapshots.collect { map ->
                val snap = map[downloadId] ?: return@collect
                _state.update {
                    it.copy(
                        filePath = snap.activeFilePath.ifBlank { it.filePath },
                        downloadTotalBytes = snap.totalBytes,
                        downloadWrittenBytes = snap.bytesWritten,
                        downloadContiguousBytes = snap.contiguousFromStart,
                        downloadComplete = snap.isComplete,
                        downloadFailed = snap.isFailed,
                        downloadRanges = snap.downloadedRanges,
                    )
                }
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
                val st = _state.value
                if (MoviePlayerUtils.shouldWrapAbLoop(pos, st.loopStartMs, st.loopEndMs)) {
                    exoPlayer.seekTo(st.loopStartMs ?: 0L)
                }
                val remaining = sleepDeadlineMs?.let { deadline ->
                    val left = ((deadline - System.currentTimeMillis()) / 1000L).toInt()
                    if (left <= 0) {
                        sleepDeadlineMs = null
                        exoPlayer.pause()
                        _state.update { it.copy(sleepTimer = MovieSleepTimer.OFF, sleepRemainingSeconds = null) }
                        null
                    } else left
                }
                _state.update {
                    it.copy(positionMs = pos, durationMs = dur, bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L), sleepRemainingSeconds = remaining)
                }
                if (dur > 0L && abs(pos - lastSavedMs) >= 3_000L) {
                    prefs.saveResumePosition(videoKey(st), pos, dur)
                    lastSavedMs = pos
                }
                delay(250L)
            }
        }
    }

    private fun handlePlaybackEnded() {
        val st = _state.value
        if (st.sleepTimer == MovieSleepTimer.END_OF_VIDEO) {
            _state.update { it.copy(sleepTimer = MovieSleepTimer.OFF, sleepRemainingSeconds = null) }
            return
        }
        when (st.repeatMode) {
            MovieRepeatMode.ONE -> { exoPlayer.seekTo(0L); exoPlayer.play() }
            MovieRepeatMode.ALL -> if (st.queue.isNotEmpty()) switchQueueIndex((st.queueIndex + 1) % st.queue.size)
            MovieRepeatMode.OFF -> if (st.autoPlayNext && st.canPlayNext) switchQueueIndex(st.queueIndex + 1)
        }
    }

    private fun refreshTracksAndInfo() {
        val st = _state.value
        val info = MoviePlayerTrackHelper.buildVideoInfo(
            st.title, st.filePath, exoPlayer.currentTracks, exoPlayer.duration.takeIf { it > 0L } ?: 0L,
            st.downloadWrittenBytes, st.downloadTotalBytes, st.downloadComplete,
        )
        _state.update {
            it.copy(
                audioTracks = MoviePlayerTrackHelper.extractTracks(exoPlayer.currentTracks, C.TRACK_TYPE_AUDIO),
                subtitleTracks = MoviePlayerTrackHelper.extractTracks(exoPlayer.currentTracks, C.TRACK_TYPE_TEXT),
                videoInfo = info,
            )
        }
    }

    private fun applyAllAudioEffects() {
        val st = _state.value
        effects.applyVolumeBoost(st.volumeBoostPercent)
        effects.applyBassBoost(st.bassBoostStrength)
        effects.applyEqPreset(st.eqPreset)
    }

    fun togglePlayPause() {
        if (exoPlayer.playbackState == Player.STATE_ENDED) { exoPlayer.seekTo(0L); exoPlayer.play() }
        else if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
        scheduleAutoHide()
    }
    fun seekTo(ms: Long) {
        val dur = _state.value.durationMs
        val clamped = if (dur > 0L) ms.coerceIn(0L, dur) else ms.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        scheduleAutoHide()
    }
    fun skipBy(deltaMs: Long, isDoubleTap: Boolean = false) {
        seekTo(exoPlayer.currentPosition + deltaMs)
        if (isDoubleTap) showHud(if (deltaMs >= 0L) MovieGestureHudKind.SKIP_FORWARD else MovieGestureHudKind.SKIP_BACK, 0f, MoviePlayerUtils.formatSignedSeconds(deltaMs), 650L)
    }
    fun setPlaybackSpeed(speed: Float) {
        val c = speed.coerceIn(0.25f, 4.0f)
        prefs.playbackSpeed = c
        exoPlayer.playbackParameters = PlaybackParameters(c)
        _state.update { it.copy(playbackSpeed = c, isTempSpeedActive = false) }
    }
    fun setLongPressSpeed(speed: Float) { prefs.longPressSpeed = speed; _state.update { it.copy(longPressSpeed = speed) } }
    fun beginTempSpeedHold() {
        savedBeforeTempSpeed = _state.value.playbackSpeed
        val boost = _state.value.longPressSpeed
        exoPlayer.playbackParameters = PlaybackParameters(boost)
        _state.update { it.copy(isTempSpeedActive = true) }
        showHud(MovieGestureHudKind.SPEED_HOLD, 1f, MoviePlayerUtils.formatSpeed(boost), null)
    }
    fun endTempSpeedHold() { exoPlayer.playbackParameters = PlaybackParameters(savedBeforeTempSpeed); _state.update { it.copy(isTempSpeedActive = false) }; clearHud() }
    fun cycleResizeMode() { val n = _state.value.resizeMode.next(); prefs.resizeMode = n; _state.update { it.copy(resizeMode = n, zoomScale = 1f, panX = 0f, panY = 0f) } }
    fun updateZoomPan(scale: Float, panX: Float, panY: Float) {
        _state.update { it.copy(zoomScale = scale, panX = panX, panY = panY) }
        if (scale > 1.02f) showHud(MovieGestureHudKind.ZOOM, (scale - 1f) / 3f, "${(scale * 100).roundToInt()}%", 650L)
    }
    fun resetZoom() = _state.update { it.copy(zoomScale = 1f, panX = 0f, panY = 0f) }
    fun setRotationMode(mode: MovieRotationMode) = _state.update { it.copy(rotationMode = mode) }
    fun toggleControlsLocked() = _state.update { it.copy(isControlsLocked = !it.isControlsLocked, controlsVisible = true) }
    fun toggleControlsVisible() { val n = !_state.value.controlsVisible; _state.update { it.copy(controlsVisible = n) }; if (n) scheduleAutoHide() }
    fun toggleNightFilter() { val n = !_state.value.isNightFilterEnabled; prefs.nightFilter = n; _state.update { it.copy(isNightFilterEnabled = n) } }
    fun toggleMirrored() = _state.update { it.copy(isMirrored = !it.isMirrored) }
    fun toggleBackgroundAudio() = _state.update { it.copy(isBackgroundAudioEnabled = !it.isBackgroundAudioEnabled) }
    fun cycleRepeatMode() = _state.update { it.copy(repeatMode = it.repeatMode.next()) }
    fun toggleAutoPlayNext() { val n = !_state.value.autoPlayNext; prefs.autoPlayNext = n; _state.update { it.copy(autoPlayNext = n) } }
    fun toggleSkipSilence() { val n = !_state.value.skipSilence; prefs.skipSilence = n; exoPlayer.skipSilenceEnabled = n; _state.update { it.copy(skipSilence = n) } }
    fun setSkipSeconds(sec: Int) { prefs.skipSeconds = sec; _state.update { it.copy(skipSeconds = sec) } }
    fun setActiveSheet(sheet: MovieSheetType) { if (sheet == MovieSheetType.VIDEO_INFO) refreshTracksAndInfo(); _state.update { it.copy(activeSheet = sheet) } }
    fun setAbLoopPoint() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        _state.update {
            when {
                it.loopStartMs == null -> it.copy(loopStartMs = pos, loopEndMs = null)
                it.loopEndMs == null && pos > it.loopStartMs + 500L -> it.copy(loopEndMs = pos)
                else -> it.copy(loopStartMs = null, loopEndMs = null)
            }
        }
    }
    fun clearAbLoop() = _state.update { it.copy(loopStartMs = null, loopEndMs = null) }
    fun setSleepTimer(timer: MovieSleepTimer) {
        sleepDeadlineMs = timer.minutes?.takeIf { it > 0 }?.let { System.currentTimeMillis() + it * 60_000L }
        _state.update { it.copy(sleepTimer = timer, sleepRemainingSeconds = timer.minutes?.takeIf { m -> m > 0 }?.times(60)) }
    }
    fun setVolumeBoost(percent: Int) { val c = percent.coerceIn(100, MoviePlayerConstants.MAX_VOLUME_BOOST_PERCENT); prefs.volumeBoostPercent = c; effects.applyVolumeBoost(c); _state.update { it.copy(volumeBoostPercent = c) } }
    fun setBassBoost(strength: Int) { val c = strength.coerceIn(0, 1000); prefs.bassBoostStrength = c; effects.applyBassBoost(c); _state.update { it.copy(bassBoostStrength = c) } }
    fun setEqPreset(preset: MovieEqPreset) { prefs.eqPreset = preset; effects.applyEqPreset(preset); _state.update { it.copy(eqPreset = preset) } }
    fun toggleMonoAudio() { val n = !_state.value.isMonoAudio; prefs.monoAudio = n; audioProcessor.monoEnabled = n; _state.update { it.copy(isMonoAudio = n) } }
    fun setAudioDelayMs(ms: Int) {
        val c = ms.coerceIn(-MoviePlayerConstants.MAX_AUDIO_DELAY_MS, MoviePlayerConstants.MAX_AUDIO_DELAY_MS)
        audioProcessor.delayMs = c.coerceAtLeast(0)
        _state.update { it.copy(audioDelayMs = c) }
    }
    fun setSubtitleDelayMs(ms: Int) {
        val c = ms.coerceIn(-MoviePlayerConstants.MAX_SUBTITLE_DELAY_MS, MoviePlayerConstants.MAX_SUBTITLE_DELAY_MS)
        _state.update { it.copy(subtitleDelayMs = c) }
        if (externalSubSourceUri != null) loadCurrentEntry(exoPlayer.currentPosition)
    }
    fun updateSubtitleStyle(style: MovieSubtitleStyle) { prefs.subtitleStyle = style; _state.update { it.copy(subtitleStyle = style) } }
    fun setSubtitlesEnabled(enabled: Boolean) {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled).build()
        _state.update { it.copy(subtitlesEnabled = enabled) }
    }
    fun selectTrack(trackType: @C.TrackType Int, option: MovieTrackOption) {
        val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        if (trackType == C.TRACK_TYPE_TEXT) _state.update { it.copy(subtitlesEnabled = true) }
    }
    fun loadExternalSubtitle(uri: Uri) {
        externalSubSourceUri = uri
        _state.update { it.copy(externalSubtitleUri = uri.toString(), externalSubtitleName = MoviePlayerTrackHelper.queryDisplayName(context, uri), subtitlesEnabled = true) }
        loadCurrentEntry(exoPlayer.currentPosition)
    }
    fun switchQueueIndex(index: Int) {
        val q = _state.value.queue
        if (index !in q.indices) return
        saveResumeNow()
        val next = q[index]
        externalSubSourceUri = null
        _state.update {
            it.copy(
                downloadId = next.downloadId, filePath = next.filePath, title = next.title, mimeType = next.mimeType,
                queueIndex = index, loopStartMs = null, loopEndMs = null, externalSubtitleUri = null,
                externalSubtitleName = null, hasError = false, errorMessage = null,
            )
        }
        loadCurrentEntry(null)
    }
    fun setSystemVolumeFraction(fraction: Float) {
        val c = MoviePlayerSystemActions.setVolumeFraction(context, fraction)
        _state.update { it.copy(systemVolumeFraction = c) }
        showHud(MovieGestureHudKind.VOLUME, c, "${(c * 100).roundToInt()}%", 800L)
    }
    fun setBrightnessFraction(activity: Activity?, fraction: Float) {
        val c = MoviePlayerSystemActions.setBrightnessFraction(activity, fraction)
        _state.update { it.copy(brightnessFraction = c) }
        showHud(MovieGestureHudKind.BRIGHTNESS, c, "${(c * 100).roundToInt()}%", 800L)
    }
    fun setInPipMode(inPip: Boolean) = _state.update { it.copy(isInPipMode = inPip) }
    fun showHud(kind: MovieGestureHudKind, fraction: Float, label: String, autoClearMs: Long?) {
        hudClearJob?.cancel()
        _state.update { it.copy(gestureHud = MovieGestureHud(kind, fraction, label)) }
        if (autoClearMs != null) hudClearJob = scope.launch { delay(autoClearMs); clearHud() }
    }
    fun clearHud() = _state.update { it.copy(gestureHud = MovieGestureHud()) }
    fun captureScreenshot(): Boolean = MovieScreenshotHelper.captureAndSave(context, attachedTextureView, _state.value.title)
    fun openExternalPlayer(): Boolean = MoviePlayerSystemActions.openExternalPlayer(context, _state.value.filePath, _state.value.title, _state.value.mimeType).also { if (it) exoPlayer.pause() }
    fun shareVideo(): Boolean = MoviePlayerSystemActions.shareVideo(context, _state.value.filePath, _state.value.title, _state.value.mimeType)
    fun deleteCurrentFile(): Boolean { exoPlayer.stop(); return MoviePlayerSystemActions.deleteFile(context, _state.value.filePath) }
    fun retry() = loadCurrentEntry(_state.value.positionMs)
    fun saveResumeNow(forceClear: Boolean = false) {
        val st = _state.value
        prefs.saveResumePosition(videoKey(st), if (forceClear) 0L else exoPlayer.currentPosition, exoPlayer.duration.takeIf { it > 0L } ?: 0L)
    }
    fun onActivityPause() { saveResumeNow(); if (!_state.value.isBackgroundAudioEnabled && !_state.value.isInPipMode) exoPlayer.pause() }
    fun release() {
        saveResumeNow()
        downloadObserverJob?.cancel(); tickerJob?.cancel(); hudClearJob?.cancel(); controlsHideJob?.cancel()
        effects.release(); exoPlayer.release(); scope.cancel()
    }
    private fun scheduleAutoHide() {
        controlsHideJob?.cancel()
        controlsHideJob = scope.launch {
            delay(4_000L)
            if (_state.value.isPlaying && _state.value.activeSheet == MovieSheetType.NONE) _state.update { it.copy(controlsVisible = false) }
        }
    }
    private fun videoKey(st: MoviePlayerUiState): String = if (st.downloadId > 0L) "dl_${st.downloadId}" else st.filePath.hashCode().toString()
}
