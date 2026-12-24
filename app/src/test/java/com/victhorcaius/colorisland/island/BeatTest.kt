/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatTest {
    private val ms = 1_000_000L

    /** A screen with a frame every [every] ns, the first one [phase] after the clock's zero. */
    private inner class Screen(val every: Long, val phase: Long) {
        var now = 50 * ms
        private var from: Long? = null
        var frames = 0
        val beats = Beats({ now }) { from = it }

        fun pass(time: Long) {
            val end = now + time
            while (true) {
                // A wait ends up to a millisecond late, and the frame after it is the next one on the grid
                val asked = from?.let { maxOf(it, now) + 700_000L } ?: break
                val at = (asked - phase + every - 1) / every * every + phase
                if (at > end) break
                now = at + 200_000L
                from = null
                frames++
                beats.frame(at)
            }
            now = end
        }

        fun drawn(vararg rates: Int): List<List<Long>> {
            val times = rates.map { ArrayList<Long>() }
            val all = rates.mapIndexed { i, rate -> beats.follow { times[i] += it; rate }.also { pass(11 * ms) } }
            frames = 0
            val start = now
            pass(1_000 * ms)
            all.forEach(beats::leave)
            return times.map { list -> list.filter { it >= start } }
        }
    }

    private fun gaps(times: List<Long>) = times.zipWithNext { a, b -> (b - a) / 1e6 }

    @Test
    fun `drawn evenly whatever the screen, and only as often as it takes`() {
        for (phase in 0L..8L step 2) {
            val slow = Screen(8_333_333L, phase * ms).drawn(SLOW_BEATS).single()
            assertTrue("30 frames and not 120, it had ${slow.size}", slow.size in 29..31)
            assertTrue("${gaps(slow)}", gaps(slow).all { it in 33.2..33.5 })
            assertTrue("two frames each time", gaps(Screen(8_333_333L, phase * ms).drawn(BEATS).single()).all { it in 16.6..16.8 })
            val sixty = Screen(16_666_667L, phase * ms).drawn(BEATS).single()
            assertTrue("a slow screen shows them in each of its frames: ${gaps(sixty)}", gaps(sixty).all { it in 16.6..16.8 })
            val ninety = gaps(Screen(11_111_111L, phase * ms).drawn(SLOW_BEATS).single())
            assertTrue("$ninety", ninety.all { it in 33.2..33.5 })
        }
    }

    @Test
    fun `what runs side by side is drawn in the same frames`() {
        for (rates in listOf(intArrayOf(SLOW_BEATS, BEATS), intArrayOf(BEATS, SLOW_BEATS), intArrayOf(SLOW_BEATS, SLOW_BEATS), intArrayOf(5, SLOW_BEATS, BEATS))) {
            val screen = Screen(8_333_333L, 3 * ms)
            val times = screen.drawn(*rates)
            assertTrue("${rates.toList()} took ${screen.frames} frames", screen.frames <= rates.max() + 1)
            assertTrue(times.all { it.isNotEmpty() })
        }
    }

    @Test
    fun `the song sets the pace, and nobody is woken for somebody who has left`() {
        val screen = Screen(8_333_333L, 0L)
        var rate = 10
        var sung = 0
        val song = screen.beats.follow { sung++; rate }
        screen.pass(1_000 * ms)
        assertTrue("nobody sings: $sung", sung in 9..12)
        rate = BEATS
        screen.pass(200 * ms)
        sung = 0
        screen.pass(1_000 * ms)
        assertTrue("$sung", sung in 59..61)
        screen.beats.leave(song)
        screen.frames = 0
        screen.pass(1_000 * ms)
        assertEquals(0, screen.frames)
    }
}
