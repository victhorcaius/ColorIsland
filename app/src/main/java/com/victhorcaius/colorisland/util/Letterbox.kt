/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.graphics.Bitmap
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.abs

/**
 * The part of a cover that is a picture. Video apps hand over a still with black bars above and below it, which would look
 * like a cover that is cut off.
 */
object Letterbox {
    class Area(val left: Int, val top: Int, val width: Int, val height: Int)

    private const val LINES = 90
    private const val ACROSS = 24

    /** Darker than this everywhere is a bar, compression leaves it not quite black. */
    private const val DARK = 22

    private val known = Collections.synchronizedMap(WeakHashMap<Bitmap, Area>())

    /** Null when nobody has looked yet. */
    fun known(bitmap: Bitmap): Area? = known[bitmap]

    /** Takes a few milliseconds the first time. */
    fun area(bitmap: Bitmap): Area = known[bitmap] ?: look(bitmap).also { known[bitmap] = it }

    private fun look(bitmap: Bitmap): Area {
        val whole = Area(0, 0, bitmap.width, bitmap.height)
        return quietly(whole) {
            val readable = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            val rows = sample(readable, ACROSS, LINES)
            val lying = bars(LINES) { y -> (0 until ACROSS).maxOf { x -> light(rows[y * ACROSS + x]) } }
            val columns = sample(readable, LINES, ACROSS)
            val standing = bars(LINES) { x -> (0 until ACROSS).maxOf { y -> light(columns[y * LINES + x]) } }
            val top = lying * bitmap.height / LINES
            val left = standing * bitmap.width / LINES
            Area(left, top, bitmap.width - 2 * left, bitmap.height - 2 * top)
        }
    }

    private fun sample(bitmap: Bitmap, width: Int, height: Int): IntArray {
        val small = Bitmap.createScaledBitmap(bitmap, width, height, true)
        return IntArray(width * height).also { small.getPixels(it, 0, width, 0, 0, width, height) }
    }

    private fun light(pixel: Int): Int = maxOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF)

    /** How many of [lines] are a bar on either side, 0 when there are none or they are not alike. */
    internal fun bars(lines: Int, brightest: (Int) -> Int): Int {
        val first = (0 until lines).firstOrNull { brightest(it) > DARK } ?: return 0
        val last = lines - 1 - (lines - 1 downTo 0).first { brightest(it) > DARK }
        val wide = maxOf(first, last)
        if (minOf(first, last) < lines / 25 || abs(first - last) > lines / 30 || wide > lines / 3) return 0
        // The line in between belongs half to the bar
        return wide + 1
    }
}
