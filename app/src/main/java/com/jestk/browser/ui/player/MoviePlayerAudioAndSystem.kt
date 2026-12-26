// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.jestk.browser.engine.download.DownloadLocations
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Real-time PCM 16-bit audio processor supporting:
 * - Live Stereo → Mono downmix
 * - Live positive audio sync delay (0..1000ms) using a lightweight sample ring buffer
 */
@UnstableApi
class NavAiAudioProcessor : BaseAudioProcessor() {
    @Volatile var monoEnabled: Boolean = false
    @Volatile var delayMs: Int = 0

    private var sampleRateHz = 48_000
    private var channels = 2
    private var delayBuffer = ByteArray(0)
    private var delayWritePos = 0
    private var delayReadPos = 0
    private var bufferedBytes = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channels = inputAudioFormat.channelCount
        resetDelayBuffer()
        return inputAudioFormat
    }

    override fun onFlush() {
        resetDelayBuffer()
    }

    private fun resetDelayBuffer() {
        val maxDelayBytes = sampleRateHz * channels * 2 // 1 full second
        if (delayBuffer.size != maxDelayBytes) delayBuffer = ByteArray(maxDelayBytes)
        delayWritePos = 0
        delayReadPos = 0
        bufferedBytes = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val temp = ByteArray(remaining)
        inputBuffer.get(temp)

        if (monoEnabled && channels == 2) {
            var i = 0
            while (i + 3 < temp.size) {
                val left = ((temp[i + 1].toInt() shl 8) or (temp[i].toInt() and 0xFF)).toShort().toInt()
                val right = ((temp[i + 3].toInt() shl 8) or (temp[i + 2].toInt() and 0xFF)).toShort().toInt()
                val mixed = ((left + right) / 2).toShort().toInt()
                val lo = (mixed and 0xFF).toByte()
                val hi = ((mixed shr 8) and 0xFF).toByte()
                temp[i] = lo; temp[i + 1] = hi
                temp[i + 2] = lo; temp[i + 3] = hi
                i += 4
            }
        }

        val targetDelayMs = delayMs.coerceIn(0, MoviePlayerConstants.MAX_AUDIO_DELAY_MS)
        if (targetDelayMs == 0 || delayBuffer.isEmpty()) {
            val out = replaceOutputBuffer(temp.size)
            out.put(temp)
            out.flip()
            return
        }

        val frameBytes = channels * 2
        val targetBytes = ((targetDelayMs.toLong() * sampleRateHz * frameBytes) / 1000L)
            .toInt()
            .coerceIn(0, delayBuffer.size - frameBytes)
        val out = replaceOutputBuffer(temp.size)
        for (b in temp) {
            delayBuffer[delayWritePos] = b
            delayWritePos = (delayWritePos + 1) % delayBuffer.size
            if (bufferedBytes < delayBuffer.size) bufferedBytes++
            if (bufferedBytes > targetBytes) {
                out.put(delayBuffer[delayReadPos])
                delayReadPos = (delayReadPos + 1) % delayBuffer.size
                bufferedBytes--
            } else {
                out.put(0)
            }
        }
        out.flip()
    }
}

/** Handles Android system volume/brightness, external player handoff, sharing, and deleting. */
object MoviePlayerSystemActions {

    fun currentVolumeFraction(context: Context): Float {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    fun setVolumeFraction(context: Context, fraction: Float): Float {
        val c = fraction.coerceIn(0f, 1f)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (c * max).roundToInt(), 0)
        return c
    }

    fun setBrightnessFraction(activity: Activity?, fraction: Float): Float {
        val c = fraction.coerceIn(0.01f, 1f)
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = c
            win.attributes = lp
        }
        return c
    }

    fun openExternalPlayer(context: Context, filePath: String, title: String, mimeType: String?): Boolean = runCatching {
        val uri = DownloadLocations.shareUri(context, filePath)
        val mime = mimeType?.takeIf { it.startsWith("video/") } ?: "video/*"
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun shareVideo(context: Context, filePath: String, title: String, mimeType: String?): Boolean = runCatching {
        val uri = DownloadLocations.shareUri(context, filePath)
        val mime = mimeType?.takeIf { it.startsWith("video/") } ?: "video/*"
        val intent = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun deleteFile(context: Context, filePath: String): Boolean = runCatching {
        DownloadLocations.delete(context, filePath)
        true
    }.getOrDefault(false)
}
