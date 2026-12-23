/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import com.victhorcaius.colorisland.service.BarWatch.Listed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarWatchTest {
    private fun read(vararg readings: Boolean): Listed {
        var last = Listed.Unknown
        var missed = 0
        for (shown in readings) {
            last = BarWatch.next(last, shown, missed)
            missed = if (shown) 0 else missed + 1
        }
        return last
    }

    @Test
    fun `gone only after it was there and missed twice`() {
        assertEquals(Listed.Unknown, read(false, false, false))
        assertEquals(Listed.There, read(false, true))
        assertEquals("one reading can be wrong", Listed.There, read(true, false))
        assertEquals(Listed.Gone, read(true, false, false))
        assertEquals("swiped in again", Listed.There, read(true, false, false, true))
        assertEquals(Listed.There, read(true, false, true, false))
    }

    @Test
    fun `the module is believed until the list knows better`() {
        assertTrue(BarWatch.shown(true, Listed.Unknown))
        assertTrue(BarWatch.shown(true, Listed.There))
        assertFalse("it left without a word", BarWatch.shown(true, Listed.Gone))
        assertFalse(BarWatch.shown(false, Listed.There))
        assertFalse("without the module the list alone counts", BarWatch.shown(null, Listed.Unknown))
        assertTrue(BarWatch.shown(null, Listed.There))
    }
}
