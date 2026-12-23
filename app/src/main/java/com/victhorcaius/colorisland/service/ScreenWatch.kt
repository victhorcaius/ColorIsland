/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.PowerManager
import android.view.Display
import com.victhorcaius.colorisland.util.quietly

/**
 * Whether somebody can really use the screen. The always-on display and the dark screen that waits for a finger are lit
 * too, but the phone sleeps then, and the island has no business there. The broadcast about the screen going off comes only
 * when all that has long been drawn, so the display itself is watched and [changed] is also asked at other occasions.
 */
internal class ScreenWatch(context: Context, private val handler: Handler, private val changed: () -> Unit) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val displays = context.getSystemService(DisplayManager::class.java)

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = Unit
        override fun onDisplayRemoved(id: Int) = Unit
        override fun onDisplayChanged(id: Int) {
            if (id == Display.DEFAULT_DISPLAY) changed()
        }
    }
    private val again = Runnable { changed() }

    fun start() = displays.registerDisplayListener(listener, handler)

    fun stop() {
        quietly { displays.unregisterDisplayListener(listener) }
        handler.removeCallbacks(again)
    }

    fun inUse(): Boolean = inUse(power.isInteractive, displays.getDisplay(Display.DEFAULT_DISPLAY)?.state ?: Display.STATE_UNKNOWN)

    /** The phone says that it wakes, the display may take a moment longer. */
    fun lookAgain() {
        handler.removeCallbacks(again)
        for (wait in longArrayOf(80, 250, 700, 1_500)) handler.postDelayed(again, wait)
    }

    companion object {
        fun inUse(interactive: Boolean, display: Int): Boolean = interactive && when (display) {
            Display.STATE_OFF, Display.STATE_DOZE, Display.STATE_DOZE_SUSPEND, Display.STATE_ON_SUSPEND -> false
            else -> true
        }
    }
}
