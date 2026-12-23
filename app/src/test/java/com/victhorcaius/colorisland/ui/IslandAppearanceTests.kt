/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.DeviceStates
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.ui.components.BatteryVisual
import com.victhorcaius.colorisland.ui.components.batteryVisualColor
import com.victhorcaius.colorisland.ui.components.resolveBatteryVisual
import com.victhorcaius.colorisland.ui.components.vivid
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryVisualTest {
    @Test
    fun batteryCategoryPriority() {
        assertEquals(BatteryVisual.PluggedIn, resolveBatteryVisual("battery_plugged_in", "Plugged in", 15f))
        assertEquals(BatteryVisual.PluggedOut, resolveBatteryVisual("battery_plugged_out", "Unplugged", 80f))
        assertEquals(BatteryVisual.Full, resolveBatteryVisual("battery_full", "Fully Charged", 100f))
        assertEquals(BatteryVisual.Low, resolveBatteryVisual("battery_low", "Low Battery", 15f))
        assertEquals(BatteryVisual.Saver, resolveBatteryVisual("battery_saver", "Battery Saver ON", 60f))

        assertEquals(BatteryVisual.PluggedOut, resolveBatteryVisual("battery_plugged_out", "Unplugged", 12f))

        assertEquals(BatteryVisual.Saver, resolveBatteryVisual(null, "Battery Saver ON", 60f))
        assertEquals(BatteryVisual.Low, resolveBatteryVisual(null, "Battery", 10f))
        assertEquals(BatteryVisual.PluggedIn, resolveBatteryVisual(null, "Battery", 60f))
    }

    @Test
    fun batteryColorContrast() {
        val user = Color(0xFF10B981)
        // PluggedIn and Full show the user's colour, brightened (see vividKeepsHueAndRaisesBrightness)
        assertEquals(vivid(user), batteryVisualColor(BatteryVisual.PluggedIn, user))
        assertEquals(vivid(user), batteryVisualColor(BatteryVisual.Full, user))
        assertNotEquals(user, batteryVisualColor(BatteryVisual.PluggedOut, user))
        assertNotEquals(user, batteryVisualColor(BatteryVisual.Low, user))
        assertNotEquals(user, batteryVisualColor(BatteryVisual.Saver, user))

        val dull = Color(0xFF10B981)
        val bright = vivid(dull)
        assertEquals(0.96f, maxOf(bright.red, bright.green, bright.blue), 0.01f)
        // same hue family: green still leads, blue is still above red
        assertTrue(bright.green > bright.blue && bright.blue > bright.red)
        // already bright stays bright; grey stays grey; alpha is kept
        assertEquals(1f, maxOf(vivid(Color.White).red, 0f), 0.001f)
        assertEquals(vivid(Color(0xFF808080)).red, vivid(Color(0xFF808080)).blue, 0.001f)
        // colour alpha is stored in 8 bits (0.5 becomes 128/255), so allow 1 step of rounding
        assertEquals(0.5f, vivid(dull.copy(alpha = 0.5f)).alpha, 0.005f)
    }
}

class CollapsedValueIsIconTest {
    private fun card(mode: IslandMode, category: String?, text: String = "", progress: Int = 0, progressMax: Int = 0) =
        IslandNotification(
            key = "k", packageName = "pkg", appName = "App", title = "Title", text = text, timeMillis = 0L,
            mode = mode, category = category, progress = progress, progressMax = progressMax
        )

    private val settings = ColorIslandSettings()

    @Test
    fun collapsedValueGlyph() {
        for (category in listOf("wifi", "wifi_disconnected", "vpn", "vpn_disconnected", "usb_connected",
            "usb_disconnected", "headphones_connected", "headphones_disconnected", DeviceStates.AIRPLANE_ON,
            DeviceStates.AIRPLANE_OFF, DeviceStates.RINGER_RING, DeviceStates.RINGER_VIBRATE,
            DeviceStates.RINGER_SILENT)) {
            assertFalse(category, collapsedValueIsIcon(card(IslandMode.Bluetooth, category), settings))
        }

        assertTrue(collapsedValueIsIcon(card(IslandMode.Bluetooth, "bluetooth"), settings))

        val buds = card(IslandMode.Bluetooth, "bluetooth", progress = 82, progressMax = 100)
        assertFalse(collapsedValueIsIcon(buds, ColorIslandSettings(showBluetoothBattery = true)))
        assertTrue(collapsedValueIsIcon(buds, ColorIslandSettings(showBluetoothBattery = false)))

        assertTrue(collapsedValueIsIcon(card(IslandMode.DownloadUpload, null), settings))
        assertFalse(collapsedValueIsIcon(card(IslandMode.Battery, "battery_plugged_in", "71%"), settings))
    }
}

class FaceIdShapesTest {






    private val u = 1.25f



    private fun xs(p: FloatArray) = p.filterIndexed { i, _ -> i % 2 == 0 }
    private fun ys(p: FloatArray) = p.filterIndexed { i, _ -> i % 2 == 1 }





















    // distance inward from the edge of a rounded rectangle
    private fun insideEdge(x: Float, y: Float, cx: Float, cy: Float, a: Float, b: Float, rad: Float): Float {
        val qx = abs(x - cx) - (a - rad)
        val qy = abs(y - cy) - (b - rad)
        val sd = hypot(maxOf(qx, 0f), maxOf(qy, 0f)) + minOf(maxOf(qx, qy), 0f) - rad
        return -sd
    }



    private val FACE_ID_ARC_SEGMENTS_FOR_TEST = 48



}

class IslandShellShapeTest {
    private val density = Density(1f)

    private fun rounded(radiusPx: Float, squareTop: Boolean, w: Float, h: Float): Outline.Rounded {
        val outline = islandShellShape(radiusPx, squareTop).createOutline(Size(w, h), LayoutDirection.Ltr, density)
        assertTrue(outline is Outline.Rounded)
        return outline as Outline.Rounded
    }

    @Test
    fun shellCornerClamping() {
        val roundedR = rounded(radiusPx = 10f, squareTop = false, w = 112f, h = 34f).roundRect
        assertEquals(10f, roundedR.topLeftCornerRadius.x, 0.001f)
        assertEquals(10f, roundedR.topRightCornerRadius.x, 0.001f)
        assertEquals(10f, roundedR.bottomLeftCornerRadius.x, 0.001f)
        assertEquals(10f, roundedR.bottomRightCornerRadius.x, 0.001f)

        val squareTopR = rounded(radiusPx = 22f, squareTop = true, w = 112f, h = 34f).roundRect
        assertEquals(0f, squareTopR.topLeftCornerRadius.x, 0.001f)
        assertEquals(0f, squareTopR.topRightCornerRadius.x, 0.001f)
        // not squeezed to half the height: only the bottom corners share the 34 px
        assertEquals(22f, squareTopR.bottomLeftCornerRadius.x, 0.001f)
        assertEquals(22f, squareTopR.bottomRightCornerRadius.x, 0.001f)

        val oversized = rounded(radiusPx = 22f, squareTop = false, w = 112f, h = 34f).roundRect
        assertEquals(17f, oversized.topLeftCornerRadius.x, 0.001f)
    }

    @Test
    fun shellCornerBounds() {
        val outline = islandShellShape(-4f, squareTop = false).createOutline(Size(50f, 30f), LayoutDirection.Ltr, density)
        // all corners 0: the shape reports a plain rectangle
        assertTrue(outline is Outline.Rectangle)

        val half = islandShellShape(20f, 0.5f).createOutline(Size(200f, 120f), LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(10f, half.roundRect.topLeftCornerRadius.x, 0.001f)
        assertEquals(10f, half.roundRect.topRightCornerRadius.x, 0.001f)
        assertEquals(20f, half.roundRect.bottomLeftCornerRadius.x, 0.001f)
        assertEquals(20f, half.roundRect.bottomRightCornerRadius.x, 0.001f)

        val over = islandShellShape(20f, 3f).createOutline(Size(200f, 120f), LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(20f, over.roundRect.topLeftCornerRadius.x, 0.001f)
        val under = islandShellShape(20f, -1f).createOutline(Size(200f, 120f), LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(0f, under.roundRect.topLeftCornerRadius.x, 0.001f)
    }

    @Test
    fun squeezedCornerTrueCircle() {
        // a 300x100 shell squeezed to 0.35 on both axes: 105x35 on screen, so the pill's radius caps at 17.5
        val size = Size(300f, 100f)
        val capped = squeezedCorner(40f, size, 0.35f, 0.35f)
        assertEquals(17.5f, capped.x * 0.35f, 0.001f)
        assertEquals(17.5f, capped.y * 0.35f, 0.001f)
        // a radius that fits is kept (and is a circle on screen even for unequal scales)
        val fits = squeezedCorner(10f, size, 0.4f, 0.5f)
        assertEquals(10f, fits.x * 0.4f, 0.001f)
        assertEquals(10f, fits.y * 0.5f, 0.001f)
        // unscaled: the plain half-height cap
        assertEquals(50f, squeezedCorner(80f, size, 1f, 1f).x, 0.001f)
    }
}
