/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {
    @Test
    fun `an empty store gives the defaults`() {
        assertEquals(ColorIslandSettings.Default, readSettings(preferencesOf()))
    }

    @Test
    fun `what version 1 0 saved is still read`() {
        val s = readSettings(
            preferencesOf(
                booleanPreferencesKey("enabled") to true, booleanPreferencesKey("idle_timeout_never") to true,
                intPreferencesKey("idle_timeout_ms") to 8_000, stringPreferencesKey("theme_mode") to "dark",
                booleanPreferencesKey("stock_island_off") to false
            )
        )
        assertTrue(s.enabled)
        assertTrue(s.idleTimeoutNever)
        assertEquals(8_000, s.idleTimeoutMs)
        assertEquals("dark", s.themeMode)
        assertEquals(false, s.stockIslandOff)
    }

    @Test
    fun `values out of range are brought back`() {
        val s = readSettings(
            preferencesOf(
                floatPreferencesKey("island_x") to 900f, floatPreferencesKey("island_y") to -900f,
                intPreferencesKey("island_size") to 5
            )
        )
        assertEquals(ColorIslandSettings.MOVE_X.endInclusive, s.islandX)
        assertEquals(ColorIslandSettings.MOVE_Y.start, s.islandY)
        assertEquals(ColorIslandSettings.SIZE.first, s.islandSize)
    }
}
