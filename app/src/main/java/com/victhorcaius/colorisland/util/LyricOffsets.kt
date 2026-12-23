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
import android.content.SharedPreferences
import com.victhorcaius.colorisland.model.IslandNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How much later than its lyrics say a song is sung, where the user has shown it. Kept for the next time it plays. */
object LyricOffsets {
    private const val STORE = "lyric_offsets"
    private const val MOST = 600

    private val _all = MutableStateFlow<Map<String, Long>>(emptyMap())
    val all: StateFlow<Map<String, Long>> = _all
    private var store: SharedPreferences? = null

    fun start(context: Context) {
        val s = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        store = s
        _all.value = quietly { s.all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap() }.orEmpty()
    }

    fun key(card: IslandNotification): String = "${card.title}|${card.text}|${(card.mediaDurationMs ?: 0L) / 1000L}"

    fun set(key: String, ms: Long) {
        val full = _all.value.size >= MOST
        _all.value = (if (full) emptyMap() else _all.value) + (key to ms)
        store?.edit()?.apply {
            if (full) clear()
            putLong(key, ms)
        }?.apply()
    }
}
