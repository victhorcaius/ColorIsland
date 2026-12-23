/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityWindowInfo

/** Which app the user has in front of them. When that cannot be told the answer is null, never an old one. */
internal class FrontApp(
    service: AccessibilityService,
    private val ignored: (String) -> Boolean
) {
    private val usage = UsageForegroundSource(service.applicationContext)
    private val packages = object : LinkedHashMap<Int, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>?) = size > 48
    }
    private var opened: String? = null
    private var openedAt = 0L

    /** A window of [packageName] has just come up. */
    fun opened(packageName: String) {
        if (ignored(packageName)) return
        opened = packageName
        openedAt = SystemClock.elapsedRealtime()
    }

    fun packageOf(window: AccessibilityWindowInfo): String? = packages[window.id]
        ?: quietly { window.root?.packageName?.toString() }?.also { packages[window.id] = it }

    fun read(windows: List<AccessibilityWindowInfo>): String? {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val seen = apps.map { AppWindow(packageOf(it), true, it.isActive, it.isFocused) }
        ForegroundApp.pick(seen, ignored)?.let { return it }
        // The window in front does not say whose it is: the event that announced it did, for a moment
        val fresh = opened?.takeIf { SystemClock.elapsedRealtime() - openedAt < FRESH_MS }
        return fresh ?: usage.current(ignored)
    }

    private companion object {
        const val FRESH_MS = 1_500L
    }
}
