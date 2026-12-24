/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.util

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class TexturesTest {
    private fun card(mode: IslandMode, cover: Bitmap?, icon: Bitmap? = null) =
        IslandNotification(key = "k", packageName = "p", appName = "A", title = "T", text = "", timeMillis = 0L, mode = mode, icon = icon, largeIcon = cover)

    /** A picture between two black bars, as a video hands it over. */
    private fun still(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        c.drawColor(Color.BLACK)
        c.drawRect(0f, h * 0.125f, w.toFloat(), h * 0.875f, Paint().apply { color = Color.rgb(220, 120, 60) })
    }

    private fun aside(block: () -> Unit) = thread { block() }.join()

    @Test
    fun `a cover is there in both sizes before the card is, and without its bars`() {
        val cover = still(1280, 720)
        aside { Textures.ahead(card(IslandMode.Music, cover)) }
        val ready = Textures.cover(cover)!!
        assertEquals(Textures.SMALL to Textures.LARGE, ready.small.width to ready.large.width)
        assertEquals("square", ready.large.width, ready.large.height)
        for (b in listOf(ready.small, ready.large)) {
            val seen = b.copy(Bitmap.Config.ARGB_8888, false)
            for (y in listOf(1, seen.height / 2, seen.height - 2)) assertTrue("no bar at $y", Color.red(seen.getPixel(seen.width / 2, y)) > 180)
        }
        assertNotNull(ready.tint)
        assertSame(ready.small, ready.of(62f))
        assertSame(ready.large, ready.of(217f))
        assertNull("larger than what was made", ready.of(500f))
    }

    @Test
    fun `a small icon stays as it is and a message keeps its whole picture`() {
        val icon = still(96, 96)
        aside { Textures.ahead(card(IslandMode.Notification, null, icon)) }
        val ready = Textures.picture(icon)!!
        assertEquals(96, ready.large.width)
        assertNull("nobody has asked for a cover", Textures.cover(icon))
        assertEquals(Color.BLACK, ready.large.copy(Bitmap.Config.ARGB_8888, false).getPixel(48, 2))
    }

    @Test
    fun `nobody waits for it on the main thread`() {
        val cover = still(640, 640)
        Textures.ahead(card(IslandMode.Music, cover))
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (Textures.cover(cover) == null && System.nanoTime() < end) Thread.sleep(10)
        assertNotNull(Textures.cover(cover))
    }

    @Test
    fun `a picture that is gone does no harm`() {
        val gone = still(64, 64).also { it.recycle() }
        aside { Textures.ahead(card(IslandMode.Music, gone, gone)) }
        assertNull(Textures.cover(gone))
    }
}
