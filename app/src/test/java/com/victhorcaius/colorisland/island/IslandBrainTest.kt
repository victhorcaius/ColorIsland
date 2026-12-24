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
import com.victhorcaius.colorisland.model.MiddleKind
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
        val brain = IslandBrain(backgroundScope) { testScheduler.currentTime }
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
        assertEquals(Swiped.ToAnother, b.swipe(-1))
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
        // What is new stands on the left
        b.show(listOf(card("mail"), card("chat"), song, card("sms")))
        assertEquals(first, b.key)
        b.swipe(-1)
        assertEquals("sms", b.key)
        b.swipe(1)
        assertEquals(first, b.key)
        // One of them ends
        b.show(listOf(song, card("sms"), card("mail"), card("chat")).filter { it.key != second })
        assertEquals(first, b.key)
        assertEquals("sms", b.row.first())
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
        assertEquals("with music in the middle", "song", b.key)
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

    private val timer = card("timer", IslandMode.Timer)
    private val watch = card("watch", IslandMode.Stopwatch)
    private val IslandBrain.row get() = scene.value.let { listOf(it.leftBubble?.key, it.card?.key, it.rightBubble?.key) }

    @Test
    fun `music keeps the middle, the second goes to the right, what comes after it to the left`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        assertEquals(listOf(null, "song", null), b.row)
        b.show(listOf(song, timer))
        assertEquals(listOf(null, "song", "timer"), b.row)
        b.show(listOf(song, timer, watch))
        assertEquals(listOf("watch", "song", "timer"), b.row)
        b.show(listOf(song, timer, watch, card("chat")))
        assertEquals("the newest is seen, the one before it waits", listOf("chat", "song", "timer"), b.row)
        assertEquals(3, b.scene.value.others.size)
        b.show(listOf(song, timer, watch))
        assertEquals("who waited is back", listOf("watch", "song", "timer"), b.row)
    }

    @Test
    fun `what matters more takes the middle, and of two bubbles news takes the less important one`() = brain(BrainRules(autoHide = false)) { b ->
        val chat = card("chat")
        val torch = card("torch", IslandMode.Flashlight)
        b.show(listOf(chat))
        b.show(listOf(chat, timer))
        assertEquals("a timer before a message", listOf(null, "timer", "chat"), b.row)
        b.show(listOf(chat, timer, song))
        assertEquals("music before the timer", "song", b.key)
        assertEquals(setOf("chat", "timer"), listOfNotNull(b.row.first(), b.row.last()).toSet())
        b.show(listOf(chat, timer, song, torch))
        assertEquals("the timer keeps its bubble", setOf("torch", "timer"), listOfNotNull(b.row.first(), b.row.last()).toSet())
        assertEquals("song", b.key)
        // The music ends: not the neighbour follows but what matters most
        b.show(listOf(chat, timer, torch))
        assertEquals("timer", b.key)
        b.show(listOf(chat, torch))
        b.show(listOf(chat, torch, song))
        assertEquals("song", b.key)
    }

    @Test
    fun `whom the user brings to the middle stays there`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.show(listOf(song, timer))
        b.choose("timer")
        assertEquals(listOf(null, "timer", "song"), b.row)
        b.show(listOf(song, timer, watch))
        b.show(listOf(song.copy(mediaIsPlaying = false), timer, watch))
        b.show(listOf(song, timer, watch))
        assertEquals("even when the music starts anew", "timer", b.key)
        assertTrue(b.row.all { it != null })
        b.show(listOf(song, watch))
        assertEquals("once it ends music is back in the middle", "song", b.key)
    }

    @Test
    fun `the user decides about the order`() = brain(BrainRules(autoHide = false)) { b ->
        val chat = card("chat")
        b.show(listOf(song))
        b.show(listOf(song, timer))
        b.show(listOf(song, timer, chat))
        assertEquals("song", b.key)
        b.rules = BrainRules(autoHide = false, middle = listOf(MiddleKind.Message, MiddleKind.Clock))
        assertEquals("shown at once", "chat", b.key)
        b.show(listOf(song, timer))
        assertEquals("timer", b.key)
        b.rules = BrainRules(autoHide = false, middle = emptyList())
        assertEquals("all alike: nobody has to go", "timer", b.key)
    }

    @Test
    fun `a tapped bubble changes places with the middle, the other one stays`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.show(listOf(song, timer))
        b.show(listOf(song, timer, watch))
        b.choose("watch")
        assertEquals(listOf("song", "watch", "timer"), b.row)
        b.choose("timer")
        assertEquals(listOf("song", "timer", "watch"), b.row)
        b.show(listOf(song, watch))
        assertEquals("song", b.key)
        b.show(listOf(watch))
        assertEquals(listOf(null, "watch", null), b.row)
    }

    @Test
    fun `swiping brings every one of them to the middle, with its neighbours beside it`() = brain(BrainRules(autoHide = false)) { b ->
        val all = listOf(song, timer, watch, card("chat"), card("mail"))
        for (n in 1..all.size) b.show(all.take(n))
        assertEquals(listOf("mail", "song", "timer"), b.row)
        val seen = arrayListOf(b.key)
        var before = b.row
        while (b.swipe(-1) == Swiped.ToAnother) {
            assertEquals("the one from the left is in the middle, who was there is on the right", before.take(2), b.row.drop(1))
            seen += b.key
            before = b.row
        }
        assertEquals("nobody is left on that side, and one swipe more has put all away", null, before.first())
        assertEquals(Swiped.Back, b.swipe(1))
        assertTrue("three are to be seen again", b.row.all { it != null })
        assertEquals(before[1], b.key)
        while (b.swipe(1) == Swiped.ToAnother) seen += b.key
        b.reveal()
        // The one that has gone round to the other side stands there in the bubble
        b.swipe(1)
        seen += b.key
        assertEquals(all.mapTo(HashSet<String?>()) { it.key }, seen.toSet())
    }

    @Test
    fun `an open island goes on with whoever had no room`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, timer, watch, card("chat"), card("mail")))
        b.turnTo("chat")
        assertEquals("only an open one", "song", b.key)
        b.tap()
        val others = b.scene.value.others.map { it.key }
        b.turnTo(others[2])
        assertEquals(Stage.Card, b.stage)
        assertEquals(others[2], b.key)
        assertEquals("those after it follow", others[3], b.scene.value.others.first().key)
        assertEquals(4, b.scene.value.others.size)
    }

    @Test
    fun `a single bubble is on the right and always shows somebody`() = brain(BrainRules(autoHide = false, bubbles = 1)) { b ->
        b.show(listOf(song))
        b.show(listOf(song, timer))
        assertEquals(listOf(null, "song", "timer"), b.row)
        b.show(listOf(song, timer, watch))
        assertEquals("news is seen", listOf(null, "song", "watch"), b.row)
        val seen = arrayListOf(b.key)
        while (b.swipe(1) == Swiped.ToAnother) {
            seen += b.key
            assertEquals(null, b.row.first())
            assertTrue("even at the end of the strip", b.row.last() != null)
        }
        b.reveal()
        while (b.swipe(-1) == Swiped.ToAnother) seen += b.key
        assertEquals(setOf<String?>("song", "timer", "watch"), seen.toSet())
        b.reveal()
        val beside = b.row.last()!!
        val middle = b.key
        b.choose(beside)
        assertEquals(listOf(null, beside, middle), b.row)
    }

    @Test
    fun `whoever leads the strip gets a neighbour on both sides`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, timer, watch))
        assertEquals(listOf("watch", "song", "timer"), b.row)
        b.swipe(1)
        assertEquals("a swipe rearranges nothing", listOf("song", "timer", null), b.row)
        b.show(listOf(song.copy(mediaPositionMs = 5_000L), timer, watch))
        assertEquals("nor does an update", listOf("song", "timer", null), b.row)
        b.show(listOf(song, timer, watch, card("chat")))
        assertTrue(b.row.all { it != null })
        assertEquals("timer", b.key)
        // The app of the middle one is opened and takes it away
        b.leave("timer")
        assertEquals("song", b.key)
        b.show(listOf(song, watch, card("chat")))
        pass(IslandBrain.OPENED_MS + 1)
        assertEquals("song", b.key)
        assertTrue(b.row.all { it != null })
    }

    @Test
    fun `a message that opens by itself goes to its bubble afterwards`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.show(listOf(song, timer))
        val chat = card("chat")
        b.show(listOf(song, timer, chat))
        b.open("chat")
        assertEquals(Stage.Card, b.stage)
        assertEquals("chat", b.key)
        assertEquals("the middle stays at the lens meanwhile", "song", b.scene.value.others.first().key)
        pass(IslandBrain.OPEN_MS + 1)
        assertEquals(listOf("chat", "song", "timer"), b.row)
        // Taken up by the user it keeps the middle
        b.show(listOf(song, timer, card("chat", at = 2L)))
        b.open("chat")
        b.engage()
        b.close()
        assertEquals("chat", b.key)
        assertTrue(b.row.all { it != null })
    }

    @Test
    fun `one message after the other from the same app opens a short card`() = brain(BrainRules(autoHide = false)) { b ->
        fun chat(n: Long) = card("chat", at = n)
        fun send(n: Long) { b.show(listOf(song, chat(n))); b.open("chat") }
        b.show(listOf(song))
        send(1)
        assertFalse(b.scene.value.brief)
        pass(IslandBrain.OPEN_MS + 1)
        send(2)
        assertEquals(Stage.Card, b.stage)
        assertTrue(b.scene.value.brief)
        pass(IslandBrain.BRIEF_MS + 1)
        assertEquals("and for a shorter time", Stage.Capsule, b.stage)
        assertFalse(b.scene.value.brief)
        send(3)
        b.engage()
        assertFalse("pulled down it shows all", b.scene.value.brief)
        assertTrue(b.scene.value.whole)
        b.close()
        b.show(listOf(song, chat(3), card("mail")))
        b.open("mail")
        assertFalse("another app is another matter", b.scene.value.brief)
        pass(IslandBrain.AGAIN_MS)
        send(4)
        assertFalse("after a pause it begins anew", b.scene.value.brief)
    }

    @Test
    fun `a ringing call takes the middle, and without bubbles all news does`() {
        brain(BrainRules(autoHide = false)) { b ->
            b.show(listOf(song))
            b.show(listOf(song, timer))
            b.show(listOf(song, timer, ringing))
            assertEquals("call", b.key)
        }
        brain(BrainRules(autoHide = false, bubbles = 0)) { b ->
            b.show(listOf(song))
            b.show(listOf(song, timer))
            b.show(listOf(song, timer, watch))
            assertEquals(listOf(null, "watch", null), b.row)
        }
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
        assertEquals("beside the music", listOf(null, "song", "chat"), b.row)
        b.open("chat")
        assertEquals("chat", b.key)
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

    @Test
    fun `the words of a song stay until the user puts the island away`() = runTest {
        val brain = IslandBrain(backgroundScope) { testScheduler.currentTime }
        brain.rules = BrainRules(autoHide = true, hideAfterMs = 5_000L)
        brain.show(listOf(song, card("a")))
        assertEquals("song", brain.scene.value.song?.key)
        brain.choose("a")
        assertEquals("also when it is in a bubble", "song", brain.scene.value.song?.key)
        advanceTimeBy(6_000)
        assertEquals("away by itself", Stage.Hidden, brain.scene.value.stage)
        assertEquals("song", brain.scene.value.song?.key)
        brain.reveal()
        brain.hide()
        assertEquals("sent away", null, brain.scene.value.song)
        brain.show(listOf(song, card("a"), card("b")))
        assertEquals("another message does not bring them back", null, brain.scene.value.song)
        brain.reveal()
        assertEquals("song", brain.scene.value.song?.key)
        brain.cover(true)
        assertEquals(null, brain.scene.value.song)
        brain.cover(false)
        assertEquals("song", brain.scene.value.song?.key)
        brain.hide()
        brain.show(listOf(song.copy(mediaIsPlaying = false)))
        brain.show(listOf(song))
        assertEquals("it plays again", "song", brain.scene.value.song?.key)
    }

    /** An exception in here would leave the phone without an island until it is started again. */
    @Test
    fun `whatever happens in whatever order, it goes on`() {
        val modes = listOf(
            IslandMode.Music, IslandMode.Timer, IslandMode.Notification, IslandMode.Notification, IslandMode.Flashlight, IslandMode.Battery,
            IslandMode.Navigation, IslandMode.IncomingCall
        )
        for (seed in 1..600) brain(BrainRules(autoHide = seed % 2 == 0, bubbles = seed % 3, dot = seed % 5 == 0)) { b ->
            val dice = java.util.Random(seed.toLong())
            var list = emptyList<IslandNotification>()
            val done = ArrayList<String>()
            try {
                repeat(120) { n ->
                    val some = list.randomOrNull(kotlin.random.Random(dice.nextInt()))?.key ?: "none"
                    when (val what = dice.nextInt(20)) {
                        in 0..4 -> {
                            val k = dice.nextInt(12)
                            val new = card("c$k", modes[k % modes.size], app = "app${k % 7}", at = n.toLong()).let {
                                if (it.mode == IslandMode.IncomingCall && dice.nextBoolean()) it.copy(actionIntents = ringing.actionIntents) else it
                            }
                            done += "post $new"
                            list = IslandBrain.order(list.filterNot { it.key == new.key } + new)
                            b.show(list)
                            if (dice.nextBoolean()) b.open(new.key)
                        }
                        5, 6 -> { done += "end $some"; list = list.filterNot { it.key == some }; b.show(list) }
                        7 -> { done += "end all"; list = emptyList(); b.show(list) }
                        8, 9 -> { done += "swipe"; b.swipe(if (dice.nextBoolean()) 1 else -1) }
                        10 -> { done += "tap"; b.tap() }
                        11 -> { done += "choose $some"; b.choose(some) }
                        12 -> { done += "turnTo $some"; b.turnTo(some) }
                        13 -> { done += "cover"; b.cover(dice.nextBoolean()) }
                        14 -> { done += "leave $some"; b.leave(some) }
                        15 -> { done += "hide"; b.hide() }
                        16 -> { done += "close"; b.close() }
                        17 -> { done += "pass"; pass(dice.nextInt(9_000).toLong()) }
                        18 -> {
                            done += "rules"
                            b.rules = b.rules.copy(bubbles = dice.nextInt(3), middle = MiddleKind.entries.shuffled(dice).take(dice.nextInt(6)))
                        }
                        else -> { done += "other $what"; if (dice.nextBoolean()) b.engage() else b.stepAside() }
                    }
                    // Uncovered, with something to show and not put away there is always something to see
                    val scene = b.scene.value
                    if (scene.stage == Stage.Capsule) assertTrue(list.any { it.key == scene.card?.key })
                }
                b.cover(false)
                pass(5_000L)
                b.show(emptyList())
                b.show(listOf(song))
                assertEquals("and shows what comes next", "song", b.key ?: b.scene.value.behind.firstOrNull()?.key)
            } catch (e: Throwable) {
                throw AssertionError("seed $seed after ${done.takeLast(8)}", e)
            }
        }
    }

    // ---- the plain island that is always there

    private val always = BrainRules(autoHide = false, always = true)

    @Test
    fun `without an event the plain island is there and comes back after each one`() = brain(always) { b ->
        assertEquals(Stage.Plain, b.stage)
        pass(3_600_000L)
        assertEquals("nothing takes it away", Stage.Plain, b.stage)
        b.tap()
        assertEquals("there is nothing to open", Stage.Plain, b.stage)
        b.show(listOf(card("chat")))
        assertEquals(Stage.Capsule, b.stage)
        b.show(emptyList())
        assertEquals(Stage.Plain, b.stage)
        b.cover(true)
        assertEquals("a film fills the screen", Stage.Hidden, b.stage)
        assertFalse(b.scene.value.waiting)
        b.cover(false)
        assertEquals(Stage.Plain, b.stage)
    }

    @Test
    fun `a swipe puts the plain island away and another one brings it back`() = brain(always) { b ->
        assertEquals(Swiped.Away, b.swipe(1))
        assertEquals(Stage.Hidden, b.stage)
        assertTrue("the lens takes a touch", b.scene.value.waiting)
        assertEquals(Swiped.Back, b.swipe(1))
        assertEquals(Stage.Plain, b.stage)
        b.hide()
        b.tap()
        assertEquals("a tap does as well", Stage.Plain, b.stage)
        b.hide()
        b.show(listOf(card("chat")))
        b.show(emptyList())
        assertEquals("news brings it back for good", Stage.Plain, b.stage)
    }

    @Test
    fun `whoever puts the island away has nothing at the lens until there is news`() = brain(always) { b ->
        b.show(listOf(card("mail")))
        assertEquals(Swiped.Away, b.swipe(1))
        assertEquals(Stage.Hidden, b.stage)
        assertEquals("mail", b.scene.value.behind.single().key)
        assertEquals(Swiped.Back, b.swipe(1))
        assertEquals("mail", b.key)
        b.swipe(1)
        b.show(emptyList())
        assertEquals("the event has ended, the island stays away", Stage.Hidden, b.stage)
        assertEquals(Swiped.Back, b.swipe(1))
        assertEquals(Stage.Plain, b.stage)
    }

    @Test
    fun `with auto-hide there is no plain island`() = brain(BrainRules(hideAfterMs = 3_000L, always = true)) { b ->
        assertEquals(Stage.Hidden, b.stage)
        assertFalse(b.scene.value.waiting)
        b.show(listOf(song))
        pass(3_100L)
        assertEquals(Stage.Hidden, b.stage)
        assertTrue(b.scene.value.waiting)
        b.show(emptyList())
        assertEquals(Stage.Hidden, b.stage)
        b.rules = always
        assertEquals("switched off, it is there at once", Stage.Plain, b.stage)
    }

    @Test
    fun `on its side there is no plain island`() = brain(always.copy(dot = true)) { b ->
        assertEquals(Stage.Hidden, b.stage)
        assertFalse(b.scene.value.waiting)
        b.show(listOf(song))
        b.hide()
        assertEquals(Stage.Dot, b.stage)
    }

    private fun shelf(news: Int, count: Int = news) = card("shelf", IslandMode.Shelf).copy(category = "shelf $news", progress = count)

    @Test
    fun `while something is dragged the shelf is open for it, and then all is as before`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song, card("chat")))
        b.tap()
        assertEquals("song", b.key)
        b.offer("shelf")
        b.show(listOf(song, card("chat"), shelf(0)))
        assertEquals(Stage.Card to "shelf", b.stage to b.key)
        assertEquals("the others stay at the lens", "song", b.scene.value.others.first().key)
        pass(3_600_000L)
        assertEquals("for as long as it takes", "shelf", b.key)
        b.offer(null)
        b.show(listOf(song, card("chat")))
        assertEquals("the card the user had open", Stage.Card to "song", b.stage to b.key)
    }

    @Test
    fun `what was let go there is shown for a moment and does not take the middle from the music`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.offer("shelf")
        b.show(listOf(song, shelf(0)))
        b.offer(null, taken = true)
        b.show(listOf(song, shelf(1)))
        assertEquals(Stage.Card to "shelf", b.stage to b.key)
        pass(IslandBrain.TAKEN_MS + 1)
        assertEquals(Stage.Capsule to "song", b.stage to b.key)
        assertEquals("it waits in a bubble", "shelf", b.scene.value.rightBubble?.key)
    }

    @Test
    fun `the shelf comes out for a drag even where the island is out of the way`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(song))
        b.cover(true)
        b.offer("shelf")
        b.show(listOf(song, shelf(0)))
        assertEquals(Stage.Card to "shelf", b.stage to b.key)
        b.offer(null, taken = true)
        assertEquals("and is gone again with it", Stage.Hidden, b.stage)
        b.cover(false)
        assertEquals(Stage.Capsule, b.stage)
    }

    @Test
    fun `put away, the shelf comes back with whatever is added`() = brain(BrainRules(autoHide = false)) { b ->
        b.show(listOf(shelf(1)))
        b.hide()
        b.show(listOf(shelf(1, count = 0)))
        assertEquals("not when something was taken off", Stage.Hidden, b.stage)
        b.show(listOf(shelf(2)))
        assertEquals(Stage.Capsule to "shelf", b.stage to b.key)
    }
}
