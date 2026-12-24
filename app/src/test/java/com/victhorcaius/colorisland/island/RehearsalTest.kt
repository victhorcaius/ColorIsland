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
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.victhorcaius.colorisland.data.INotificationRepository
import io.mockk.mockk
import io.mockk.verify
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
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
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class RehearsalTest {
    private fun play(look: IslandLook): Int {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8))
        val frame = IslandFrame.of(1233f, 3f, Hole(616.5f, 63f, 77f), 0f, 0f, 140, 30, 120f)
        val world = mockk<IslandWorld>(relaxed = true)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val actions = CardActions(activity, mockk<INotificationRepository>(relaxed = true))
        var on by mutableStateOf(true)
        var ended = 0
        activity.setContent {
            if (on) Rehearsal(frame, look, world, actions) {
                ended++
                on = false
            }
        }
        repeat(260) { shadowOf(Looper.getMainLooper()).idleFor(8, TimeUnit.MILLISECONDS) }
        verify(exactly = 0) {
            world.buzz(any())
            world.close()
            world.engage()
        }
        activity.finish()
        return ended
    }

    @Test
    fun `all cards are gone through once and it comes to an end`() {
        assertEquals("with effects", 1, play(IslandLook(strip = true, stripTwo = true)))
        assertEquals("without", 1, play(IslandLook(strip = true, effects = false)))
    }
}
