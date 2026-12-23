/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.ui

import androidx.compose.ui.geometry.Rect
import com.victhorcaius.colorisland.data.OrientationState
import com.victhorcaius.colorisland.data.colorOsStyleOn
import com.victhorcaius.colorisland.data.forOrientation
import com.victhorcaius.colorisland.model.CameraDot
import com.victhorcaius.colorisland.model.CutoutArea
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.PulseWidth
import com.victhorcaius.colorisland.model.SinkPivot
import com.victhorcaius.colorisland.testutil.testSettings
import com.victhorcaius.colorisland.util.ModuleLink
import com.victhorcaius.colorisland.xposed.LinkContract
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Root edition: the ColorOS 16 style and the rules sent to system UI. */
@OptIn(ExperimentalCoroutinesApi::class)
class ColorOsIslandTest : IslandViewModelTestBase() {
    private val hole = CutoutArea(centreXDp = 0.4f, topDp = 15f, widthDp = 24f, heightDp = 24f)
    private val portrait = OrientationState(screenWidthDp = 411f, portraitCutout = hole)
    private val room = PulseWidth.MaxWidth(leftDp = 145f, rightDp = 161f)

    private fun settle(ms: Long) {
        testDispatcher.scheduler.advanceTimeBy(ms)
        testDispatcher.scheduler.runCurrent()
    }

    // ---- even width

    @Test
    fun bothSidesWidenAlike() {
        val uneven = PulseWidth.fitSplit(112f, 30f, messageDp = 90f, titleDp = 10f, max = room)
        assertTrue(uneven.centreShiftDp < 0f)
        val even = PulseWidth.fitSplit(112f, 30f, messageDp = 90f, titleDp = 10f, max = room, even = true)
        assertEquals(0f, even.centreShiftDp, 0.001f)
        // the longer side decides, the title gains the room of the longer one
        assertTrue(even.widthDp > uneven.widthDp)
        assertTrue(even.titleMaxDp > 10f)

        val song = PulseWidth.fitPerSide(112f, 30f, titleDp = 20f, valueDp = 100f, max = room, even = true)
        assertEquals(0f, song.centreShiftDp, 0.001f)
    }

    @Test
    fun evenWidthStopsAtTheTighterSide() {
        val even = PulseWidth.fitSplit(112f, 30f, messageDp = 900f, titleDp = 900f, max = room, even = true)
        assertEquals(2f * 145f, even.widthDp, 0.001f)
        assertEquals(0f, even.centreShiftDp, 0.001f)
        // and never below the settled pill
        assertEquals(112f, PulseWidth.fitSplit(112f, 30f, 0f, 0f, room, even = true).widthDp, 0.001f)
    }

    // ---- placement

    @Test
    fun thePillKeepsItsPlaceWithAndWithoutCards() {
        val s = testSettings { copy(xOffset = 9f, yOffset = 20f, hideWhenIdle = true, autoHidePill = true, colorOsDotExtraDp = 0f) }
        for (content in listOf(true, false)) {
            val now = s.forOrientation(portrait, hasContent = content)
            assertEquals(0f, now.xOffset, 0f)
            assertEquals("the window starts no lower than the hole", 15f, now.yOffset, 0f)
            assertFalse(now.idleCutout)
            assertFalse(now.autoHidePill)
        }
        // the dot may be wider than the hole, the window has to reach its top
        assertEquals(12f, s.copy(colorOsDotExtraDp = 6f).forOrientation(portrait).yOffset, 0f)
        assertEquals(9f, s.copy(colorOsIsland = false).forOrientation(portrait, hasContent = true).xOffset, 0f)
    }

    @Test
    fun styleIsForThePortraitPill() {
        assertTrue(testSettings().colorOsStyleOn(isLandscape = false))
        assertFalse(testSettings().colorOsStyleOn(isLandscape = true))
        assertFalse(testSettings { copy(enableNotchMode = true) }.colorOsStyleOn(isLandscape = false))
        assertFalse(testSettings { copy(colorOsIsland = false) }.colorOsStyleOn(isLandscape = false))
    }

    // ---- the dot

    @Test
    fun theDotIsExactlyTheHole() {
        assertEquals(hole, CameraDot.circle(hole, 0f))
        val wider = CameraDot.circle(hole, 4f)
        assertEquals(28f, wider.widthDp, 0f)
        assertEquals(13f, wider.topDp, 0f)
        // a box that reaches up to the screen edge: the lens is at its lower end
        val box = CutoutArea(0f, 0f, 24f, 40f)
        assertEquals(CutoutArea(0f, 16f, 24f, 24f), CameraDot.circle(box, 0f))
    }

    @Test
    fun onlySwipesTowardTheCameraHide() {
        val half = 15f
        assertTrue(CameraDot.swipesIntoCamera(-60f, half, toRight = true))
        assertTrue(CameraDot.swipesIntoCamera(60f, half, toRight = false))
        assertFalse(CameraDot.swipesIntoCamera(-60f, half, toRight = false))
        assertFalse(CameraDot.swipesIntoCamera(60f, half, toRight = true))
        assertFalse(CameraDot.swipesIntoCamera(3f, half, toRight = true))
    }

    // ---- put away and brought back

    @Test
    fun aSwipeIntoTheCameraKeepsTheEventsBehindIt() = runTest {
        val (viewModel, repo) = newViewModel(testSettings { copy(enabled = true) })
        repo.postNotification(chat("a"))
        repo.postNotification(music(playing = true))
        testDispatcher.scheduler.runCurrent()
        assertNull(viewModel.dotCard.value)

        assertTrue(viewModel.hideToDot())
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.visibleNotifications.value.isEmpty())
        assertNull("the running pulse is over", viewModel.collapsedPulse.value.pulsing)
        assertNotNull(viewModel.dotCard.value)
        assertEquals(2, repo.notifications.value.size)
        assertFalse("nothing left to hide", viewModel.hideToDot())

        // playing media stays away for as long as it is not swiped out
        settle(60_000L)
        assertTrue(viewModel.visibleNotifications.value.isEmpty())

        viewModel.bringBackFromDot()
        testDispatcher.scheduler.runCurrent()
        assertEquals(2, viewModel.visibleNotifications.value.size)
        assertNull(viewModel.dotCard.value)
        assertNotNull("it says again what it is about", viewModel.collapsedPulse.value.pulsing)
    }

    @Test
    fun aNewEventComesOutAloneAndGoesBack() = runTest {
        val (viewModel, repo) = newViewModel(testSettings { copy(enabled = true) })
        repo.postNotification(music(playing = true))
        testDispatcher.scheduler.runCurrent()
        viewModel.hideToDot()
        testDispatcher.scheduler.runCurrent()

        repo.postNotification(chat("b", "new"))
        testDispatcher.scheduler.runCurrent()
        assertEquals(listOf("b"), viewModel.visibleNotifications.value.map { it.key })

        settle(20_000L)
        assertTrue(viewModel.visibleNotifications.value.isEmpty())
        assertEquals("the song leads the dot", IslandMode.Music, viewModel.dotCard.value?.mode)
    }

    @Test
    fun aRingingCallIsNeverHidden() = runTest {
        val (viewModel, repo) = newViewModel(testSettings { copy(enabled = true) })
        repo.postNotification(call(ringing = true))
        testDispatcher.scheduler.runCurrent()
        assertFalse(viewModel.hideToDot())
        assertEquals(1, viewModel.visibleNotifications.value.size)
    }

    @Test
    fun anEventThatIsGoneLeavesNoDot() = runTest {
        val (viewModel, repo) = newViewModel(testSettings { copy(enabled = true) })
        repo.postNotification(chat("a"))
        settle(20_000L)
        assertNotNull(viewModel.dotCard.value)
        repo.removeNotification("a")
        testDispatcher.scheduler.runCurrent()
        assertNull(viewModel.dotCard.value)
        assertFalse(viewModel.hasIdleStoredCards.value)
    }

    // ---- what system UI is told

    @Test
    fun coverFollowsTheSinkingPill() {
        val bounds = Rect(100f, 10f, 300f, 60f)
        val pivot = SinkPivot(0f, 0f, endScaleX = 0.2f, endScaleY = 0.5f)
        assertEquals(100f, islandCover(bounds, pivot, 1f)!!.leftPx, 0.01f)
        val half = islandCover(bounds, pivot, 0.5f)!!
        assertEquals(200f - 60f, half.leftPx, 0.01f)
        assertEquals(200f + 60f, half.rightPx, 0.01f)
        assertNull(islandCover(bounds, pivot, 0f))
        assertNull(islandCover(null, pivot, 1f))
    }

    @Test
    fun popupsAreOnlyBlockedWhileTheIslandShowsThem() {
        val on = testSettings { copy(enabled = true, disabledNotificationPackages = setOf("com.bank")) }
        val block = LinkContract.RULE_BLOCK_POPUPS
        val rules = ModuleLink.rulesFor(on, onScreen = true, listening = true)
        assertTrue(rules.flags and block != 0)
        assertEquals(setOf("com.bank"), rules.popping)
        assertEquals(0, ModuleLink.rulesFor(on, onScreen = false, listening = true).flags and block)
        assertEquals(0, ModuleLink.rulesFor(on, onScreen = true, listening = false).flags and block)
        assertEquals(0, ModuleLink.rulesFor(on.copy(notificationsEnabled = false), true, true).flags and block)
        assertEquals(0, ModuleLink.rulesFor(on.copy(disabledEvents = setOf("notification")), true, true).flags and block)
        // kept running whatever is on screen, and let go the moment the app's own switch is off
        val keep = LinkContract.RULE_KEEP_ALIVE
        assertTrue(ModuleLink.rulesFor(on, onScreen = false, listening = false).flags and keep != 0)
        assertEquals(0, ModuleLink.rulesFor(on.copy(enabled = false), true, true).flags)
    }
}
