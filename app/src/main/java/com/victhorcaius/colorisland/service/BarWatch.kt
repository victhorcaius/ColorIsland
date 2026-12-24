/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import com.victhorcaius.colorisland.model.FullscreenRules
import com.victhorcaius.colorisland.model.SystemWindowBounds
import com.victhorcaius.colorisland.util.SideThread
import com.victhorcaius.colorisland.util.screenBoundsOf

/**
 * Whether the status bar is on the screen, read from the window list. The module knows it sooner; this fills in for it, and
 * notices a bar that left without a word. Watches while [watch] says so: on a screen that lies on its side.
 */
internal class BarWatch(
    private val service: AccessibilityService,
    private val windows: WindowManager,
    private val handler: Handler,
    private val onChange: (Listed) -> Unit
) {
    private val side = SideThread("status-bar")
    @Volatile private var watching = false
    private var last = Listed.Unknown
    private var missed = 0

    private val again = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, POLL_MS)
        }
    }

    fun watch(on: Boolean) {
        if (watching == on) return
        watching = on
        handler.removeCallbacks(again)
        last = Listed.Unknown
        missed = 0
        onChange(last)
        if (on) handler.post(again)
    }

    fun refresh() {
        if (!watching) return
        side.ask { read(service.windows.orEmpty()) }
    }

    /** Any thread but the main one: somebody has just asked for the list anyway. */
    fun read(list: List<AccessibilityWindowInfo>) {
        if (!watching || list.isEmpty()) return
        val screen = screenBoundsOf(service, windows)
        val shown = list.any { window ->
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return@any false
            val b = Rect().also(window::getBoundsInScreen)
            FullscreenRules.isStatusBar(SystemWindowBounds(b.left, b.top, b.right, b.bottom, false), screen.width(), screen.height())
        }
        handler.post { if (watching) take(shown) }
    }

    private fun take(shown: Boolean) {
        val now = next(last, shown, missed)
        missed = if (shown) 0 else missed + 1
        if (now == last) {
            // Looks again soon instead of believing a single reading
            if (now == Listed.There && !shown) handler.postDelayed(::refresh, AGAIN_MS)
            return
        }
        last = now
        onChange(now)
    }

    fun stop() {
        watch(false)
        side.stop()
    }

    enum class Listed {
        /** Not seen yet: a phone that never lists its bar must not lose the island because of that. */
        Unknown,
        There,
        Gone
    }

    companion object {
        private const val POLL_MS = 600L
        private const val AGAIN_MS = 120L

        /** [missed] readings before this one did not find the bar. */
        fun next(last: Listed, shown: Boolean, missed: Int): Listed = when {
            shown -> Listed.There
            last == Listed.There && missed == 0 -> Listed.There
            last == Listed.There -> Listed.Gone
            else -> last
        }

        /** [told] by the module, null when it does not tell. */
        fun shown(told: Boolean?, listed: Listed): Boolean = when (told) {
            null -> listed == Listed.There
            true -> listed != Listed.Gone
            false -> false
        }
    }
}
