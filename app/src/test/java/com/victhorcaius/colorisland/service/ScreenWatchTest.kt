/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.view.Display
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenWatchTest {
    @Test
    fun `lit is not the same as in use`() {
        assertTrue(ScreenWatch.inUse(true, Display.STATE_ON))
        assertTrue("a phone that does not tell", ScreenWatch.inUse(true, Display.STATE_UNKNOWN))
        assertFalse("always-on display", ScreenWatch.inUse(false, Display.STATE_DOZE))
        assertFalse("the dark screen that waits for a finger may be lit fully", ScreenWatch.inUse(false, Display.STATE_ON))
        assertFalse("on its way to sleep", ScreenWatch.inUse(true, Display.STATE_DOZE))
        assertFalse(ScreenWatch.inUse(true, Display.STATE_DOZE_SUSPEND))
        assertFalse(ScreenWatch.inUse(true, Display.STATE_OFF))
    }
}
