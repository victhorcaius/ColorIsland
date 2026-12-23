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
 * Whether the status bar is on the screen, read from the window list. Only for as long as the module does not tell, which
 * knows it sooner. Watches while [watch] says so: on a screen that lies on its side.
 */
internal class BarWatch(
    private val service: AccessibilityService,
    private val windows: WindowManager,
    private val handler: Handler,
    private val onChange: (Boolean) -> Unit
) {
    private val side = SideThread("status-bar")
    private var watching = false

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
        if (on) handler.post(again) else onChange(false)
    }

    fun refresh() {
        if (!watching) return
        side.ask {
            val list = service.windows.orEmpty()
            if (list.isEmpty()) return@ask
            val screen = screenBoundsOf(service, windows)
            val shown = list.any { window ->
                if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return@any false
                val b = Rect().also(window::getBoundsInScreen)
                FullscreenRules.isStatusBar(SystemWindowBounds(b.left, b.top, b.right, b.bottom, false), screen.width(), screen.height())
            }
            handler.post { if (watching) onChange(shown) }
        }
    }

    fun stop() {
        watch(false)
        side.stop()
    }

    private companion object {
        const val POLL_MS = 600L
    }
}
