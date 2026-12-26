package com.jestk.browser.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.jestk.browser.R
import com.jestk.browser.domain.model.DownloadItem
import com.jestk.browser.domain.model.DownloadStatus
import com.jestk.browser.engine.download.DownloadFileNameResolver
import com.jestk.browser.engine.download.DownloadLocations
import com.jestk.browser.engine.download.DownloadPlaybackSnapshot
import com.jestk.browser.engine.download.DownloadRangeTracker
import com.jestk.browser.engine.download.SegmentedDownloadPolicy
import com.jestk.browser.ui.player.MovieQueueEntry
import com.jestk.browser.ui.player.NavAiMoviePlayerActivity

/**
 * Handles opening and executing downloaded files.
 *
 * For video files:
 * - Launches the built-in NavAI Movie Player FIRST (supporting continuous 5% -> 100% streaming).
 * - Exposes [openVideoExternally] for a 1-tap handoff to VLC / MX Player / system chooser.
 *
 * For APK files:
 * - Overrides MIME type to `application/vnd.android.package-archive`.
 * - On Android 8.0+ (API 26+), verifies `context.packageManager.canRequestPackageInstalls()`.
 *   If false, redirects the user to `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` with the app's package URI.
 *   If true, directly launches `Intent.ACTION_VIEW` with `FLAG_GRANT_READ_URI_PERMISSION` and `FLAG_ACTIVITY_NEW_TASK`
 *   (without `Intent.createChooser` which drops permissions for the package installer).
 *
 * For other non-APK files:
 * - Launches `Intent.createChooser` with `Intent.ACTION_VIEW`.
 */
object DownloadFileOpener {

    private const val TAG = "DownloadFileOpener"

    /** True when [download] is a video file eligible for the built-in NavAI Movie Player. */
    fun isVideoDownload(download: DownloadItem): Boolean =
        SegmentedDownloadPolicy.isVideoFile(download.fileName, download.mimeType)

    /** True when a partial video download has enough contiguous data to start streaming immediately. */
    fun isPartialVideoPlayable(
        item: DownloadItem,
        snapshot: DownloadPlaybackSnapshot?,
        bytesDownloaded: Long,
        totalBytes: Long,
    ): Boolean {
        if (!isVideoDownload(item)) return false
        if (item.status == DownloadStatus.COMPLETED) return true
        if (snapshot != null) return snapshot.isPlayableReady
        return DownloadRangeTracker.isPlayableThresholdMet(bytesDownloaded, totalBytes)
    }

    /** Builds the video queue (filtered to video items) and returns `(queueEntries, startIndex)`. */
    fun buildVideoQueue(
        target: DownloadItem,
        allItems: List<DownloadItem>,
        activePathResolver: (Long) -> String? = { DownloadRangeTracker.activeFilePath(it) },
    ): Pair<List<MovieQueueEntry>, Int> {
        val candidates = allItems.filter { isVideoDownload(it) }.ifEmpty { listOf(target) }
        val ordered = if (candidates.any { it.id == target.id }) candidates else listOf(target) + candidates
        val entries = ordered.map { item ->
            MovieQueueEntry(
                downloadId = item.id,
                filePath = activePathResolver(item.id) ?: item.filePath,
                title = item.fileName.ifBlank { "Video" },
                mimeType = DownloadFileNameResolver.resolveMimeType(item.fileName, item.mimeType),
            )
        }
        val startIndex = ordered.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
        return entries to startIndex
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun openInNavAiPlayer(
        context: Context,
        download: DownloadItem,
        queue: List<DownloadItem> = emptyList(),
    ): Boolean {
        return try {
            val activePath = DownloadRangeTracker.activeFilePath(download.id) ?: download.filePath
            val isTrackedActive = DownloadRangeTracker.snapshotFor(download.id) != null
            if (!isTrackedActive && !DownloadLocations.exists(context, activePath)) {
                val partPath = "$activePath.crdownload"
                if (!DownloadLocations.exists(context, partPath)) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.download_file_not_found, download.fileName),
                        Toast.LENGTH_SHORT,
                    ).show()
                    return false
                }
            }
            val (entries, startIndex) = buildVideoQueue(download, queue)
            val resolvedMime = DownloadFileNameResolver.resolveMimeType(download.fileName, download.mimeType)
            val intent = NavAiMoviePlayerActivity.createIntent(
                context = context,
                downloadId = download.id,
                filePath = activePath,
                title = download.fileName,
                mimeType = resolvedMime,
                queue = entries,
                startIndex = startIndex,
            )
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Cannot launch NavAI Movie Player for: ${download.fileName}", e)
            openVideoExternally(context, download)
        }
    }

    /** Opens a video download in an external phone player (VLC, MX Player, etc.). */
    fun openVideoExternally(
        context: Context,
        download: DownloadItem,
    ): Boolean {
        val activePath = DownloadRangeTracker.activeFilePath(download.id) ?: download.filePath
        val resolvedMime = DownloadFileNameResolver.resolveMimeType(download.fileName, download.mimeType)
            .takeIf { it.startsWith("video/") } ?: "video/*"
        return openFile(
            context = context,
            filePath = activePath,
            fileName = download.fileName,
            mimeType = resolvedMime,
        )
    }

    fun openDownloadedFile(
        context: Context,
        download: DownloadItem,
        videoQueue: List<DownloadItem> = emptyList(),
    ): Boolean {
        if (isVideoDownload(download)) {
            return openInNavAiPlayer(context, download, videoQueue)
        }
        return openFile(
            context = context,
            filePath = download.filePath,
            fileName = download.fileName,
            mimeType = download.mimeType,
        )
    }

    fun openFile(
        context: Context,
        filePath: String,
        fileName: String,
        mimeType: String? = null,
    ): Boolean {
        try {
            if (!DownloadLocations.exists(context, filePath)) {
                Toast.makeText(
                    context,
                    context.getString(R.string.download_file_not_found, fileName),
                    Toast.LENGTH_SHORT,
                ).show()
                return false
            }

            val uri = DownloadLocations.shareUri(context, filePath)

            val resolvedMime = DownloadFileNameResolver.resolveMimeType(fileName, mimeType)
            val isApk = fileName.endsWith(".apk", ignoreCase = true) ||
                resolvedMime == DownloadFileNameResolver.MIME_TYPE_APK

            if (isApk) {
                return openApkFile(context, uri)
            }

            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, resolvedMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

            val chooser = Intent.createChooser(intent, context.getString(R.string.download_open_with)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            return true
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(
                context,
                context.getString(R.string.download_no_app_to_open),
                Toast.LENGTH_SHORT,
            ).show()
            return false
        } catch (e: Exception) {
            Log.e(TAG, "Cannot open file: $fileName", e)
            Toast.makeText(
                context,
                context.getString(R.string.download_cannot_open),
                Toast.LENGTH_SHORT,
            ).show()
            return false
        }
    }

    private fun openApkFile(
        context: Context,
        uri: Uri,
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(
                context,
                context.getString(R.string.download_install_unknown_apps_prompt),
                Toast.LENGTH_LONG,
            ).show()
            try {
                val settingsIntent =
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                context.startActivity(settingsIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to launch ACTION_MANAGE_UNKNOWN_APP_SOURCES", e)
                try {
                    val fallbackIntent =
                        Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    context.startActivity(fallbackIntent)
                } catch (secError: Exception) {
                    Log.e(TAG, "Failed to launch security settings", secError)
                }
            }
            return false
        }

        val installIntent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, DownloadFileNameResolver.MIME_TYPE_APK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(installIntent)
        return true
    }
}
