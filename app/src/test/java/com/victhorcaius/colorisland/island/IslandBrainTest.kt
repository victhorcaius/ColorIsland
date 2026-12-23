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
        b.swipe(1)
        val last = b.key
        pass(2_990L)
        assertEquals(Stage.Capsule, b.stage)
        pass(20L)
        assertEquals(Stage.Hidden, b.stage)
        assertNull(b.scene.value.card)
        assertTrue("it can still be brought back", b.scene.value.waiting)
        assertEquals("what a tap will open is known", last, b.scene.value.behind.first().key)
        assertEquals(2, b.scene.value.behind.size)
        assertEquals(Swiped.Back, b.swipe(1))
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
    fun `a swipe leads to the next one and back to the very same one`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat"), card("mail")))
        val strip = arrayListOf(b.key)
        assertEquals(Swiped.ToAnother, b.swipe(1)); strip += b.key
        assertEquals(Swiped.ToAnother, b.swipe(1)); strip += b.key
        assertEquals(setOf("song", "chat", "mail"), strip.toSet())
        assertEquals(1, b.scene.value.turn)
        assertEquals(Swiped.ToAnother, b.swipe(-1))
        assertEquals(strip[1], b.key)
        assertEquals(Swiped.ToAnother, b.swipe(-1))
        assertEquals(strip[0], b.key)
        assertEquals(-1, b.scene.value.turn)
        assertEquals("both others are still there", 2, b.scene.value.others.size)
    }

    @Test
    fun `past the end of either side it hides and a swipe brings the same one back`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        val first = b.key
        assertEquals(Swiped.Away, b.swipe(-1))
        assertEquals(Stage.Hidden, b.stage)
        assertTrue(b.scene.value.waiting)
        assertEquals(Swiped.Back, b.swipe(1))
        assertEquals(first, b.key)
        b.swipe(1)
        val last = b.key
        assertTrue(last != first)
        assertEquals(Swiped.Away, b.swipe(1))
        assertEquals(Swiped.Back, b.swipe(-1))
        assertEquals("the one that was there", last, b.key)
        assertEquals(Swiped.ToAnother, b.swipe(-1))
        assertEquals(first, b.key)
    }

    @Test
    fun `alone it hides with a swipe to either side`() = brain(BrainRules(autoHide = false)) { b ->
        // Two messages of the same app are one thing, too
        b.show(listOf(card("a1", app = "chat"), card("a2", app = "chat")))
        assertTrue(b.scene.value.others.isEmpty())
        for (way in listOf(1, -1)) {
            assertEquals(Swiped.Away, b.swipe(way))
            pass(3_600_000L)
            assertEquals(Stage.Hidden, b.stage)
            assertEquals(Swiped.Back, b.swipe(way))
            assertEquals(Stage.Capsule, b.stage)
        }
    }

    @Test
    fun `nobody changes places while events are updated`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat"), card("mail")))
        val first = b.key
        b.swipe(1)
        val second = b.key
        // The list comes in another order, the song has moved on
        b.show(listOf(card("mail"), card("chat"), song.copy(mediaPositionMs = 9_000L)))
        assertEquals(second, b.key)
        b.swipe(-1)
        assertEquals(first, b.key)
        // What is new stands in front
        b.show(listOf(card("mail"), card("chat"), song, card("sms")))
        assertEquals("sms", b.key)
        b.swipe(1)
        assertEquals(first, b.key)
        // One in the middle ends
        b.show(listOf(song, card("sms"), card("mail"), card("chat")).filter { it.key != second })
        b.swipe(1)
        assertTrue(b.key != second && b.key != first && b.key != "sms")
    }

    @Test
    fun `an open card follows the same rule`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        b.tap()
        val first = b.key
        b.swipe(1)
        assertEquals(Stage.Card, b.stage)
        b.swipe(-1)
        assertEquals(first, b.key)
        b.typing(true)
        assertEquals("a half written reply stays", Swiped.Nowhere, b.swipe(1))
        b.typing(false)
        assertEquals(Swiped.Away, b.swipe(-1))
        assertEquals(Stage.Hidden, b.stage)
        b.tap()
        assertEquals("a tap opens at once", Stage.Card, b.stage)
        assertTrue(b.scene.value.whole)
        assertEquals(first, b.key)
    }

    @Test
    fun `a new message comes out alone, a swipe back brings all`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        b.hide()
        b.show(listOf(song, card("chat"), card("mail")))
        assertEquals("mail", b.key)
        assertTrue(b.scene.value.others.isEmpty())
        assertEquals(Swiped.Away, b.swipe(1))
        assertEquals(Swiped.Back, b.swipe(1))
        assertEquals("mail", b.key)
        assertEquals(2, b.scene.value.others.size)
    }

    @Test
    fun `an app opened from its card takes the card along in one movement`() = brain(BrainRules(autoHide = false)) { b ->
        val stages = ArrayList<Stage>()
        b.show(listOf(card("chat")))
        b.tap()
        b.leave("chat")
        stages += b.stage
        // The app takes its message away a little later
        b.show(emptyList())
        stages += b.stage
        pass(IslandBrain.OPENED_MS + 1)
        stages += b.stage
        assertEquals("straight behind the lens, no capsule in between", setOf(Stage.Hidden), stages.toSet())
        assertFalse(b.scene.value.waiting)
    }

    @Test
    fun `the next event follows an opened one, and what its app leaves there comes back`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        while (b.key != "song") b.swipe(1).also { if (it == Swiped.Away) b.reveal() }
        b.tap()
        b.leave("song")
        assertEquals(Stage.Capsule, b.stage)
        assertEquals("chat", b.key)
        assertTrue(b.scene.value.others.isEmpty())
        pass(IslandBrain.OPENED_MS + 1)
        assertEquals("nobody took the song away", 1, b.scene.value.others.size)
        assertEquals("chat", b.key)
    }

    @Test
    fun `on its side a dot is left of what was put away`() = brain(BrainRules(autoHide = false, dot = true)) { b ->
        b.show(listOf(song, card("chat")))
        val first = b.key
        b.hide()
        assertEquals(Stage.Dot, b.stage)
        assertEquals("with the picture of what was there", first, b.scene.value.behind.first().key)
        assertEquals(Swiped.Back, b.swipe(1))
        assertEquals(Stage.Capsule, b.stage)
        b.hide()
        b.tap()
        assertEquals(Stage.Card, b.stage)
        b.close()
        b.cover(true)
        assertEquals("gone with the status bar", Stage.Hidden, b.stage)
        b.cover(false)
        b.hide()
        b.rules = BrainRules(autoHide = false)
        assertEquals("upright again there is a lens to go behind", Stage.Hidden, b.stage)
        assertTrue(b.scene.value.waiting)
    }

    @Test
    fun `it steps aside for a sheet of the system and comes back`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        b.tap()
        val open = b.key
        b.stepAside()
        assertEquals("in one movement", Stage.Hidden, b.stage)
        assertFalse(b.scene.value.waiting)
        assertEquals(Swiped.Nowhere, b.swipe(1))
        pass(IslandBrain.ASIDE_MS + 1)
        assertEquals(Stage.Capsule, b.stage)
        assertEquals(open, b.key)
    }

    @Test
    fun `the bubble holds what was shown before, and the two change places`() = brain(BrainRules(autoHide = false)) { b ->
        fun bubble() = b.scene.value.others.firstOrNull()?.key
        b.show(listOf(song))
        assertNull(bubble())
        b.show(listOf(song, card("timer", IslandMode.Timer)))
        assertEquals("the new one takes the place", "timer", b.key)
        assertEquals("song", bubble())
        b.choose("song")
        assertEquals("song", b.key)
        assertEquals("timer", bubble())
        b.show(listOf(song, card("timer", IslandMode.Timer), card("watch", IslandMode.Stopwatch)))
        assertEquals("watch", b.key)
        assertEquals("a third one waits", "song", bubble())
        b.show(listOf(song, card("timer", IslandMode.Timer)))
        assertEquals("what stood beside moves up", "song", b.key)
        assertEquals("timer", bubble())
        b.show(listOf(song))
        assertNull(bubble())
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
        assertEquals(Swiped.Nowhere, b.swipe(1))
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
