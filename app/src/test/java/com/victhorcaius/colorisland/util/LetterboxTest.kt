/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import org.junit.Assert.assertEquals
import org.junit.Test

class LetterboxTest {
    private fun bars(top: Int, bottom: Int, dark: Int = 9) = Letterbox.bars(90) { if (it < top || it >= 90 - bottom) dark else 140 }

    @Test
    fun `equal bars on both sides are cut off, with the line between`() {
        assertEquals(12, bars(11, 11))
        assertEquals("a little uneven is still a bar", 13, bars(11, 12))
    }

    @Test
    fun `a picture that is dark at one side or all over stays whole`() {
        assertEquals(0, bars(0, 0))
        assertEquals(0, bars(20, 0))
        assertEquals(0, bars(20, 8))
        assertEquals("too much to be bars", 0, bars(40, 40))
        assertEquals(0, Letterbox.bars(90) { 5 })
        assertEquals("grey is a colour", 0, bars(11, 11, dark = 60))
    }
}
