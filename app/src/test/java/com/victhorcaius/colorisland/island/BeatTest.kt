/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.island

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BeatTest {
    /** The times, ms, at which something that keeps [rates] is drawn within a second on a screen with a frame every [frameNs]. */
    private fun drawn(frameNs: Long, vararg rates: Int): List<List<Double>> {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofNanos(frameNs))
        val times = rates.map { ArrayList<Double>() }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            rates.forEachIndexed { i, rate ->
                LaunchedEffect(rate) {
                    // Waits by the clock of the test and not by the real one
                    withContext(Dispatchers.Main) {
                        var last = SystemClock.uptimeMillis() * 1_000_000L
                        while (true) last = onBeat(rate, last) { times[i] += it / 1e6 }
                    }
                }
            }
        }
        val from = SystemClock.uptimeMillis().toDouble()
        repeat(1_200) { shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.MILLISECONDS) }
        activity.finish()
        return times.map { all -> all.filter { it >= from + 100 && it < from + 1_100 } }
    }

    private fun gaps(times: List<Double>) = times.zipWithNext { a, b -> b - a }

    /** One after the other in one test: Compose does not get over a new main thread. */
    @Test
    fun `drawn evenly, and only as often as it takes`() {
        val fast = 8_333_333L
        val slow = drawn(fast, SLOW_BEATS).single()
        assertTrue("what turns slowly needs 30 frames and not 120, it had ${slow.size}", slow.size in 28..31)
        assertEquals("${gaps(slow)}", 0, gaps(slow).count { it < 24.0 || it > 42.0 })

        val words = gaps(drawn(fast, BEATS).single())
        assertTrue("${words.size}", words.size in 56..61)
        assertTrue("two frames each time: $words", words.count { it < 15.9 || it > 17.4 } <= 2)

        val (spin, sung) = drawn(fast, SLOW_BEATS, BEATS)
        assertTrue("both together need no more frames than one: $spin", spin.isNotEmpty() && spin.count { it !in sung } <= 1)

        val all = drawn(16_666_667L, BEATS).single()
        assertTrue("a slow screen shows them in each of its frames, it had ${all.size}", all.size in 56..61)
    }
}
