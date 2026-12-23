/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import android.media.AudioManager
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandPriority
import com.victhorcaius.colorisland.model.IslandTimings
import com.victhorcaius.colorisland.model.VolumeDirection
import com.victhorcaius.colorisland.model.VolumeStates
import com.victhorcaius.colorisland.model.VolumeStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeProgressTests {

    private fun volumeCard(
        level: Int = 9,
        max: Int = 15,
        stream: VolumeStream = VolumeStream.Music,
        direction: VolumeDirection = VolumeDirection.Up,
        previousPercent: Int? = 53,
        muted: Boolean = false,
        timeMillis: Long = 1_000L
    ): IslandNotification = IslandNotification(
        key = VolumeEventTracker.KEY_VOLUME,
        packageName = "com.android.systemui",
        appName = "System",
        title = stream.pulseTitle,
        text = "${VolumeStates.levelPercent(level, max, muted)}%",
        category = VolumeStates.encodeCategory(stream, direction, previousPercent, muted),
        progress = if (muted) 0 else level,
        progressMax = max,
        mode = IslandMode.Volume,
        timeMillis = timeMillis
    )


    @Test
    fun volumeStatesEncodingFractionAndTiers() {
        val encoded = VolumeStates.encodeCategory(
            stream = VolumeStream.Ring,
            direction = VolumeDirection.Down,
            previousPercent = 80,
            muted = false
        )
        val parsed = VolumeStates.parseCategory(encoded)
        assertNotNull(parsed)
        assertEquals(VolumeStream.Ring, parsed!!.stream)
        assertEquals(VolumeDirection.Down, parsed.direction)
        assertEquals(80, parsed.previousPercent)
        assertFalse(parsed.muted)

        assertEquals(0, VolumeStates.glyphTier(0, muted = false))
        assertEquals(0, VolumeStates.glyphTier(50, muted = true))
        assertEquals(1, VolumeStates.glyphTier(20, muted = false))
        assertEquals(2, VolumeStates.glyphTier(50, muted = false))
        assertEquals(3, VolumeStates.glyphTier(90, muted = false))

        val mutedCard = volumeCard(level = 5, max = 15, direction = VolumeDirection.Muted, muted = true)
        assertEquals(0, VolumeStates.percentOf(mutedCard))
        assertEquals(0f, VolumeStates.fractionOf(mutedCard), 0.0001f)
        assertTrue(VolumeStates.isMuted(mutedCard))
    }




    @Test
    fun volumeTrackerSuppressesBaselineBurstsAndDetectsDirection() {
        val tracker = VolumeEventTracker()
        tracker.captureBaseline(
            listOf(
                VolumeSnapshot(AudioManager.STREAM_MUSIC, level = 5, min = 0, max = 15, muted = false),
                VolumeSnapshot(AudioManager.STREAM_RING, level = 4, min = 0, max = 7, muted = false),
                VolumeSnapshot(AudioManager.STREAM_NOTIFICATION, level = 4, min = 0, max = 7, muted = false),
                VolumeSnapshot(AudioManager.STREAM_SYSTEM, level = 4, min = 0, max = 7, muted = false)
            )
        )

        // Unchanged snapshot at startup / idle produces nothing.
        assertNull(
            tracker.onSnapshot(
                VolumeSnapshot(AudioManager.STREAM_MUSIC, level = 5, min = 0, max = 15, muted = false),
                nowMs = 1_000L
            )
        )

        // Volume up step emits Up card with progress & previous percentage.
        val steppedUp = tracker.onSnapshot(
            VolumeSnapshot(AudioManager.STREAM_MUSIC, level = 6, min = 0, max = 15, muted = false),
            nowMs = 1_100L
        )
        assertNotNull(steppedUp)
        assertEquals(6, steppedUp!!.progress)
        assertEquals(15, steppedUp.progressMax)
        assertEquals(VolumeDirection.Up, VolumeStates.directionOfCard(steppedUp))
        assertEquals(33, VolumeStates.parseCategory(steppedUp.category)!!.previousPercent)

        // Paired STREAM_SYSTEM within burst window is suppressed.
        assertNull(
            tracker.onSnapshot(
                VolumeSnapshot(AudioManager.STREAM_SYSTEM, level = 5, min = 0, max = 7, muted = false),
                nowMs = 1_150L
            )
        )

        // Ring change emits Ring card and suppresses immediate paired Notification broadcast.
        val ringChanged = tracker.onSnapshot(
            VolumeSnapshot(AudioManager.STREAM_RING, level = 5, min = 0, max = 7, muted = false),
            nowMs = 2_000L
        )
        assertNotNull(ringChanged)
        assertEquals(VolumeStream.Ring, VolumeStates.streamOf(ringChanged!!))
        assertNull(
            tracker.onSnapshot(
                VolumeSnapshot(AudioManager.STREAM_NOTIFICATION, level = 5, min = 0, max = 7, muted = false),
                nowMs = 2_050L
            )
        )

        // Volume down to 0 / muted emits Muted with 0 progress.
        val muted = tracker.onSnapshot(
            VolumeSnapshot(AudioManager.STREAM_MUSIC, level = 0, min = 0, max = 15, muted = true),
            nowMs = 3_000L
        )
        assertNotNull(muted)
        assertEquals(VolumeDirection.Muted, VolumeStates.directionOfCard(muted!!))
        assertEquals("0%", muted.text)

        // Edge key press at max emits explicit direction even if level stayed unchanged.
        tracker.noteKeyPressed(VolumeDirection.Up, nowMs = 4_000L)
        assertTrue(tracker.shouldFallbackEmitKeyEdge(nowMs = 4_085L))
        val explicitDir = tracker.consumePendingDirection(nowMs = 4_085L)
        val atMax = tracker.onSnapshot(
            VolumeSnapshot(AudioManager.STREAM_MUSIC, level = 15, min = 0, max = 15, muted = false),
            nowMs = 4_085L
        )!!
        assertEquals(VolumeDirection.Up, VolumeStates.directionOfCard(atMax))
        val clamped = tracker.onSnapshot(
            VolumeSnapshot(AudioManager.STREAM_MUSIC, level = 15, min = 0, max = 15, muted = false),
            nowMs = 4_200L,
            forceEmit = true,
            explicitDirection = VolumeDirection.Up
        )
        assertNotNull(clamped)
        assertEquals(15, clamped!!.progress)
        assertEquals(VolumeDirection.Up, explicitDir ?: VolumeStates.directionOfCard(clamped))
    }

}
