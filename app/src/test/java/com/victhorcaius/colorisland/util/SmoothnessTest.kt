/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothnessTest {
    @Test
    fun `only the whole app translated counts`() {
        assertTrue(Smoothness.translated("    arm64: [status=speed] [reason=cmdline] [primary-abi]"))
        assertFalse(Smoothness.translated("    arm64: [status=speed-profile] [reason=bg-dexopt] [primary-abi]"))
        assertFalse(Smoothness.translated("    arm64: [status=verify] [reason=install]"))
        assertFalse(Smoothness.translated(""))
    }
}
