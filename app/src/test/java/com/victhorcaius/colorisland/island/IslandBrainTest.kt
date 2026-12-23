/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandNotificationAction
import com.victhorcaius.colorisland.util.UnlockScan
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IslandBrainTest {
    private fun card(key: String, mode: IslandMode = IslandMode.Notification, app: String = key, title: String = key, at: Long = 1L) =
        IslandNotification(key = key, packageName = app, appName = app, title = title, text = "t", mode = mode, timeMillis = at)

    private val song = card("song", IslandMode.Music).copy(mediaIsPlaying = true)
    private val ringing = card("call", IslandMode.IncomingCall)
        .copy(actionIntents = listOf(IslandNotificationAction("Decline", null), IslandNotificationAction("Answer", null)))

    private fun brain(rules: BrainRules = BrainRules(), test: suspend TestScope.(IslandBrain) -> Unit) = runTest {
        val brain = IslandBrain(backgroundScope)
        brain.rules = rules
        test(brain)
    }

    private fun TestScope.pass(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private val IslandBrain.stage get() = scene.value.stage
    private val IslandBrain.key get() = scene.value.card?.key

    @Test
    fun `with auto-hide off nothing ever leaves by itself`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        pass(3_600_000L)
        assertEquals(Stage.Capsule, b.stage)
        b.tap()
        pass(3_600_000L)
        assertEquals("a card the user opened stays open", Stage.Card, b.stage)
        b.close()
        b.show(listOf(song.copy(mediaIsPlaying = false)))
        pass(3_600_000L)
        assertEquals("paused music stays", Stage.Capsule, b.stage)
        b.show(emptyList())
        assertEquals("until its app ends it", Stage.Hidden, b.stage)
    }

    @Test
    fun `a card that opened by itself folds up into the capsule and stays there`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(card("chat")))
        b.open("chat")
        assertEquals(Stage.Card, b.stage)
        assertFalse(b.scene.value.whole)
        pass(IslandBrain.OPEN_MS + 1)
        assertEquals(Stage.Capsule, b.stage)
        pass(3_600_000L)
        assertEquals(Stage.Capsule, b.stage)
    }

    @Test
    fun `with auto-hide on it goes behind the lens and leaves nothing to be seen`() = brain(BrainRules(hideAfterMs = 3_000L)) { b ->
        b.show(listOf(song, card("chat")))
        b.inward(1)
        val last = b.key
        pass(2_990L)
        assertEquals(Stage.Capsule, b.stage)
        pass(20L)
        assertEquals(Stage.Hidden, b.stage)
        assertNull(b.scene.value.card)
        assertTrue("it can still be brought back", b.scene.value.waiting)
        assertTrue(b.outward(1))
        assertEquals(Stage.Capsule, b.stage)
        assertEquals("with what was seen last", last, b.key)
    }

    @Test
    fun `switching auto-hide off stops a timer that is already running`() = brain(BrainRules(hideAfterMs = 3_000L)) { b ->
        b.show(listOf(song))
        pass(2_000L)
        b.rules = BrainRules(autoHide = false)
        pass(60_000L)
        assertEquals(Stage.Capsule, b.stage)
    }

    @Test
    fun `without another app a turn does nothing`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        val before = b.scene.value
        assertFalse(b.turn(1))
        assertFalse(b.turn(-1))
        assertFalse(b.outward(1))
        assertFalse(b.outward(-1))
        assertEquals(before, b.scene.value)
        // Two messages of the same app are one thing, too
        b.show(listOf(card("a1", app = "chat"), card("a2", app = "chat")))
        assertFalse(b.turn(1))
        assertFalse(b.outward(1))
        assertTrue(b.scene.value.others.isEmpty())
    }

    @Test
    fun `turning goes round all apps and back`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat"), card("mail")))
        val seen = List(3) { b.key.also { b.turn(1) } }
        assertEquals(setOf("song", "chat", "mail"), seen.toSet())
        assertEquals("round once", seen[0], b.key)
        b.turn(-1)
        assertEquals(seen[2], b.key)
        assertEquals(2, b.scene.value.others.size)
    }

    @Test
    fun `swiping in goes through all apps before it hides, swiping out goes the same way back`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat"), card("mail")))
        val seen = ArrayList<String?>()
        repeat(3) {
            assertEquals(Stage.Capsule, b.stage)
            seen += b.key
            b.inward(1)
        }
        assertEquals(setOf("song", "chat", "mail"), seen.toSet())
        assertEquals("only after the last one", Stage.Hidden, b.stage)
        assertTrue(b.scene.value.waiting)
        val back = ArrayList<String?>()
        repeat(3) {
            assertTrue(b.outward(-1))
            assertEquals(Stage.Capsule, b.stage)
            back += b.key
        }
        assertEquals(seen.reversed(), back)
        assertFalse("nothing before the first", b.outward(-1))
        assertEquals(seen[0], b.key)
        b.inward(1)
        assertEquals("and in again", seen[1], b.key)
    }

    @Test
    fun `from the other side it begins with the one before`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat"), card("mail")))
        val first = b.key
        b.turn(-1)
        val before = b.key
        b.turn(1)
        assertEquals(first, b.key)
        b.inward(-1)
        assertEquals(before, b.key)
        b.inward(-1)
        assertEquals(Stage.Capsule, b.stage)
        b.inward(-1)
        assertEquals(Stage.Hidden, b.stage)
    }

    @Test
    fun `with one app a swipe in hides at once`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.inward(1)
        assertEquals(Stage.Hidden, b.stage)
        pass(3_600_000L)
        assertEquals(Stage.Hidden, b.stage)
        assertTrue(b.outward(1))
        assertEquals("song", b.key)
        assertFalse(b.outward(1))
    }

    @Test
    fun `an app that ends or has news does not disturb the way back`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat"), card("mail")))
        repeat(3) { b.inward(1) }
        b.show(listOf(song, card("chat")))
        assertEquals(Stage.Hidden, b.stage)
        b.show(listOf(song, card("chat", at = 2L)))
        assertEquals("a new message comes out", "chat", b.key)
        assertTrue(b.outward(1))
        assertEquals("the rest is still behind the lens", "song", b.key)
        assertFalse(b.outward(1))
        b.show(emptyList())
        assertEquals(Stage.Hidden, b.stage)
        assertFalse(b.scene.value.waiting)
        assertFalse(b.outward(1))
    }

    @Test
    fun `swiping out fetches what was put away all at once, too`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        b.hide()
        b.show(listOf(song, card("chat"), card("mail")))
        assertEquals("mail", b.key)
        assertTrue(b.outward(1))
        val second = b.key
        assertTrue(second != "mail")
        assertTrue(b.outward(1))
        assertTrue(b.key != "mail" && b.key != second)
        assertEquals("all three are there again", 2, b.scene.value.others.size)
        assertFalse(b.scene.value.waiting)
    }

    @Test
    fun `hide and reveal`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        b.hide()
        assertEquals(Stage.Hidden, b.stage)
        pass(60_000L)
        assertEquals("what was put away does not come back by itself", Stage.Hidden, b.stage)
        // Progress of a song is no news
        b.show(listOf(song.copy(mediaPositionMs = 5_000L), card("chat")))
        assertEquals(Stage.Hidden, b.stage)
        b.reveal()
        assertEquals(Stage.Capsule, b.stage)
        b.hide()
        b.show(listOf(song, card("chat", at = 2L)))
        assertEquals("a new message does", Stage.Capsule, b.stage)
        assertEquals("chat", b.key)
    }

    @Test
    fun `a ringing call stays through everything`() = brain(BrainRules(hideAfterMs = 1_000L)) { b ->
        b.show(listOf(song, ringing))
        b.open("call")
        pass(120_000L)
        assertEquals(Stage.Card, b.stage)
        b.hide()
        assertEquals("call", b.key)
        assertEquals(Stage.Capsule, b.stage)
        b.show(listOf(song, ringing, card("chat")))
        b.open("chat")
        assertEquals("a message does not push it aside", "call", b.key)
    }

    @Test
    fun `a new message does not take an open card or a half written reply away`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.tap()
        b.show(listOf(song, card("chat")))
        b.open("chat")
        assertEquals("song", b.key)
        b.close()
        b.show(listOf(song, card("chat", at = 2L)))
        assertEquals("chat", b.key)
        b.open("chat")
        b.typing(true)
        b.show(listOf(song, card("chat", at = 2L), card("mail")))
        b.open("mail")
        pass(60_000L)
        assertEquals("chat", b.key)
        assertEquals(Stage.Card, b.stage)
    }

    @Test
    fun `unlock and island never show together`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.tap()
        b.unlock(UnlockScan.State(session = 1, active = true))
        assertEquals(Stage.Unlock, b.stage)
        assertNull(b.scene.value.card)
        b.show(listOf(song, card("chat")))
        b.open("chat")
        assertEquals(Stage.Unlock, b.stage)
        b.unlock(UnlockScan.State(session = 1, active = false))
        assertEquals("the message that came meanwhile opens now", Stage.Card, b.stage)
    }

    @Test
    fun `out of the way and back`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.cover(true)
        assertEquals(Stage.Hidden, b.stage)
        b.reveal()
        b.tap()
        assertEquals(Stage.Hidden, b.stage)
        b.cover(false)
        assertEquals(Stage.Capsule, b.stage)
    }

    @Test
    fun `a finger on the island holds it`() = brain(BrainRules(hideAfterMs = 1_000L)) { b ->
        b.show(listOf(song))
        b.hold(true)
        pass(30_000L)
        assertEquals(Stage.Capsule, b.stage)
        b.hold(false)
        pass(1_010L)
        assertEquals(Stage.Hidden, b.stage)
    }
}
