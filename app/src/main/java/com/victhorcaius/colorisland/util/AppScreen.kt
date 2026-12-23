/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether the app's own screen is open. It has an island of its own to try things on, the real one steps back meanwhile. */
object AppScreen {
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open

    fun set(on: Boolean) {
        _open.value = on
    }
}
