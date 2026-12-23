/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.victhorcaius.colorisland.util.AppComponents
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OverlayCareTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val mine = "${app.packageName}/${AppComponents.OVERLAY_SERVICE}"
    private val other = "com.other/com.other.Reader"

    private fun list() = Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()

    @After
    fun over() = OverlayCare.connected(true)

    @Test
    fun `a service the system has let go is switched off and on, and nobody else's`() {
        shadowOf(app).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "$mine:$other")
        OverlayCare.connected(false)
        OverlayCare.start(app) { true }
        var seenOff = false
        val until = System.nanoTime() + 9_000_000_000L
        while (System.nanoTime() < until) {
            val now = list()
            assertTrue("the other one is never touched", other in now)
            if (mine !in now) seenOff = true
            if (seenOff && mine in now) break
            Thread.sleep(20)
        }
        assertTrue("it was off for a moment", seenOff)
        assertEquals("$other:$mine", list())
    }

    @Test
    fun `the shell does the same and gives the right for the next time`() {
        val component = ComponentName(app.packageName, AppComponents.OVERLAY_SERVICE)
        assertEquals(listOf(other), OverlayCare.others("$mine:$other:null", component))
        assertEquals(emptyList<String>(), OverlayCare.others(null, component))
        val alone = OverlayCare.command("p", "", mine)
        assertTrue(alone.startsWith("settings delete secure enabled_accessibility_services; sleep"))
        assertTrue(alone.contains("settings put secure enabled_accessibility_services '$mine'; settings put secure accessibility_enabled 1"))
        assertTrue(OverlayCare.command("p", other, "$other:$mine").startsWith("settings put secure enabled_accessibility_services '$other'; "))
    }
}
