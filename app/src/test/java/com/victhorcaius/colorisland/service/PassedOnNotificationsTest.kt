/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.app.Application
import android.app.Notification
import android.os.UserHandle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.victhorcaius.colorisland.data.ColorIslandNotificationRepository
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The system never binds the listener: everything has to arrive through system UI and stay. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PassedOnNotificationsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val repo = ColorIslandNotificationRepository()
    private lateinit var service: ColorIslandNotificationListenerService

    @Before
    fun setUp() {
        val built = Robolectric.buildService(ColorIslandNotificationListenerService::class.java)
        service = built.get()
        service.notificationRepository = repo
        service.repository = mockk<ColorIslandSettingsRepository>(relaxed = true) {
            every { settings } returns flowOf(ColorIslandSettings(enabled = true))
        }
        ListenerCare.relayed(true)
    }

    @After
    fun tearDown() {
        ListenerCare.relayed(false)
        service.onDestroy()
    }

    private fun idle(ms: Long) = repeat((ms / 50).toInt()) {
        ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
        Thread.sleep(2)
    }

    /** The service works on threads of its own: gives them as long as they need, up to three seconds. */
    private fun until(done: () -> Boolean) {
        repeat(150) {
            if (done()) return
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
    }

    private fun sbn(app: String, id: Int, build: Notification.Builder.() -> Unit = {}) = StatusBarNotification(
        app, app, id, null, 10_000 + id, 1, 0,
        Notification.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Ana")
            .setContentText("Hello").apply(build).build(),
        UserHandle.getUserHandleForUid(10_000 + id), System.currentTimeMillis()
    )

    private fun pass(sbn: StatusBarNotification, importance: Int = 4, wasThere: Boolean = false) =
        ColorIslandNotificationListenerService.passedOn(sbn, importance, mayBeHeard = true, wasThere = wasThere)

    private val cards: List<IslandNotification> get() = repo.notifications.value

    @Test
    fun `a message passed on becomes a card and stays`() {
        service.begin()
        val message = sbn("com.zing.zalo", 1)
        pass(message)
        until { cards.isNotEmpty() }
        assertEquals(listOf(message.key), cards.map { it.key })
        assertEquals("Ana", cards[0].title)
        assertTrue("its importance counts, so it may open", cards[0].isLoud)
        idle(40_000)
        assertEquals("nothing sweeps it away", 1, cards.size)
        ColorIslandNotificationListenerService.passedOnRemoval(message.key, NotificationListenerService.REASON_APP_CANCEL)
        until { cards.isEmpty() }
        assertTrue("gone with its notification", cards.isEmpty())
    }

    @Test
    fun `what came before the service was there is not lost`() {
        val message = sbn("com.zing.zalo", 2)
        pass(message)
        val gone = sbn("com.zing.zalo", 3)
        pass(gone)
        ColorIslandNotificationListenerService.passedOnRemoval(gone.key, NotificationListenerService.REASON_CANCEL)
        assertTrue(cards.isEmpty())
        service.begin()
        until { cards.isNotEmpty() }
        assertEquals(listOf(message.key), cards.map { it.key })
    }

    @Test
    fun `old messages from the shade are no news, a running timer is`() {
        service.begin()
        pass(sbn("com.zing.zalo", 4), wasThere = true)
        val timer = sbn("com.coloros.alarmclock", 5) {
            setCategory(Notification.CATEGORY_STOPWATCH).setUsesChronometer(true).setOngoing(true).setWhen(System.currentTimeMillis())
        }
        pass(timer, wasThere = true)
        until { cards.isNotEmpty() }
        assertEquals(listOf(timer.key), cards.map { it.key })
        assertTrue(cards[0].mode == IslandMode.Stopwatch || cards[0].mode == IslandMode.Timer)
        idle(5_000)
        assertEquals("an unbound listener reads an empty shade; that ends nothing", 1, cards.size)
    }
}
