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
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.MiddleKind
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
        assertEquals("the one size there was up to 1.7", ColorIslandSettings.WIDTH.first to ColorIslandSettings.HEIGHT.first, s.islandWidth to s.islandHeight)
        val larger = readSettings(preferencesOf(intPreferencesKey("island_size") to 120))
        assertEquals(168 to 36, larger.islandWidth to larger.islandHeight)
    }

    @Test
    fun `everything that is written comes back the same`() {
        val changed = ColorIslandSettings(
            enabled = true, islandX = 3.5f, islandY = -2f, islandWidth = 171, islandHeight = 27, alwaysThere = false, idleTimeoutNever = true, idleTimeoutMs = 9_000,
            animSpeedPortrait = "snappy", hapticStrength = "off", disabledEvents = setOf("music"), disabledNotificationPackages = setOf("a.b"),
            autoExpandOnNotification = false, dnd = DndChoice.Off, showMusicLyrics = false, bubbles = 1,
            middle = listOf(MiddleKind.Message, MiddleKind.Music), spinCover = false, effects = false, showOnLockScreen = false, hideAllOnLockScreen = true,
            lockScreenPrivacy = "AppIconOnly", hideInFullscreen = false, hideIconsBehindIsland = false, clockGap = 0, batteryGap = 17,
            blockSystemPopups = false, keepAlive = false, stockIslandOff = false, themeMode = "light", recordLogs = true
        )
        val store = mutablePreferencesOf()
        writeSettings(store, changed)
        assertEquals(changed, readSettings(store))
        writeSettings(store, changed.copy(middle = emptyList()))
        assertEquals("nobody before others is a choice, too", emptyList<MiddleKind>(), readSettings(store).middle)
    }

    @Test
    fun `whoever had switched the bubble off up to 1 5 has none`() {
        assertEquals(0, readSettings(preferencesOf(booleanPreferencesKey("second_bubble") to false)).bubbles)
        assertEquals(2, readSettings(preferencesOf(booleanPreferencesKey("second_bubble") to true)).bubbles)
    }
}
