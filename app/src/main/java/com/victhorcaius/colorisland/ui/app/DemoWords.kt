/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.LyricLine
import com.victhorcaius.colorisland.model.say

/** Words for the songs of the sample phone, which nobody has ever sung. */
internal object DemoWords {
    private val Lines = listOf(
        say("Lời bài hát chạy ngay dưới đảo", "The words run along below the island"),
        say("Từng chữ sáng lên khi hát tới", "Each of them lights up as it is sung"),
        say("Còn câu này thì dài hơn hẳn, nên nó tự trôi theo ánh sáng cho tới hết", "And this one is much longer than the others, so it moves along with the light until its end"),
        say("Màu lấy từ ảnh bìa", "The colours come from the cover")
    )
    private const val LINE_MS = 3_400L

    /** After four lines nobody sings for a while. */
    private const val ROUND_MS = LINE_MS * 5 + 9_000L

    fun of(card: IslandNotification): List<LyricLine> {
        val length = card.mediaDurationMs ?: return emptyList()
        // Where the sample begins somebody is singing
        val first = (card.mediaPositionMs ?: 0L).coerceAtMost(length / 3) % ROUND_MS
        return (-1..length / ROUND_MS).flatMap { round ->
            val start = first + round * ROUND_MS
            listOf(0L, 1L, 2L, 4L, 5L).mapIndexed { i, at -> LyricLine(start + at * LINE_MS, Lines.getOrElse(i) { "" }) }
        }.filter { it.timeMs in 0 until length }
    }
}
