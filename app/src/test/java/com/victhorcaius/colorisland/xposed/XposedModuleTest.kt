/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.xposed

import android.content.ComponentName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Root edition: the parts of the LSPosed module that need no hooked process. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 35], application = android.app.Application::class)
class XposedModuleTest {
    private val service = ComponentName(LinkContract.APP, LinkContract.OVERLAY_SERVICE)

    @Test
    fun otherAccessibilityServicesAreLeftAlone() {
        val other = "com.other/com.other.Service"
        val added = IslandGuard.with(other, service)
        assertEquals("$other:${service.flattenToString()}", added)
        assertTrue(IslandGuard.contains(added, service))
        assertEquals(added, IslandGuard.with(added, service))
        assertEquals(other, IslandGuard.without(added, service))
        assertEquals(service.flattenToString(), IslandGuard.with(null, service))
        assertEquals(service.flattenToString(), IslandGuard.with("null", service))
        assertFalse(IslandGuard.contains(other, service))
    }

    @Test
    fun onlyAskedStopsAreRefused() {
        assertTrue(SystemServerHook.asked(arrayOf<Any>("pkg", 10123, "from pid 4711")))
        assertFalse(SystemServerHook.asked(arrayOf<Any>("pkg", 10123, "from installPackageLI")))
        assertFalse(SystemServerHook.asked(arrayOf<Any>("pkg", 10123, true, "pkg removed")))
    }

    @Test
    fun moduleEntryExists() {
        val entry = File("src/main/assets/xposed_init").readText().trim()
        assertEquals(IslandHook::class.java.name, entry)
        assertEquals("com.victhorcaius.colorisland.service.ColorIslandOverlayService", LinkContract.OVERLAY_SERVICE)
        assertTrue(File("src/main/java/${LinkContract.OVERLAY_SERVICE.replace('.', '/')}.kt").exists())
    }
}
