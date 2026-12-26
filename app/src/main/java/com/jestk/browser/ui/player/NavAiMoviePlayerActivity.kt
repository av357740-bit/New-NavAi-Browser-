// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.jestk.browser.R

/**
 * Standalone fullscreen NavAI Movie Player Activity supporting:
 * - Progressive play-while-downloading (5% → 100%)
 * - True Android Picture-in-Picture (PiP)
 * - Independent rotation & orientation lock
 * - External `.srt`/`.vtt`/`.ass` subtitle picker
 * - Zero impact on browser tabs in `MainActivity`
 */
@UnstableApi
class NavAiMoviePlayerActivity : ComponentActivity() {

    private lateinit var controller: MoviePlayerController

    private val subtitlePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            controller.loadExternalSubtitle(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val queue = parseQueueFromIntent(intent)
        val startIndex = intent.getIntExtra(EXTRA_START_INDEX, 0)
        controller = MoviePlayerController(applicationContext, queue, startIndex)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val state by controller.state.collectAsState()
                NavAiMoviePlayerRoot(
                    activity = this,
                    state = state,
                    controller = controller,
                    onBack = { finish() },
                    onEnterPip = { enterPipSafe(state.videoWidth, state.videoHeight) },
                    onRotate = { toggleRotation() },
                    onPickSubtitle = { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*")) },
                    onScreenshot = {
                        val ok = controller.captureScreenshot()
                        Toast.makeText(
                            this,
                            if (ok) R.string.player_screenshot_saved else R.string.player_screenshot_failed,
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onOpenExternal = { controller.openExternalPlayer() },
                    onShare = { controller.shareVideo() },
                    onDelete = {
                        if (controller.deleteCurrentFile()) {
                            Toast.makeText(this, R.string.player_deleted, Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    },
                )
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun toggleRotation() {
        val current = resources.configuration.orientation
        requestedOrientation = if (current == Configuration.ORIENTATION_LANDSCAPE) {
            controller.setRotationMode(MovieRotationMode.PORTRAIT)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            controller.setRotationMode(MovieRotationMode.LANDSCAPE)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun enterPipSafe(videoW: Int, videoH: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val ratio = if (videoW > 0 && videoH > 0) {
            val clamped = (videoW.toFloat() / videoH.toFloat()).coerceIn(0.5f, 2.39f)
            Rational((clamped * 1000).toInt(), 1000)
        } else {
            Rational(16, 9)
        }
        runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        controller.setInPipMode(isInPictureInPictureMode)
    }

    override fun onPause() {
        super.onPause()
        controller.onActivityPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        controller.release()
    }

    companion object {
        const val EXTRA_DOWNLOAD_ID = "extra_download_id"
        const val EXTRA_FILE_PATH = "extra_file_path"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MIME_TYPE = "extra_mime_type"
        const val EXTRA_QUEUE_IDS = "extra_queue_ids"
        const val EXTRA_QUEUE_PATHS = "extra_queue_paths"
        const val EXTRA_QUEUE_TITLES = "extra_queue_titles"
        const val EXTRA_QUEUE_MIMES = "extra_queue_mimes"
        const val EXTRA_START_INDEX = "extra_start_index"

        fun createIntent(
            context: Context,
            downloadId: Long,
            filePath: String,
            title: String,
            mimeType: String? = null,
            queue: List<MovieQueueEntry> = emptyList(),
            startIndex: Int = 0,
        ): Intent = Intent(context, NavAiMoviePlayerActivity::class.java).apply {
            putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            putExtra(EXTRA_FILE_PATH, filePath)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MIME_TYPE, mimeType)
            if (queue.isNotEmpty()) {
                putExtra(EXTRA_QUEUE_IDS, queue.map { it.downloadId }.toLongArray())
                putStringArrayListExtra(EXTRA_QUEUE_PATHS, ArrayList(queue.map { it.filePath }))
                putStringArrayListExtra(EXTRA_QUEUE_TITLES, ArrayList(queue.map { it.title }))
                putStringArrayListExtra(EXTRA_QUEUE_MIMES, ArrayList(queue.map { it.mimeType ?: "" }))
                putExtra(EXTRA_START_INDEX, startIndex)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        private fun parseQueueFromIntent(intent: Intent): List<MovieQueueEntry> {
            val ids = intent.getLongArrayExtra(EXTRA_QUEUE_IDS)
            val paths = intent.getStringArrayListExtra(EXTRA_QUEUE_PATHS)
            val titles = intent.getStringArrayListExtra(EXTRA_QUEUE_TITLES)
            val mimes = intent.getStringArrayListExtra(EXTRA_QUEUE_MIMES)
            if (ids != null && paths != null && titles != null && ids.size == paths.size && paths.size == titles.size) {
                return ids.indices.map { i ->
                    MovieQueueEntry(
                        downloadId = ids[i],
                        filePath = paths[i],
                        title = titles[i],
                        mimeType = mimes?.getOrNull(i)?.takeIf { it.isNotBlank() },
                    )
                }
            }
            return listOf(
                MovieQueueEntry(
                    downloadId = intent.getLongExtra(EXTRA_DOWNLOAD_ID, -1L),
                    filePath = intent.getStringExtra(EXTRA_FILE_PATH).orEmpty(),
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    mimeType = intent.getStringExtra(EXTRA_MIME_TYPE),
                ),
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun NavAiMoviePlayerRoot(
    activity: ComponentActivity,
    state: MoviePlayerUiState,
    controller: MoviePlayerController,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onRotate: () -> Unit,
    onPickSubtitle: () -> Unit,
    onScreenshot: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var containerW by remember { mutableFloatStateOf(1f) }
    var containerH by remember { mutableFloatStateOf(1f) }
    val (surfW, surfH) = MoviePlayerUtils.computeSurfaceSize(
        containerW.toInt(),
        containerH.toInt(),
        state.videoWidth,
        state.videoHeight,
        state.resizeMode,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                containerW = it.width.toFloat().coerceAtLeast(1f)
                containerH = it.height.toFloat().coerceAtLeast(1f)
            }
            .then(
                if (state.isInPipMode) Modifier
                else Modifier.moviePlayerGestures(activity, controller, state, containerW, containerH),
            ),
    ) {
        // Video surface (TextureView supports screenshots, mirror flip, zoom/pan, and night filter)
        AndroidView(
            factory = { ctx -> TextureView(ctx).also { controller.attachTextureView(it) } },
            onRelease = { controller.attachTextureView(null) },
            modifier = Modifier
                .align(Alignment.Center)
                .size(
                    width = (surfW / activity.resources.displayMetrics.density).dp,
                    height = (surfH / activity.resources.displayMetrics.density).dp,
                )
                .graphicsLayer {
                    scaleX = state.zoomScale * if (state.isMirrored) -1f else 1f
                    scaleY = state.zoomScale
                    translationX = state.panX
                    translationY = state.panY
                },
        )

        // Subtitles layer with live style customization
        AndroidView(
            factory = { ctx -> SubtitleView(ctx).also { controller.attachSubtitleView(it) } },
            update = { view ->
                val st = state.subtitleStyle
                val bgAlpha = (st.backgroundOpacity * 255f).toInt().coerceIn(0, 255)
                val bgColor = android.graphics.Color.argb(bgAlpha, 0, 0, 0)
                view.setStyle(
                    CaptionStyleCompat(
                        st.textColorArgb,
                        bgColor,
                        android.graphics.Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                        android.graphics.Color.BLACK,
                        null,
                    ),
                )
                view.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, st.textSizeSp)
                view.setBottomPaddingFraction(st.bottomPaddingFraction)
            },
            onRelease = { controller.attachSubtitleView(null) },
            modifier = Modifier.fillMaxSize(),
        )

        // Night mode warm filter overlay
        if (state.isNightFilterEnabled) {
            Box(Modifier.fillMaxSize().background(Color(0x38FF8F00)))
        }

        // Playback error state with Retry + Open in External Player fallback
        if (state.hasError && !state.isInPipMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.player_error_title), color = Color.White)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { controller.retry() }) { Text(stringResource(R.string.player_retry)) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenExternal) { Text(stringResource(R.string.player_open_external)) }
            }
        } else if (!state.isInPipMode) {
            MoviePlayerControlsOverlay(
                state = state,
                onBack = onBack,
                onEnterPip = onEnterPip,
                onOpenExternal = onOpenExternal,
                onRotateClick = onRotate,
                onScreenshotClick = onScreenshot,
                controller = controller,
            )
        }
    }

    if (!state.isInPipMode) {
        MoviePlayerSheetsHost(
            state = state,
            controller = controller,
            onPickSubtitleFile = onPickSubtitle,
            onScreenshot = onScreenshot,
            onOpenExternal = onOpenExternal,
            onShare = onShare,
            onDelete = onDelete,
        )
    }
}
