/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

/** What the island does while Do Not Disturb is on. */
enum class DndChoice(val id: String) {
    /** News opens by itself as always. */
    Open("open"),

    /** News is on the island but does not open. */
    Quiet("quiet"),

    /** There is no island until it is over. */
    Off("off");

    companion object {
        fun read(id: String?): DndChoice? = entries.firstOrNull { it.id == id }
    }
}
