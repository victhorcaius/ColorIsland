/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.data

import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.MiddleKind
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.HapticStrength
import kotlinx.coroutines.flow.Flow

/** Everything the user can choose, and nothing else. */
data class ColorIslandSettings(
    val enabled: Boolean = false,

    // ---- the island
    /** Moves the island away from the place that was found for it, dp. */
    val islandX: Float = 0f,
    val islandY: Float = 0f,
    /** The one size it has at the camera, whatever is in it, dp. */
    val islandWidth: Int = 140,
    val islandHeight: Int = 30,
    /** Without any event there is a plain black shape around the camera instead of nothing. Not together with auto-hide. */
    val alwaysThere: Boolean = true,
    /** Auto-hide is off: nothing leaves the island by itself. */
    val idleTimeoutNever: Boolean = false,
    val idleTimeoutMs: Int = 5_000,
    val animSpeedPortrait: String = AnimationSpeed.ID_NORMAL,
    val hapticStrength: String = HapticStrength.ID_NORMAL,

    // ---- what comes to it
    val disabledEvents: Set<String> = setOf(IslandEvent.VOLUME.id),
    val disabledNotificationPackages: Set<String> = emptySet(),
    val autoExpandOnNotification: Boolean = true,
    val dnd: DndChoice = DndChoice.Quiet,
    val showMusicLyrics: Boolean = true,
    /** The words run along below the island for as long as the song plays, and whether the next line is there, too. */
    val lyricStrip: Boolean = true,
    val lyricStripTwo: Boolean = false,

    /** How many other events stand beside the capsule: none, one on the right, or one on either side. */
    val bubbles: Int = 2,

    /** Who has the middle before others, the first one first. The rest stands in the bubbles. */
    val middle: List<MiddleKind> = MiddleKind.DEFAULT,

    /** What is dragged onto the island stays there, see [com.victhorcaius.colorisland.shelf.Shelf]. */
    val shelf: Boolean = true,

    /** Covers turn while the music plays. */
    val spinCover: Boolean = true,

    /** Glass, light and blur. Without them everything is plain black and easier to draw. */
    val effects: Boolean = true,

    // ---- the lock screen
    val showOnLockScreen: Boolean = true,
    val hideAllOnLockScreen: Boolean = false,
    /** "FullContent" or "AppIconOnly" */
    val lockScreenPrivacy: String = "FullContent",

    // ---- ColorOS
    val hideInFullscreen: Boolean = true,
    /** The module hides the status bar icons the island covers. */
    val hideIconsBehindIsland: Boolean = true,
    /** How far beside the island they are hidden, too, dp: towards the clock and towards the battery. */
    val clockGap: Int = 2,
    val batteryGap: Int = 5,
    /** The module keeps notifications from popping up over the island; they still go to the shade. */
    val blockSystemPopups: Boolean = true,
    /** Started again whenever something stopped it. */
    val keepAlive: Boolean = true,
    /** ColorOS's own capsule and live alerts are off while the island is on. */
    val stockIslandOff: Boolean = true,

    /** The module keeps the other apps from working for the island's accessibility service. */
    val quietAccess: Boolean = true,

    // ---- the app
    /** "system", "light" or "dark" */
    val themeMode: String = "system",
    val recordLogs: Boolean = false
) {
    fun isEventEnabled(eventId: String): Boolean = eventId !in disabledEvents

    companion object {
        val Default = ColorIslandSettings()

        /** Seconds the timer offers. */
        const val MIN_IDLE_TIMEOUT_MS = 1_000
        const val MAX_IDLE_TIMEOUT_MS = 60_000

        val MOVE_X = -40f..40f
        val MOVE_Y = -20f..20f
        val WIDTH = 90..240
        val HEIGHT = 24..44
        val BUBBLES = 0..2
        val GAP = 0..40
    }
}

/** The read side of the settings. */
interface SettingsSource {
    val settings: Flow<ColorIslandSettings>
}
