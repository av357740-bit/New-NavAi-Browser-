// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoviePlayerModelsTest {

    @Test
    fun `all 6 resize modes cycle cleanly back to FIT`() {
        var mode = MovieResizeMode.FIT
        val visited = mutableListOf(mode)
        repeat(MovieResizeMode.entries.size - 1) {
            mode = mode.next()
            visited.add(mode)
        }
        assertEquals(6, visited.toSet().size)
        assertEquals(MovieResizeMode.FIT, mode.next())
    }

    @Test
    fun `repeat modes cycle OFF to ONE to ALL to OFF`() {
        assertEquals(MovieRepeatMode.ONE, MovieRepeatMode.OFF.next())
        assertEquals(MovieRepeatMode.ALL, MovieRepeatMode.ONE.next())
        assertEquals(MovieRepeatMode.OFF, MovieRepeatMode.ALL.next())
    }

    @Test
    fun `speed presets include requested 1_25x 1_5x 2x 3x and 4x`() {
        assertTrue(MoviePlayerConstants.SPEED_PRESETS.containsAll(listOf(0.25f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f)))
        assertEquals("1x", MoviePlayerUtils.formatSpeed(1.0f))
        assertEquals("1.25x", MoviePlayerUtils.formatSpeed(1.25f))
        assertEquals("1.5x", MoviePlayerUtils.formatSpeed(1.5f))
        assertEquals("2x", MoviePlayerUtils.formatSpeed(2.0f))
        assertEquals("3x", MoviePlayerUtils.formatSpeed(3.0f))
    }

    @Test
    fun `time formatting handles minutes and hours`() {
        assertEquals("00:00", MoviePlayerUtils.formatTime(0L))
        assertEquals("01:05", MoviePlayerUtils.formatTime(65_000L))
        assertEquals("1:02:03", MoviePlayerUtils.formatTime(3_723_000L))
    }

    @Test
    fun `shiftSubtitleTimestamps moves SRT and VTT cues safely without going negative`() {
        val srt = "1\n00:00:01,500 --> 00:00:04,000\nHello\n"
        val forward = MoviePlayerUtils.shiftSubtitleTimestamps(srt, 1_500)
        assertTrue(forward.contains("00:00:03,000 --> 00:00:05,500"))

        val clamped = MoviePlayerUtils.shiftSubtitleTimestamps(srt, -5_000)
        assertTrue(clamped.contains("00:00:00,000 --> 00:00:00,000"))

        val vtt = "WEBVTT\n\n00:01:00.250 --> 00:01:02.500\nHi\n"
        val shiftedVtt = MoviePlayerUtils.shiftSubtitleTimestamps(vtt, 750)
        assertTrue(shiftedVtt.contains("00:01:01.000 --> 00:01:03.250"))
    }

    @Test
    fun `subtitleMimeTypeForName detects srt vtt and ass`() {
        assertEquals("application/x-subrip", MoviePlayerUtils.subtitleMimeTypeForName("movie.SRT"))
        assertEquals("text/vtt", MoviePlayerUtils.subtitleMimeTypeForName("movie.vtt"))
        assertEquals("text/x-ssa", MoviePlayerUtils.subtitleMimeTypeForName("movie.ass"))
        assertEquals("text/x-ssa", MoviePlayerUtils.subtitleMimeTypeForName("movie.ssa"))
    }

    @Test
    fun `AB loop wraps only after end timestamp`() {
        assertFalse(MoviePlayerUtils.shouldWrapAbLoop(4_000L, 5_000L, 10_000L))
        assertFalse(MoviePlayerUtils.shouldWrapAbLoop(9_999L, 5_000L, 10_000L))
        assertTrue(MoviePlayerUtils.shouldWrapAbLoop(10_000L, 5_000L, 10_000L))
        assertFalse(MoviePlayerUtils.shouldWrapAbLoop(10_000L, 5_000L, 5_100L))
    }

    @Test
    fun `resumePositionToSave ignores very start and finished videos`() {
        assertNull(MoviePlayerUtils.resumePositionToSave(2_000L, 100_000L))
        assertEquals(30_000L, MoviePlayerUtils.resumePositionToSave(30_000L, 100_000L))
        assertNull(MoviePlayerUtils.resumePositionToSave(99_000L, 100_000L))
    }

    @Test
    fun `volume boost maps 100 to 0 mB and 200 to 1200 mB`() {
        assertEquals(0, MoviePlayerUtils.volumeBoostMillibels(100))
        assertEquals(600, MoviePlayerUtils.volumeBoostMillibels(150))
        assertEquals(1200, MoviePlayerUtils.volumeBoostMillibels(200))
        assertEquals(1200, MoviePlayerUtils.volumeBoostMillibels(350))
    }

    @Test
    fun `computeSurfaceSize honors stretch fit and fill modes`() {
        val (stW, stH) = MoviePlayerUtils.computeSurfaceSize(1000, 500, 1920, 1080, MovieResizeMode.STRETCH)
        assertEquals(1000f, stW, 0.1f)
        assertEquals(500f, stH, 0.1f)

        val (fitW, fitH) = MoviePlayerUtils.computeSurfaceSize(1000, 1000, 2000, 1000, MovieResizeMode.FIT)
        assertEquals(1000f, fitW, 0.1f)
        assertEquals(500f, fitH, 0.1f)

        val (fillW, fillH) = MoviePlayerUtils.computeSurfaceSize(1000, 1000, 2000, 1000, MovieResizeMode.FILL)
        assertEquals(2000f, fillW, 0.1f)
        assertEquals(1000f, fillH, 0.1f)
    }

    @Test
    fun `clampPan keeps zoomed video within bounds`() {
        assertEquals(0f, MoviePlayerUtils.clampPan(150f, 1000f, 1.0f), 0.01f)
        assertEquals(500f, MoviePlayerUtils.clampPan(900f, 1000f, 2.0f), 0.01f)
        assertEquals(-500f, MoviePlayerUtils.clampPan(-900f, 1000f, 2.0f), 0.01f)
    }
}
