/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.util

import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.ui.app.EventGroup
import com.victhorcaius.colorisland.util.UnlockScan.Kind
import com.victhorcaius.colorisland.util.UnlockScan.State
import com.victhorcaius.colorisland.util.UnlockScan.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorIslandTests {
    // ---- unlock animation

    private fun after(vararg events: Int, now: Long = 100_000L): State =
        events.fold(State()) { s, e -> UnlockScan.next(s, e, now) }

    @Test
    fun `nothing plays while the phone reports nothing about a face`() {
        assertFalse(after(UnlockScan.UNLOCK_FACE_STOP).active)
        assertFalse(after(UnlockScan.UNLOCK_FACE_FAIL).active)
    }

    @Test
    fun `a finger that unlocks plays the fingerprint, never the face`() {
        val s = after(UnlockScan.UNLOCK_FINGER_MATCH)
        assertTrue(s.active)
        assertEquals(Kind.Finger, s.kind)
        assertEquals(Verdict.Match, s.verdict)
    }

    @Test
    fun `a finger takes over from a running face scan`() {
        val s = after(UnlockScan.UNLOCK_FACE_START, UnlockScan.UNLOCK_FINGER_MATCH)
        assertEquals(Kind.Finger, s.kind)
        assertEquals(2, s.session)
    }

    @Test
    fun `a face scan ends with what the phone says`() {
        assertEquals(Verdict.Match, after(UnlockScan.UNLOCK_FACE_START, UnlockScan.UNLOCK_FACE_MATCH).verdict)
        assertEquals(Verdict.Fail, after(UnlockScan.UNLOCK_FACE_START, UnlockScan.UNLOCK_FACE_FAIL).verdict)
        assertEquals(Verdict.Gone, after(UnlockScan.UNLOCK_FACE_START, UnlockScan.UNLOCK_FACE_STOP).verdict)
    }

    @Test
    fun `one unlock told twice plays once`() {
        val first = UnlockScan.next(State(), UnlockScan.UNLOCK_FINGER_MATCH, 5_000L)
        val done = first.copy(active = false)
        assertEquals(done, UnlockScan.next(done, UnlockScan.UNLOCK_FINGER_MATCH, 5_400L))
        assertEquals(done, UnlockScan.next(done, UnlockScan.UNLOCK_FACE_START, 5_400L))
        assertTrue(UnlockScan.next(done, UnlockScan.UNLOCK_FINGER_MATCH, 9_000L).active)
    }

    @Test
    fun `a late stop does not undo a match`() {
        val s = after(UnlockScan.UNLOCK_FACE_START, UnlockScan.UNLOCK_FACE_MATCH, UnlockScan.UNLOCK_FACE_STOP)
        assertEquals(Verdict.Match, s.verdict)
    }

    @Test
    fun `one that nobody played does not block the next`() {
        val lost = UnlockScan.next(State(), UnlockScan.UNLOCK_FINGER_FAIL, 1_000L)
        assertTrue(lost.active)
        assertEquals(Kind.Face, UnlockScan.next(lost, UnlockScan.UNLOCK_FACE_START, 60_000L).kind)
    }

    // ---- status bar

    private fun flags(left: Float, right: Float, s: ColorIslandSettings = ColorIslandSettings.Default.copy(enabled = true), taking: Boolean = true) =
        BarLink.flagsFor(s, true, taking, left, right, 360f)

    @Test
    fun `only what the island reaches has to go`() {
        assertEquals(BarLink.NO_POPUPS, flags(168f, 192f))
        assertEquals(BarLink.NO_ICONS or BarLink.NO_POPUPS, flags(97f, 263f))
        assertEquals("one icon does not reach that far", BarLink.NO_POPUPS, BarLink.flagsFor(ColorIslandSettings.Default.copy(enabled = true), true, true, 97f, 263f, 360f, icons = 1))
        assertEquals(BarLink.NO_ICONS or BarLink.NO_SYSTEM_INFO or BarLink.NO_POPUPS, flags(97f, 300f))
        assertEquals(BarLink.NO_ICONS or BarLink.NO_SYSTEM_INFO or BarLink.NO_CLOCK or BarLink.NO_POPUPS, flags(16f, 344f))
    }

    @Test
    fun `pop-ups stay as long as the island does not take notifications`() {
        assertEquals(BarLink.NO_ICONS, flags(97f, 263f, taking = false))
        assertEquals(0, BarLink.flagsFor(ColorIslandSettings.Default.copy(enabled = false), true, true, 16f, 344f, 360f))
        assertEquals(0, BarLink.flagsFor(ColorIslandSettings.Default.copy(enabled = true), false, true, 16f, 344f, 360f))
    }

    // ---- the island ColorOS has itself

    @Test
    fun `the stock island is only switched off when nothing else is in its package`() {
        val own = "${StockIsland.PACKAGE}.seedling.plugin.SeedlingPluginService"
        assertTrue(StockIsland.isAlone(listOf(own, "androidx.room.MultiInstanceInvalidationService")))
        assertFalse(StockIsland.isAlone(listOf(own, "${StockIsland.PACKAGE}.volume.VolumePluginService")))
        assertFalse(StockIsland.isAlone(emptyList()))
    }

    @Test
    fun `what has to be put back is kept once and forgotten when it is done`() {
        val back = StockIsland.command(off = false)
        assertTrue(back.startsWith("pm enable --user "))
        val both = ShellLink.endsWith("settings put global adb_enabled 0", back, true)
        assertEquals("settings put global adb_enabled 0; $back", both)
        assertEquals(both, ShellLink.endsWith(both, back, true))
        assertEquals("settings put global adb_enabled 0", ShellLink.endsWith(both, back, false))
        assertEquals("", ShellLink.endsWith("", back, false))
    }

    // ---- permissions

    @Test
    fun `the overlay service is added once and others stay`() {
        assertEquals("a/b:me/s", IslandGrants.mergeColonSeparated("a/b", "me/s"))
        assertEquals("a/b:me/s", IslandGrants.mergeColonSeparated("a/b:me/s", "me/s"))
        assertEquals("me/s", IslandGrants.mergeColonSeparated("null", "me/s"))
    }

    // ---- event tiles

    @Test
    fun `every event has exactly one tile`() {
        val tiles = EventGroup.entries.flatMap { it.events.toList() }
        // Nothing tells this edition of an unlock
        assertEquals(IslandEvent.entries.toSet() - IslandEvent.FACE_UNLOCK, tiles.toSet())
        assertEquals(tiles.size, tiles.toSet().size)
    }
}
