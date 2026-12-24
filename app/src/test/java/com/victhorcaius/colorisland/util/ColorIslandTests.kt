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
import com.victhorcaius.colorisland.ui.app.EventGroup
import com.victhorcaius.colorisland.util.UnlockScan.Kind
import com.victhorcaius.colorisland.util.UnlockScan.State
import com.victhorcaius.colorisland.util.UnlockScan.Verdict
import com.victhorcaius.colorisland.xposed.LinkContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ColorIslandTests {
    // ---- unlock animation

    private fun after(vararg events: Int, now: Long = 100_000L): State =
        events.fold(State()) { s, e -> UnlockScan.next(s, e, now) }

    @Test
    fun `nothing plays while the phone reports nothing about a face`() {
        assertFalse(after(LinkContract.UNLOCK_FACE_STOP).active)
        assertFalse(after(LinkContract.UNLOCK_FACE_FAIL).active)
    }

    @Test
    fun `a finger that unlocks plays the fingerprint, never the face`() {
        val s = after(LinkContract.UNLOCK_FINGER_MATCH)
        assertTrue(s.active)
        assertEquals(Kind.Finger, s.kind)
        assertEquals(Verdict.Match, s.verdict)
    }

    @Test
    fun `a finger takes over from a running face scan`() {
        val s = after(LinkContract.UNLOCK_FACE_START, LinkContract.UNLOCK_FINGER_MATCH)
        assertEquals(Kind.Finger, s.kind)
        assertEquals(2, s.session)
    }

    @Test
    fun `a face scan ends with what the phone says`() {
        assertEquals(Verdict.Match, after(LinkContract.UNLOCK_FACE_START, LinkContract.UNLOCK_FACE_MATCH).verdict)
        assertEquals(Verdict.Fail, after(LinkContract.UNLOCK_FACE_START, LinkContract.UNLOCK_FACE_FAIL).verdict)
        assertEquals(Verdict.Gone, after(LinkContract.UNLOCK_FACE_START, LinkContract.UNLOCK_FACE_STOP).verdict)
    }

    @Test
    fun `one unlock told twice plays once`() {
        val first = UnlockScan.next(State(), LinkContract.UNLOCK_FINGER_MATCH, 5_000L)
        val done = first.copy(active = false)
        assertEquals(done, UnlockScan.next(done, LinkContract.UNLOCK_FINGER_MATCH, 5_400L))
        assertEquals(done, UnlockScan.next(done, LinkContract.UNLOCK_FACE_START, 5_400L))
        assertTrue(UnlockScan.next(done, LinkContract.UNLOCK_FINGER_MATCH, 9_000L).active)
    }

    @Test
    fun `a late stop does not undo a match`() {
        val s = after(LinkContract.UNLOCK_FACE_START, LinkContract.UNLOCK_FACE_MATCH, LinkContract.UNLOCK_FACE_STOP)
        assertEquals(Verdict.Match, s.verdict)
    }

    @Test
    fun `one that nobody played does not block the next`() {
        val lost = UnlockScan.next(State(), LinkContract.UNLOCK_FINGER_FAIL, 1_000L)
        assertTrue(lost.active)
        assertEquals(Kind.Face, UnlockScan.next(lost, LinkContract.UNLOCK_FACE_START, 60_000L).kind)
    }

    // ---- phone

    @Test
    fun `only ColorOS 15 fits`() {
        assertTrue(PhoneCheck.fits(35, "OPPO", "V15.0.0"))
        assertTrue(PhoneCheck.fits(35, "OnePlus", null))
        assertFalse(PhoneCheck.fits(36, "OPPO", "V16.0.0"))
        assertTrue(PhoneCheck.fits(34, "OPPO", "V14.0.0"))
        assertTrue("OxygenOS", PhoneCheck.fits(34, "OnePlus", "V14.0.0"))
        assertTrue("whatever its version is called", PhoneCheck.fits(35, "OnePlus", "OxygenOS 15"))
        assertFalse(PhoneCheck.fits(33, "OPPO", "V13.1.0"))
        assertFalse(PhoneCheck.fits(35, "Google", null))
    }

    // ---- root

    private fun sh(script: String) = ProcessBuilder("sh", "-c", script).start()
    private val pool = RootSessionPool { throw IOException("not used") }

    private fun find(vararg scripts: Pair<String, String?>) = RootLauncher.find(
        scripts.map { RootWay(it.first, it.first) }, 5_000L,
        { way -> scripts.first { it.first == way.command }.second?.let(::sh) ?: throw IOException("error=2, No such file or directory") },
        pool
    )

    /** A stand-in for a root shell: answers `id -u` with 0. */
    private val rootShell = "sed -u 's/id -u/echo 0/' | sh"

    @Test
    fun `the first way that is root wins, those before it are listed`() {
        val (session, attempts) = find("su" to null, "refused" to "exit 1", "su2" to rootShell, "x/libciroot.so" to rootShell, "never" to null)
        assertEquals(listOf(RootAnswer.Missing, RootAnswer.Refused, RootAnswer.Root), attempts.map { it.answer })
        assertTrue(session != null)
        session?.close()
    }

    @Test
    fun `exit codes of the helper say what happened`() {
        val (session, attempts) = find("a/libciroot.so" to "exit 41", "b/libciroot.so" to "exit 42", "c/libciroot.so" to "exit 159")
        assertNull(session)
        assertEquals(listOf(RootAnswer.Missing, RootAnswer.Refused, RootAnswer.OldProcess), attempts.map { it.answer })
    }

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
        assertEquals(IslandEvent.entries.toSet(), tiles.toSet())
        assertEquals(tiles.size, tiles.toSet().size)
    }
}
