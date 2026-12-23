/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import com.victhorcaius.colorisland.util.UnlockScan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class UnlockScoreTest {
    @Test
    fun `whenever the face is found the rings end flat in one circle without a jump`() {
        for (at in listOf(0.56f, 0.7f, 0.93f, 1.4f, 2.05f, 4.2f)) {
            val score = UnlockScore(UnlockScan.Kind.Face)
            val before = List(score.rings()) { score.ring(it, at) }
            score.decide(at, false)
            for (i in 0 until score.rings()) {
                assertEquals(before[i].flat, score.ring(i, at).flat, 1e-3f)
                assertEquals("ring $i lies flat", 1f, score.ring(i, score.closedAt).flat, 1e-3f)
                var last = score.ring(i, at)
                var t = at
                while (t < score.closedAt) {
                    t += 1f / 120f
                    val now = score.ring(i, t)
                    assertTrue("ring $i jumps at $t", abs(now.flat - last.flat) < 0.12f && abs(now.angle - last.angle) < 0.1f)
                    last = now
                }
            }
            assertTrue("done soon after", score.endAt - at < 1.4f)
        }
    }

    @Test
    fun `every ridge of the print ends as the whole circle`() {
        val score = UnlockScore(UnlockScan.Kind.Finger)
        score.decide(0.52f, false)
        for (i in 0 until score.ridges) {
            val start = score.ridge(i, 0f)
            assertEquals("nothing is there at first", 0f, start.sweep, 0.01f)
            val print = score.ridge(i, UnlockScore.LIFT_AT)
            assertTrue("an open ridge", print.sweep in 100f..300f)
            val end = score.ridge(i, score.closedAt)
            assertEquals(1f, end.radius, 1e-3f)
            assertEquals(360f, end.sweep, 0.1f)
            assertEquals(1f, end.flat, 1e-3f)
            assertEquals(1f, end.alpha, 1e-2f)
        }
        assertEquals(0f, score.tick(score.tickAt), 0f)
        assertEquals(1f, score.tick(score.endAt), 0f)
        assertEquals(0f, score.red(score.endAt), 0f)
    }

    @Test
    fun `a refusal turns red and shakes`() {
        for (kind in UnlockScan.Kind.entries) {
            val score = UnlockScore(kind)
            score.decide(0.6f, true)
            assertEquals(1f, score.red(score.endAt), 0f)
            assertTrue((0..40).any { abs(score.shake(score.closedAt + it / 100f)) > 0.4f })
            assertEquals(0f, score.shake(score.endAt), 0f)
        }
    }
}
