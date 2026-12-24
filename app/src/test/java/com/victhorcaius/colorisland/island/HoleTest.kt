/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import com.victhorcaius.colorisland.data.ColorIslandSettings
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
        for (high in ColorIslandSettings.HEIGHT) {
            val f = IslandFrame.of(1256f, 3f, Hole(628f, 90f, 78f), 0f, 0f, 140, high)
            assertTrue(f.capsuleHeight >= 78f + 2 * 3f)
            assertEquals("centred on the lens", 628f, f.centreX, 0f)
        }
    }

    @Test
    fun `width and height are what the user has set, each for itself`() {
        for (wide in listOf(90, 140, 240, 290)) for (high in listOf(30, 44)) {
            val f = IslandFrame.of(1256f, 3f, Hole(628f, 90f, 78f), 0f, 0f, wide, high)
            assertEquals(wide * 3f, f.capsuleWidth, 0.01f)
            assertEquals(high * 3f, f.capsuleHeight, 0.01f)
            assertTrue("a sign has room beside the lens", f.sideLimit >= 24f * 3f)
        }
    }

    @Test
    fun `whatever size is chosen, it stays on the screen with its bubbles`() {
        for (screen in listOf(1080f, 1256f)) for (wide in ColorIslandSettings.WIDTH step 10) for (high in ColorIslandSettings.HEIGHT step 5) {
            val f = IslandFrame.of(screen, 3f, Hole(screen / 2f, 78f, 72f), 0f, 0f, wide, high)
            val what = "$wide x $high on $screen"
            if (high <= 44) assertEquals("the middle is the lens: $what", f.centreY, f.capsuleY, 0f)
            assertTrue("not above the screen: $what", f.capsuleY - f.capsuleHeight / 2f >= 0f)
            assertTrue("the lens is in it: $what", f.hole.bottom <= f.capsuleY + f.capsuleHeight / 2f)
            assertTrue("nothing beside the screen: $what", f.capsuleWidth / 2f + f.bubbleReach <= screen / 2f)
            assertTrue("a card is below it: $what", f.cardTop >= f.capsuleY + f.capsuleHeight / 2f)
        }
    }

    @Test
    fun `the user moves it in steps of half a dp`() {
        val f = IslandFrame.of(1256f, 3f, Hole(628f, 90f, 78f), 1.5f, -2f, 140, 30)
        assertEquals(632.5f, f.centreX, 0.01f)
        assertEquals(84f, f.centreY, 0.01f)
    }

    @Test
    fun `on its side the island sits in the middle of the status bar`() {
        for (bar in listOf(72f, 90f, 120f)) for (high in listOf(24, 30, 44)) {
            val f = IslandFrame.sideways(2760f, 3f, bar, 140, high, 1256f)
            assertEquals(1380f, f.centreX, 0f)
            assertTrue("inside the bar", f.capsuleHeight <= bar && f.centreY - f.capsuleHeight / 2f >= 0f)
            assertEquals("a card is a little smaller than upright", (1256f - 96f) * f.cardScale, f.cardWidth, 0.01f)
            assertEquals("and in the middle", 1380f, f.cardLeft + f.cardWidth / 2f, 0.01f)
            assertTrue("below the bar", f.cardTop >= bar)
        }
    }
}
