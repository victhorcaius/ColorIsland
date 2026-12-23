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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HoleTest {
    @Test
    fun `the place ColorOS keeps is taken as it is`() {
        val hole = Hole.fromProperty("589,51:667,129", 1256, 1256)!!
        assertEquals(628f, hole.centreX, 0.01f)
        assertEquals(90f, hole.centreY, 0.01f)
        assertEquals(78f, hole.size, 0.01f)
    }

    @Test
    fun `a lower screen resolution scales it`() {
        val hole = Hole.fromProperty("589,51:667,129", 942, 1256)!!
        assertEquals(471f, hole.centreX, 0.01f)
        assertEquals(58.5f, hole.size, 0.01f)
    }

    @Test
    fun `nonsense is no hole`() {
        for (text in listOf(null, "", "0,0:0,0", "abc", "1,2", "a,b:c,d", "0,0:1256,100", "600,900:680,980", "-1,-1:-1,-1")) {
            assertNull(text, Hole.fromProperty(text, 1256, 1256))
        }
    }

    @Test
    fun `the lens is the round end of a cutout that starts at the edge`() {
        val hole = Hole.fromCutout(589f, 0f, 667f, 129f, 1256)!!
        assertEquals(90f, hole.centreY, 0.01f)
        assertEquals(78f, hole.size, 0.01f)
        val floating = Hole.fromCutout(589f, 51f, 667f, 129f, 1256)!!
        assertEquals(hole, floating)
    }

    @Test
    fun `the black runs around the whole lens at every size`() {
        for (percent in listOf(70, 100, 130)) {
            val f = IslandFrame.of(1256f, 3f, Hole(628f, 90f, 78f), 0f, 0f, percent)
            assertTrue(f.capsuleHeight >= 78f + 2 * 4f)
            assertEquals("centred on the lens", 628f, f.centreX, 0f)
            assertTrue(f.widths.zipWithNext().all { (a, b) -> a < b })
        }
        val f = IslandFrame.of(1256f, 3f, Hole(628f, 90f, 78f), 0f, 0f, 100)
        assertEquals("the widest ColorOS draws", 167f * 3f, f.widths.last(), 0.01f)
    }

    @Test
    fun `the user moves it in steps of half a dp`() {
        val f = IslandFrame.of(1256f, 3f, Hole(628f, 90f, 78f), 1.5f, -2f, 100)
        assertEquals(632.5f, f.centreX, 0.01f)
        assertEquals(84f, f.centreY, 0.01f)
    }

    @Test
    fun `on its side the island sits in the middle of the status bar`() {
        for (bar in listOf(72f, 90f, 120f)) for (percent in listOf(70, 100, 130)) {
            val f = IslandFrame.sideways(2760f, 3f, bar, percent, 1256f)
            assertEquals(1380f, f.centreX, 0f)
            assertTrue("inside the bar", f.capsuleHeight <= bar && f.centreY - f.capsuleHeight / 2f >= 0f)
            assertEquals("a card is a little smaller than upright", (1256f - 96f) * f.cardScale, f.cardWidth, 0.01f)
            assertEquals("and in the middle", 1380f, f.cardLeft + f.cardWidth / 2f, 0.01f)
            assertTrue("below the bar", f.cardTop >= bar)
        }
    }
}
