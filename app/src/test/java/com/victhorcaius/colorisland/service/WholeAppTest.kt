/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import com.victhorcaius.colorisland.data.INotificationRepository
import org.robolectric.shadows.ShadowChoreographer
import org.junit.Before
import java.time.Duration
import org.robolectric.RuntimeEnvironment
import kotlinx.coroutines.flow.MutableStateFlow
import com.victhorcaius.colorisland.util.ModuleLink
import org.robolectric.Shadows.shadowOf
import android.os.PowerManager
import android.content.Intent
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.victhorcaius.colorisland.ColorIslandApp
import com.victhorcaius.colorisland.MainActivity
import com.victhorcaius.colorisland.di.ColorIslandRepositories
import com.victhorcaius.colorisland.island.IslandBrain
import com.victhorcaius.colorisland.island.Stage
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.util.DemoEvents
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The real application with everything injected: it has to come up, show an event and go away again. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ColorIslandApp::class, qualifiers = "vi-w411dp-h891dp-xxhdpi")
class WholeAppTest {
    private val app get() = ApplicationProvider.getApplicationContext<ColorIslandApp>()

    /** Frames come with the clock of the test. Left to itself a turned display hands them out without any time passing. */
    @Before
    fun frames() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    private val nowhere = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

    private fun pass(ms: Int, until: () -> Boolean = { false }) {
        repeat(ms / 20) {
            if (until()) return
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            // Nothing draws by itself here, and Compose lays out what changed when it is drawn
            island()?.draw(Canvas(nowhere))
            Thread.sleep(4)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        return (field.get(global.getMethod("getInstance").invoke(null)) as List<View>).toList()
    }

    private fun island(): View? =
        windows().firstOrNull { (it.layoutParams as? WindowManager.LayoutParams)?.title == "ColorIsland" }

    private fun touchable() = island()?.layoutParams?.let { it as WindowManager.LayoutParams }
        ?.let { it.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0 } == true

    @Test
    fun `the overlay comes up, shows an event and leaves with the switch`() {
        val settings = ColorIslandRepositories.settingsRepository(app)
        val cards = ColorIslandRepositories.notificationRepository(app)
        runBlocking { settings.setEnabled(true); settings.setIdleTimeoutNever(true) }
        val service = Robolectric.buildService(ColorIslandOverlayService::class.java).create()
        pass(4_000) { island() != null }
        val view = island()
        assertNotNull("the island's window", view)
        val p = view!!.layoutParams as WindowManager.LayoutParams
        assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, p.type)
        assertTrue("nothing on it takes no touch", p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0)
        for (event in IslandEvent.entries) DemoEvents.show(app, cards, event, autoExpand = false, stays = true)
        pass(1_500) { p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0 }
        assertEquals("now it does", 0, p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        val notices = app.getSystemService(NotificationManager::class.java)
        assertTrue("no notification says that it runs", notices.activeNotifications.none { it.id == 8105 })
        // The phone sleeps: nothing may be left on the always-on display or on the screen that waits for a finger
        val power = app.getSystemService(PowerManager::class.java)
        shadowOf(power).setIsInteractive(false)
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        pass(1_000) { island() == null }
        assertEquals("asleep", null, island())
        shadowOf(power).setIsInteractive(true)
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        pass(1_000) { island() != null }
        assertNotNull("awake again", island())
        pass(1_500) { touchable() }
        assertTrue("with everything that was on it", touchable())
        DemoEvents.clearAll(cards, app)
        val brain = ColorIslandOverlayService::class.java.getDeclaredField("brain").apply { isAccessible = true }
            .get(service.get()) as IslandBrain
        for (event in IslandEvent.entries.filter { it != IslandEvent.FACE_UNLOCK && it != IslandEvent.NOTIFICATION }) {
            runBlocking { settings.setEventEnabled(event.id, true) }
            DemoEvents.show(app, cards, event, autoExpand = false, stays = true)
            pass(800) { brain.scene.value.stage == Stage.Capsule }
            brain.tap()
            assertEquals("$event opens", Stage.Card, brain.scene.value.stage)
            pass(260)
            DemoEvents.clear(cards, event, app)
            pass(800) { brain.scene.value.stage == Stage.Hidden }
            assertEquals("$event leaves", Stage.Hidden, brain.scene.value.stage)
        }
        sideways(service.get(), brain, cards)
        runBlocking { settings.setEnabled(false) }
        pass(4_000) { island() == null }
        assertEquals("switched off, no window is left", null, island())
        service.destroy()
    }

    /** On its side the island comes and goes with the status bar. */
    private fun sideways(service: ColorIslandOverlayService, brain: IslandBrain, cards: INotificationRepository) {
        @Suppress("UNCHECKED_CAST")
        val bar = ModuleLink::class.java.getDeclaredField("_bar").apply { isAccessible = true }.get(ModuleLink) as MutableStateFlow<Boolean?>
        val stage = { brain.scene.value.stage }
        DemoEvents.show(app, cards, IslandEvent.MUSIC, autoExpand = false, stays = true)
        pass(1_500) { stage() == Stage.Capsule }
        assertEquals("upright", Stage.Capsule, stage())
        try {
            bar.value = false
            RuntimeEnvironment.setQualifiers("+land")
            service.onConfigurationChanged(service.resources.configuration)
            pass(800) { stage() == Stage.Hidden }
            assertEquals("a game fills the screen", Stage.Hidden, stage())
            bar.value = true
            pass(800) { stage() == Stage.Capsule }
            assertEquals("the bar was swiped in", Stage.Capsule, stage())
            brain.hide()
            assertEquals(Stage.Dot, stage())
            brain.tap()
            pass(600)
            bar.value = false
            pass(400)
            assertEquals("somebody reads it", Stage.Card, stage())
            brain.close()
            pass(800) { stage() == Stage.Hidden }
            assertEquals("and it leaves with the bar", Stage.Hidden, stage())
        } finally {
            bar.value = null
            RuntimeEnvironment.setQualifiers("+port")
        }
        service.onConfigurationChanged(service.resources.configuration)
        pass(1_000) { stage() == Stage.Capsule }
        assertEquals("upright again", Stage.Capsule, stage())
        DemoEvents.clearAll(cards, app)
    }

    @Test
    fun `the app's own screen opens`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        pass(1_200)
        assertNotNull(activity.get().window.decorView)
        activity.pause().stop().destroy()
    }
}
