/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.model

import androidx.compose.ui.graphics.Color
import com.victhorcaius.colorisland.data.ColorIslandSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryDischargeTest {
    private val hour = 3_600_000L

}

class DeviceStatesTest {
    private fun mode(kind: ModeKind, name: String = DndModes.defaultName(kind), filter: Int = 0) =
        ModeStatus(true, kind, name, fromRule = true, filter = filter)

    @Test
    fun airplaneSaysOnAndOff() {
        val on = DeviceStates.airplane(true)
        val off = DeviceStates.airplane(false)
        assertEquals(IslandEvent.AIRPLANE_MODE, on.event)
        assertEquals("On", on.text)
        assertEquals("Off", off.text)
        assertFalse(DeviceStates.isOff(on.category))
        assertTrue(DeviceStates.isOff(off.category))
    }

    @Test
    fun eachRingerModeHasItsOwnEvent() {
        assertEquals(IslandEvent.RING, DeviceStates.ringer(DeviceStates.RINGER_MODE_NORMAL)?.event)
        assertEquals(IslandEvent.VIBRATE, DeviceStates.ringer(DeviceStates.RINGER_MODE_VIBRATE)?.event)
        assertEquals(IslandEvent.SILENT, DeviceStates.ringer(DeviceStates.RINGER_MODE_SILENT)?.event)
        assertNull(DeviceStates.ringer(-1))
    }

    @Test
    fun deviceStateKinds() {
        val dnd = DeviceStates.change(ModeStatus.Off, DndModes.fromFilter(DndModes.FILTER_PRIORITY))!!
        assertEquals(IslandEvent.DND, dnd.event)
        assertEquals(ModeKind.Dnd, DeviceStates.kindOf(dnd.category))
        val driving = DeviceStates.change(ModeStatus.Off, mode(ModeKind.Driving))!!
        assertEquals(IslandEvent.MODE, driving.event)
        assertEquals(ModeKind.Driving, DeviceStates.kindOf(driving.category))
        assertEquals("Driving", driving.title)
        assertEquals("Mode is on", driving.text)

        val silence = DeviceStates.change(ModeStatus.Off, DndModes.fromFilter(DndModes.FILTER_NONE))!!
        val alarms = DeviceStates.change(ModeStatus.Off, DndModes.fromFilter(DndModes.FILTER_ALARMS))!!
        assertEquals(IslandEvent.DND, silence.event)
        assertEquals(ModeKind.TotalSilence, DeviceStates.kindOf(silence.category))
        assertEquals(ModeKind.AlarmsOnly, DeviceStates.kindOf(alarms.category))

        assertFalse(DeviceStates.isDeviceState(null))
        assertFalse(DeviceStates.isDeviceState("wifi"))
        assertFalse(DeviceStates.isDeviceState("usb_connected"))
        assertNull(DeviceStates.kindOf("ringer_ring"))
        assertFalse(DeviceStates.isOff("wifi_disconnected"))
    }

    @Test
    fun modeChangeEvents() {
        val off = DeviceStates.change(mode(ModeKind.Bedtime), ModeStatus.Off)!!
        assertEquals(IslandEvent.MODE, off.event)
        assertEquals(ModeKind.Bedtime, DeviceStates.kindOf(off.category))
        assertTrue(DeviceStates.isOff(off.category))
        assertEquals("Off", off.text)
        val dndOff = DeviceStates.change(DndModes.fromFilter(DndModes.FILTER_PRIORITY), ModeStatus.Off)!!
        assertEquals(IslandEvent.DND, dndOff.event)
        assertTrue(DeviceStates.isOff(dndOff.category))

        assertNull(DeviceStates.change(ModeStatus.Off, ModeStatus.Off))
        assertNull(DeviceStates.change(mode(ModeKind.Driving), mode(ModeKind.Driving)))

        assertNull(DeviceStates.change(mode(ModeKind.Work, filter = 0), mode(ModeKind.Work, filter = DndModes.FILTER_PRIORITY)))

        val replacementCard = DeviceStates.change(mode(ModeKind.Work), mode(ModeKind.Driving))!!
        assertEquals(ModeKind.Driving, DeviceStates.kindOf(replacementCard.category))
        assertFalse(DeviceStates.isOff(replacementCard.category))

        val blankCard = DeviceStates.change(ModeStatus.Off, mode(ModeKind.Theater, name = ""))!!
        assertEquals("Theater", blankCard.title)
    }
}

class DndModesTest {
    @Test
    fun kindsAreToldFromNames() {
        assertEquals(ModeKind.Bedtime, DndModes.kindFromName("Bedtime mode"))
        assertEquals(ModeKind.Bedtime, DndModes.kindFromName("Sleeping"))
        assertEquals(ModeKind.Driving, DndModes.kindFromName("Driving"))
        assertEquals(ModeKind.Driving, DndModes.kindFromName("Drive mode"))
        assertEquals(ModeKind.Theater, DndModes.kindFromName("Theatre"))
        assertEquals(ModeKind.Gaming, DndModes.kindFromName("Game Mode"))
        assertEquals(ModeKind.Work, DndModes.kindFromName("Work"))
        assertEquals(ModeKind.Dnd, DndModes.kindFromName("Do not disturb"))
        assertEquals(ModeKind.Custom, DndModes.kindFromName("Yoga"))
        assertEquals(ModeKind.Custom, DndModes.kindFromName(""))
    }

    @Test
    fun modeNameFallback() {
        fun status(kind: ModeKind) = ModeStatus(true, kind, DndModes.defaultName(kind), fromRule = true)
        assertEquals(ModeKind.Driving, DndModes.pick(listOf(status(ModeKind.Bedtime), status(ModeKind.Driving)))?.kind)
        assertEquals(ModeKind.Bedtime, DndModes.pick(listOf(status(ModeKind.Dnd), status(ModeKind.Bedtime)))?.kind)
        assertEquals(ModeKind.Custom, DndModes.pick(listOf(status(ModeKind.Dnd), status(ModeKind.Custom)))?.kind)
        assertNull(DndModes.pick(emptyList()))

        assertEquals(ModeKind.values().size, ModeKind.values().map { DndModes.rank(it) }.toSet().size)
        ModeKind.values().forEach { assertTrue(DndModes.defaultName(it).isNotBlank()) }
    }

    @Test
    fun blankNameFallsBackToTheKindsName() {
        assertEquals("Bedtime", DndModes.withName(ModeKind.Bedtime, null))
        assertEquals("Bedtime", DndModes.withName(ModeKind.Bedtime, "  "))
        assertEquals("Sleep time", DndModes.withName(ModeKind.Bedtime, " Sleep time "))
    }

    @Test
    fun detailLineSaysWhatPassesThrough() {
        assertEquals("Mode is on", DndModes.detail(ModeStatus(true, ModeKind.Bedtime, "Bedtime", fromRule = true)))
        assertEquals("Only alarms can interrupt", DndModes.detail(DndModes.fromFilter(DndModes.FILTER_ALARMS)))
        assertEquals("Nothing can interrupt", DndModes.detail(DndModes.fromFilter(DndModes.FILTER_NONE)))
        assertEquals("Only priority interruptions", DndModes.detail(DndModes.fromFilter(DndModes.FILTER_PRIORITY)))
    }
}

class FloatingWindowModeTest {


}


class FullscreenRulesTest {
    private val w = 1080
    private val h = 2400

    @Test
    fun statusBarWindowTypes() {
        assertTrue(FullscreenRules.isStatusBar(SystemWindowBounds(0, 0, 1080, 80), w, h))
        assertTrue(FullscreenRules.isStatusBar(SystemWindowBounds(0, 0, 2400, 80), 2400, 1080))

        val others = mapOf(
            "narrow sidebar" to SystemWindowBounds(0, 0, 300, 80),
            "window lower on screen" to SystemWindowBounds(0, 2300, 1080, 2400),
            "tall system window" to SystemWindowBounds(0, 0, 1080, 1200)
        )
        for ((name, bounds) in others) assertFalse(name, FullscreenRules.isStatusBar(bounds, w, h))
    }

    @Test
    fun systemPanelWindows() {
        val shade = SystemWindowBounds(0, 0, 1080, 1200, active = true)
        assertTrue(FullscreenRules.isSystemPanel(shade, w, h))
        assertTrue(FullscreenRules.systemUiPresent(listOf(shade), w, h))

        val idle = SystemWindowBounds(0, 0, 1080, 2400, active = false)
        assertFalse(FullscreenRules.isSystemPanel(idle, w, h))
        assertFalse(FullscreenRules.systemUiPresent(listOf(idle), w, h))

        assertFalse(FullscreenRules.isSystemPanel(SystemWindowBounds(0, 0, 1080, 80, active = true), w, h))
        assertFalse(FullscreenRules.isSystemPanel(SystemWindowBounds(0, 0, 300, 1200, active = true), w, h))
    }


    @Test
    fun layoutEligibility() {
        assertTrue(FullscreenRules.eligibleLayout(false, LandscapeLayoutStyle.CLASSIC))
        assertTrue(FullscreenRules.eligibleLayout(true, LandscapeLayoutStyle.EDGE))
        assertFalse(FullscreenRules.eligibleLayout(true, LandscapeLayoutStyle.CLASSIC))
    }

    @Test
    fun hiddenRules() {
        assertTrue(FullscreenRules.hidden(true, false, false, false))
        assertFalse(FullscreenRules.hidden(false, false, false, false))
        assertFalse(FullscreenRules.hidden(true, true, false, false))
        assertFalse(FullscreenRules.hidden(true, false, true, false))
        assertFalse(FullscreenRules.hidden(true, false, false, true))
    }

    @Test
    fun aPeekEndsOnlyWhenNoCardIsOpenAndNoPulseRuns() {
        assertTrue(FullscreenRules.peekCanEnd(expanded = false, pulseBusy = false))
        assertFalse(FullscreenRules.peekCanEnd(expanded = true, pulseBusy = false))
        assertFalse(FullscreenRules.peekCanEnd(expanded = false, pulseBusy = true))
        assertFalse(FullscreenRules.peekCanEnd(expanded = true, pulseBusy = true))
    }

    @Test
    fun fullscreenStartsOnceBarSeen() {
        val t = FullscreenTracker()
        assertFalse(t.update(true, 0))
        assertTrue(t.update(false, 400))
    }

    @Test
    fun neverSeenBarNeverMeansFullscreen() {
        val t = FullscreenTracker()
        assertFalse(t.update(false, 0))
        assertFalse(t.update(false, 5000))
    }

    @Test
    fun barBackLeavesFullscreenAtOnce() {
        val t = FullscreenTracker()
        t.update(true, 0)
        t.update(false, 400)
        assertEquals(0L, FullscreenRules.EXIT_MS)
        assertFalse(t.update(true, 1000))
    }

    @Test
    fun fullscreenReturnsWhenBarGoes() {
        val t = FullscreenTracker()
        t.update(true, 0)
        t.update(false, 400)
        assertFalse(t.update(true, 800))
        // the bar went away again (a swipe reveal ended): the app is fullscreen again
        assertTrue(t.update(false, 1900))
        assertFalse(t.update(true, 2000))
    }

    @Test
    fun failedReadingKeepsTheAnswer() {
        val t = FullscreenTracker()
        t.update(true, 0)
        t.update(false, 400)
        assertTrue(t.update(null, 800))
    }

    @Test
    fun rotationHoldKeepsTheAnswerAndSkipsAbsentBar() {
        val t = FullscreenTracker()
        t.update(true, 0)
        t.hold(1000 + FullscreenRules.ROTATION_HOLD_MS)
        assertFalse(t.update(false, 1100))
        assertFalse(t.update(false, 1500))
        assertTrue(t.update(false, 1000 + FullscreenRules.ROTATION_HOLD_MS))
    }

    @Test
    fun resetClearsFullscreen() {
        val t = FullscreenTracker()
        t.update(true, 0)
        t.update(false, 400)
        t.reset()
        assertEquals(false, t.fullscreen)
    }

    @Test
    fun barBackLeavesAtOnceOverTheSameAppOrAnotherOne() {
        val t = FullscreenTracker()
        t.update(true, 0, appKey = 1)
        assertTrue(t.update(false, 400, appKey = 1))
        assertFalse(t.update(true, 500, appKey = 1))
        assertTrue(t.update(false, 600, appKey = 1))
        assertFalse(t.update(true, 900, appKey = 2))
    }

    @Test
    fun barSeenDuringRotationHoldLeavesAtOnce() {
        val t = FullscreenTracker()
        t.update(true, 0, appKey = 1)
        t.update(false, 400, appKey = 1)
        t.hold(500 + FullscreenRules.ROTATION_HOLD_MS)
        assertFalse(t.update(true, 600, appKey = 1))
    }

    @Test
    fun noExitIsLeftWaitingOnceTheBarIsBack() {
        val t = FullscreenTracker()
        t.update(true, 0)
        t.update(false, 400)
        assertEquals(null, t.exitRemainingMs(500))
        t.update(true, 1000)
        assertEquals(null, t.exitRemainingMs(1200))
    }

    @Test
    fun gapAfterPanelIsNotFullscreen() {
        // power menu: bar gone but a panel is in front, then the panel goes inactive before the bar is listed again
        val t = FullscreenTracker()
        t.update(true, 0)
        assertFalse(t.update(true, 400, panelPresent = true))
        assertFalse(t.update(false, 800))
        assertFalse(t.update(true, 1200))
    }

    @Test
    fun missingBarStillMeansFullscreenOnceTheGraceIsOver() {
        val t = FullscreenTracker()
        t.update(true, 0)
        t.update(true, 400, panelPresent = true)
        assertFalse(t.update(false, 400 + FullscreenRules.PANEL_GRACE_MS - 1))
        assertTrue(t.update(false, 400 + FullscreenRules.PANEL_GRACE_MS))
    }

    @Test
    fun shadeTakesPriorityOverFullscreenVisibility() {
        assertTrue(FullscreenRules.hiddenWithShade(false, false, false, false, shadeHides = true))
        assertTrue(FullscreenRules.hiddenWithShade(true, true, true, true, shadeHides = true))
        assertFalse(FullscreenRules.hiddenWithShade(false, false, false, false, shadeHides = false))
        assertTrue(FullscreenRules.hiddenWithShade(true, false, false, false, shadeHides = false))
        assertFalse(FullscreenRules.hiddenWithShade(true, true, false, false, shadeHides = false))
    }

}

class NetSpeedRulesTest {


}

class NetUsageTest {






}

class OledBlackTest {




}
