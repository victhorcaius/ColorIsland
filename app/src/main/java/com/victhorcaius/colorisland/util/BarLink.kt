/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.content.Context
import android.provider.Settings
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.SettingsSource
import com.victhorcaius.colorisland.helper.HelperClient
import com.victhorcaius.colorisland.model.IslandCover
import com.victhorcaius.colorisland.model.IslandEvent
import java.io.IOException
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Makes room in the status bar and keeps the phone's own pop-ups away while the island shows them. Android offers the
 * debugging shell only whole groups of the status bar: the notification icons, the clock, and what is next to the battery.
 * All of it is held by one line to the helper, so everything comes back by itself when this app ends.
 */
object BarLink {
    private const val TAG = "BarLink"

    /** StatusBarManager.DISABLE_... */
    internal const val NO_ICONS = 0x00020000
    internal const val NO_SYSTEM_INFO = 0x00100000
    internal const val NO_CLOCK = 0x00800000
    internal const val NO_POPUPS = 1

    private const val POPUPS = "heads_up_notifications_enabled"
    private const val TAKEN = "popups_taken"

    /** Where the clock ends and where the battery and its neighbours begin on nearly every phone, from the edge of the screen. */
    private const val CLOCK_DP = 60f
    private const val SYSTEM_DP = 92f
    private const val ICON_DP = 21f

    /** The black around the lens alone is in nobody's way. */
    private const val SMALL_DP = 60f

    private data class Island(
        val visible: Boolean = false, val live: Boolean = false, val listening: Boolean = false,
        val left: Float = 0f, val right: Float = 0f, val width: Float = 0f,
        /** How many notification icons there are, many as long as nobody has counted them. */
        val icons: Int = 9
    )

    private val island = MutableStateFlow(Island())
    private var line: HelperClient.Line? = null
    private var app: Context? = null

    fun start(context: Context, settings: SettingsSource, scope: CoroutineScope) {
        app = context
        scope.launch(Dispatchers.IO) {
            // Both may have ended at once, with the phone for example
            popupsBack()
            runSuspendCatchingLogged(TAG, "Status bar not looked after") {
                combine(settings.settings, island, ShellLink.report.map { it.state == ShellLink.State.Ready }.distinctUntilChanged()) { s, now, ready ->
                    val dp = context.resources.displayMetrics.density
                    (if (ready) flagsFor(s, now.visible, now.live && now.listening, now.left / dp, now.right / dp, now.width / dp, now.icons) else 0) to ready
                }
                    .distinctUntilChanged()
                    .flowOn(Dispatchers.Default)
                    .collect { (flags, ready) -> if (ready) tell(flags) else drop() }
            }
        }
    }

    /** Edges of the island and width of the screen in dp. */
    internal fun flagsFor(s: ColorIslandSettings, visible: Boolean, takesNotifications: Boolean, left: Float, right: Float, width: Float, icons: Int = 9): Int {
        if (!s.enabled || !visible) return 0
        var flags = 0
        if (s.hideIconsBehindIsland && right - left > SMALL_DP && width > 0f) {
            if (left < CLOCK_DP + ICON_DP * icons) flags = NO_ICONS
            if (left < CLOCK_DP) flags = flags or NO_CLOCK
            if (right > width - SYSTEM_DP) flags = flags or NO_SYSTEM_INFO
        }
        if (s.blockSystemPopups && takesNotifications && s.isEventEnabled(IslandEvent.NOTIFICATION.id)) flags = flags or NO_POPUPS
        return flags
    }

    private fun tell(flags: Int) {
        val to = line ?: ShellLink.hold()?.also { opened ->
            line = opened
            try {
                opened.output.write(HelperClient.HOLD)
            } catch (e: IOException) {
                return drop()
            }
            // Nothing ever comes back on this line. When it ends, the helper has ended
            thread(name = "helper-watch", isDaemon = true) {
                val ended = quietly(-1) { opened.input.read() }
                if (ended < 0 && line === opened) ShellLink.lost()
            }
        } ?: return ShellLink.lost()
        if (flags and NO_POPUPS != 0) popupsTaken()
        try {
            to.output.writeInt(flags)
            to.output.flush()
        } catch (e: IOException) {
            AppLogRecorder.w(TAG, "helper did not take $flags", e)
            drop()
            ShellLink.lost()
        }
    }

    private fun drop() {
        val old = line ?: return
        line = null
        old.close()
        popupsBack()
    }

    // The helper gives the pop-ups back when this app ends. When it is the helper that has ended, this app has to do it

    private fun popupsTaken() {
        val context = app ?: return
        if (quietly { Settings.Global.getInt(context.contentResolver, POPUPS, 1) } != 0) store(context).edit().putBoolean(TAKEN, true).commit()
    }

    private fun popupsBack() {
        val context = app ?: return
        if (!store(context).getBoolean(TAKEN, false)) return
        quietly {
            if (Settings.Global.getInt(context.contentResolver, POPUPS, 1) == 0) Settings.Global.putInt(context.contentResolver, POPUPS, 1)
            store(context).edit().remove(TAKEN).commit()
        }
    }

    private fun store(context: Context) = context.getSharedPreferences("bar_link", Context.MODE_PRIVATE)

    /**
     * [visible]: the overlay window is up and not hidden (landscape, lock screen, an exempt app). [live]: it also
     * answers events, unlike the still pill over an exempt app.
     */
    fun setIslandOnScreen(visible: Boolean, live: Boolean) = change { it.copy(visible = visible, live = live) }

    /** The notification listener is bound, so new notifications do reach the island. */
    fun setListening(on: Boolean) = change { it.copy(listening = on) }

    /** What the island covers of a screen [width] px wide; null while it covers nothing. */
    fun setCover(cover: IslandCover?, width: Float) =
        change { it.copy(left = cover?.leftPx ?: 0f, right = cover?.rightPx ?: 0f, width = width) }

    /** The icons stand in a row after the clock: only that many reach as far as the island. */
    fun setIcons(count: Int) = change { it.copy(icons = count) }

    private inline fun change(how: (Island) -> Island) {
        while (true) {
            val now = island.value
            if (island.compareAndSet(now, how(now))) return
        }
    }
}
