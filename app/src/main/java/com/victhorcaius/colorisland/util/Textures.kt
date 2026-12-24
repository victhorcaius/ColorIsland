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
import android.os.Looper
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * The pictures of the cards as the graphics chip wants them: cut square, in the two sizes the island draws them, and already in
 * its memory. An app hands over a cover of a thousand dots a side; to send that to the chip in the middle of a movement
 * takes longer than a frame.
 *
 * They are made on the way of a card to the island, so that they are there before it. Whoever comes too early draws the
 * picture as the app has sent it.
 */
internal object Textures {
    /** Twice what the capsule and the bubbles need, and what the largest square on a card needs. */
    const val SMALL = 128
    const val LARGE = 336

    /** [tint] is null for a picture without a colour worth the name. */
    class Ready(val small: Bitmap, val large: Bitmap, val tint: ArtworkTint?) {
        fun of(px: Float): Bitmap? = when {
            px <= SMALL * 0.8f -> small
            px <= LARGE -> large
            else -> null
        }
    }

    private val pictures = Collections.synchronizedMap(WeakHashMap<Bitmap, Ready>())
    private val covers = Collections.synchronizedMap(WeakHashMap<Bitmap, Ready>())
    private val worker by lazy { Executors.newSingleThreadExecutor { Thread(it, "textures").apply { isDaemon = true } } }

    fun picture(bitmap: Bitmap): Ready? = pictures[bitmap]

    /** Without the black bars a still from a video has. */
    fun cover(bitmap: Bitmap): Ready? = covers[bitmap]

    /** Called with every card that is about to be shown. On the main thread nobody waits for it. */
    fun ahead(card: IslandNotification) {
        val music = card.mode == IslandMode.Music
        val due = listOfNotNull(
            card.largeIcon?.takeIf { missing(it, music) }?.let { it to music }, card.icon?.takeIf { missing(it, false) }?.let { it to false }
        )
        if (due.isEmpty()) return
        val work = { due.forEach { (bitmap, cover) -> make(bitmap, cover) } }
        if (Looper.myLooper() == Looper.getMainLooper()) worker.execute(work) else work()
    }

    private fun missing(bitmap: Bitmap, cover: Boolean) = !bitmap.isRecycled && (if (cover) covers else pictures)[bitmap] == null

    private fun make(bitmap: Bitmap, cover: Boolean) {
        quietly {
            val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            val area = if (cover) Letterbox.area(bitmap) else Letterbox.Area(0, 0, bitmap.width, bitmap.height)
            val side = min(area.width, area.height)
            val square = if (side == soft.width && side == soft.height) soft
            else Bitmap.createBitmap(soft, area.left + (area.width - side) / 2, area.top + (area.height - side) / 2, side, side)
            val large = shrink(square, LARGE)
            val small = shrink(large, SMALL)
            val chip = hand(large)
            val little = if (small === large) chip else hand(small)
            // Kept as long as the app's picture is there, so it must not be what keeps it
            if (chip === bitmap || little === bitmap) return
            (if (cover) covers else pictures)[bitmap] = Ready(little, chip, ArtworkPalette.fromBitmap(soft))
        }
    }

    /** By halves, or fine lines would flicker as soon as the picture turns. */
    internal fun shrink(bitmap: Bitmap, to: Int): Bitmap {
        var now = bitmap
        while (now.width > to) {
            val next = max(now.width / 2, to)
            now = Bitmap.createScaledBitmap(now, next, next, true)
        }
        return now
    }

    private fun hand(bitmap: Bitmap): Bitmap = quietly { bitmap.copy(Bitmap.Config.HARDWARE, false) } ?: bitmap.also { it.prepareToDraw() }
}
