/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandFilterTest {
    private val on = ColorIslandSettings(enabled = true)
    private fun card(mode: IslandMode, app: String) =
        IslandNotification(key = app, packageName = app, appName = app, title = "a", text = "b", mode = mode, timeMillis = 1L)

    private val song = card(IslandMode.Music, "com.google.android.youtube")
    private val chat = card(IslandMode.Notification, "chat")

    @Test
    fun `music of any app shows, except over that app itself`() {
        assertEquals(listOf(song), IslandFilter.visible(listOf(song), on, "com.android.launcher", false))
        assertEquals("not known what is in front", listOf(song), IslandFilter.visible(listOf(song), on, null, false))
        assertTrue(IslandFilter.visible(listOf(song), on, song.packageName, false).isEmpty())
        assertEquals("a message is news in its own app too", listOf(chat), IslandFilter.visible(listOf(chat), on, "chat", false))
    }

    @Test
    fun `news does not open while Do Not Disturb is on, unless the user wants it`() {
        assertTrue(IslandFilter.opens(chat, on))
        assertEquals(false, IslandFilter.opens(chat, on, quiet = true))
        assertTrue(IslandFilter.opens(chat, on.copy(dnd = DndChoice.Open), quiet = true))
        assertEquals("nor when it never opens", false, IslandFilter.opens(chat, on.copy(dnd = DndChoice.Open, autoExpandOnNotification = false), quiet = true))
        assertEquals("but it is there", listOf(chat), IslandFilter.visible(listOf(chat), on, null, false))
    }

    @Test
    fun `an event that is off stays away`() {
        val off = on.copy(disabledEvents = setOf(IslandEvent.MUSIC.id))
        assertEquals(listOf(chat), IslandFilter.visible(listOf(song, chat), off, null, false))
    }

    @Test
    fun `only calls on the lock screen when asked for`() {
        val s = on.copy(hideAllOnLockScreen = true)
        assertTrue(IslandFilter.visible(listOf(song, chat), s, null, true).isEmpty())
        assertEquals(2, IslandFilter.visible(listOf(song, chat), s, null, false).size)
        val call = card(IslandMode.IncomingCall, "dialer")
        assertEquals(listOf(call), IslandFilter.visible(listOf(song, call), s, null, true))
    }

    @Test
    fun `messages open, music does not`() {
        assertTrue(IslandFilter.opens(chat, on))
        assertFalse(IslandFilter.opens(chat, on.copy(autoExpandOnNotification = false)))
        assertFalse(IslandFilter.opens(song, on))
    }
}

class ClockButtonTest {
    @Test
    fun `buttons of clocks and recorders are known in three languages`() {
        val known = mapOf(
            ClockButton.Pause to listOf("Pause", "暂停", "Tạm dừng"),
            ClockButton.Resume to listOf("Resume", "继续", "Tiếp tục", "Start"),
            ClockButton.Stop to listOf("Stop", "结束", "完成", "Dừng", "Finish"),
            ClockButton.Cancel to listOf("Cancel", "取消", "重置", "Huỷ", "Reset"),
            ClockButton.Lap to listOf("Lap", "计次", "Vòng"),
            ClockButton.Other to listOf("+1:00", "Add 1 min", "Snooze")
        )
        for ((role, titles) in known) for (title in titles) assertEquals(title, role, clockButton(title))
    }
}
