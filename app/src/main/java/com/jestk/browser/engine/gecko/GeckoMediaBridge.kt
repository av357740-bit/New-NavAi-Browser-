package com.jestk.browser.engine.gecko

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.MediaSession

/** Immutable playback snapshot published by [GeckoMediaBridge] for notifications and PiP. */
data class GeckoMediaState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isFullscreen: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationSec: Double = 0.0,
    val positionSec: Double = 0.0,
    val playbackRate: Double = 1.0,
    val features: Long = MediaSession.Feature.NONE,
    val videoWidth: Long = 0L,
    val videoHeight: Long = 0L,
    val hasVideoTrack: Boolean = false,
) {
    /** True when the tab should remain active in background to prevent audio drop (Q22). */
    val shouldKeepAliveInBackground: Boolean get() = isActive && isPlaying

    /** True when this media element can enter Android Picture-in-Picture mode. */
    val canEnterPip: Boolean get() = isActive && isFullscreen && hasVideoTrack && videoWidth > 0L && videoHeight > 0L
}

/**
 * [MediaSession.Delegate] bridge tracking playback metadata, background audio keep-alive,
 * fullscreen video state, and safe PiP aspect ratios for GeckoView tabs (Phase 5.3).
 */
class GeckoMediaBridge(
    private val onBackgroundKeepAliveChanged: (keepAlive: Boolean) -> Unit = {},
) : MediaSession.Delegate {
    private val _state = MutableStateFlow(GeckoMediaState())
    val state: StateFlow<GeckoMediaState> = _state.asStateFlow()

    @Volatile
    private var activeMediaSession: MediaSession? = null

    override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
        activeMediaSession = mediaSession
        updateState { it.copy(isActive = true) }
    }

    override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
        if (activeMediaSession === mediaSession) activeMediaSession = null
        updateState { GeckoMediaState() }
    }

    override fun onMetadata(
        session: GeckoSession,
        mediaSession: MediaSession,
        meta: MediaSession.Metadata,
    ) {
        updateState {
            it.copy(
                title = meta.title?.takeIf(String::isNotBlank),
                artist = meta.artist?.takeIf(String::isNotBlank),
                album = meta.album?.takeIf(String::isNotBlank),
            )
        }
    }

    override fun onFeatures(session: GeckoSession, mediaSession: MediaSession, features: Long) {
        updateState { it.copy(features = features) }
    }

    override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
        activeMediaSession = mediaSession
        updateState { it.copy(isActive = true, isPlaying = true) }
    }

    override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
        updateState { it.copy(isPlaying = false) }
    }

    override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
        updateState { it.copy(isPlaying = false, positionSec = 0.0) }
    }

    override fun onPositionState(
        session: GeckoSession,
        mediaSession: MediaSession,
        positionState: MediaSession.PositionState,
    ) {
        updateState {
            it.copy(
                durationSec = positionState.duration.coerceAtLeast(0.0),
                positionSec = positionState.position.coerceAtLeast(0.0),
                playbackRate = positionState.playbackRate,
            )
        }
    }

    override fun onFullscreen(
        session: GeckoSession,
        mediaSession: MediaSession,
        enabled: Boolean,
        meta: MediaSession.ElementMetadata?,
    ) {
        updateState {
            it.copy(
                isFullscreen = enabled,
                videoWidth = meta?.width ?: 0L,
                videoHeight = meta?.height ?: 0L,
                hasVideoTrack = (meta?.videoTrackCount ?: 0) > 0,
            )
        }
    }

    fun play() { activeMediaSession?.play() }
    fun pause() { activeMediaSession?.pause() }
    fun stop() { activeMediaSession?.stop() }
    fun seekTo(timeSec: Double, fast: Boolean = false) { activeMediaSession?.seekTo(timeSec.coerceAtLeast(0.0), fast) }
    fun seekForward() { activeMediaSession?.seekForward() }
    fun seekBackward() { activeMediaSession?.seekBackward() }
    fun nextTrack() { activeMediaSession?.nextTrack() }
    fun previousTrack() { activeMediaSession?.previousTrack() }
    fun setMuted(muted: Boolean) { activeMediaSession?.muteAudio(muted) }

    internal fun updateStateForTest(transform: (GeckoMediaState) -> GeckoMediaState) = updateState(transform)

    private fun updateState(transform: (GeckoMediaState) -> GeckoMediaState) {
        val prev = _state.value
        val next = transform(prev)
        _state.value = next
        if (prev.shouldKeepAliveInBackground != next.shouldKeepAliveInBackground) {
            onBackgroundKeepAliveChanged(next.shouldKeepAliveInBackground)
        }
    }

    companion object {
        private const val MIN_PIP_RATIO = 0.4184f // Android PictureInPictureParams lower bound (~1:2.39)
        private const val MAX_PIP_RATIO = 2.39f   // Android PictureInPictureParams upper bound

        /** Computes an Android-safe PiP width:height ratio (16:9 fallback for missing dimensions). */
        fun computePipAspectRatio(width: Long, height: Long): Pair<Int, Int> {
            if (width <= 0L || height <= 0L) return 16 to 9
            val raw = width.toFloat() / height.toFloat()
            val clamped = raw.coerceIn(MIN_PIP_RATIO, MAX_PIP_RATIO)
            return (clamped * 1000f).toInt().coerceAtLeast(1) to 1000
        }
    }
}
