/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.util.Letterbox
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class CoverImageTest {
    /** A still from a video: a picture between two black bars. */
    private fun still(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        c.drawColor(Color.BLACK)
        c.drawRect(0f, h * 0.125f, w.toFloat(), h * 0.875f, Paint().apply { color = Color.rgb(220, 120, 60) })
    }

    @Test
    fun `the next song may have a smaller cover`() {
        val large = still(1280, 720)
        val small = still(160, 90)
        val area = runBlocking { Letterbox.area(large) }
        assertTrue("the bars are found", area.height < 720)
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        var cover by mutableStateOf(large)
        val drawn = ArrayList<Bitmap>()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            CoverImage(cover, 48.dp, CircleShape)
            SideEffect { drawn += cover }
        }
        fun frames() = repeat(20) { shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS) }
        frames()
        for (next in listOf(small, large, small)) {
            cover = next
            frames()
        }
        assertEquals(listOf(large, small, large, small), drawn.distinctUntilChanged())
    }

    private fun <T> List<T>.distinctUntilChanged() = filterIndexed { i, it -> i == 0 || it !== this[i - 1] }
}
