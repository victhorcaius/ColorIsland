/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.quietly
import java.util.function.Consumer

/** A piece of the screen that shows what lies behind the window, blurred. */
internal interface GlassPane {
    /** [strength] is how much it blurs, [seen] how much of it is there. */
    fun draw(canvas: Canvas, e: Extent, strength: Float, seen: Float = 1f)
}

internal interface GlassMaker {
    /** False on a phone, or in a battery saver, that does not blur behind windows. */
    val blurs: Boolean
    fun pane(): GlassPane?
}

internal val LocalGlass = staticCompositionLocalOf<GlassMaker> { NoGlass }

/** False: no glass, no light and no blur, only black. */
internal val LocalEffects = staticCompositionLocalOf { true }

internal object NoGlass : GlassMaker {
    override val blurs = false
    override fun pane(): GlassPane? = null
}

/**
 * Blur by the system's own compositor. ColorOS makes its cards of a background blur with a material of its own; when the
 * phone has that, the cards here are made of the same, else of Android's plain blur. Neither maker is public. Without
 * them, or while the system does not blur, cards are simply darker.
 */
internal class WindowGlass(private val host: View) : GlassMaker {
    private var allowed by mutableStateOf(false)
    private var broken by mutableStateOf(false)
    override val blurs: Boolean get() = allowed && !broken

    private val manager = host.context.getSystemService(WindowManager::class.java)
    private val listener = Consumer<Boolean> { allowed = it }

    fun attach() {
        // Before Android 12 no window could blur what is behind it
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) quietly { manager.addCrossWindowBlurEnabledListener(host.context.mainExecutor, listener) }
    }

    fun detach() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) quietly { manager.removeCrossWindowBlurEnabledListener(listener) }
        allowed = false
    }

    override fun pane(): GlassPane? {
        if (!blurs) return null
        return try {
            quietly { colorOs() } ?: plain()
        } catch (e: Throwable) {
            AppLogRecorder.w(TAG, "no blur behind the cards: $e")
            broken = true
            null
        }
    }

    private fun plain(): GlassPane? {
        val root = View::class.java.getDeclaredMethod("getViewRootImpl").invoke(host) ?: return null
        return Pane(root.javaClass.getDeclaredMethod("createBackgroundBlurDrawable").invoke(root) as Drawable, PLAIN_BLUR_PX)
    }

    private fun colorOs(): GlassPane? {
        val maker = Class.forName("com.oplus.view.ViewRootManager").getConstructor(View::class.java).newInstance(host)
        val drawable = maker.javaClass.getMethod("getBackgroundBlurDrawable").invoke(maker) as? Drawable ?: return null
        val type = Class.forName("com.oplus.graphics.OplusBlurParam")
        val material = type.getConstructor().newInstance()
        val int = Int::class.javaPrimitiveType
        val floats = FloatArray(0).javaClass
        type.getMethod("setBlurType", int).invoke(material, 2)
        type.getMethod("setMaterialParams", int, floats, floats).invoke(material, 4, BLEND, MIX)
        maker.javaClass.getMethod("setBlurParams", type).invoke(maker, material)
        return Pane(drawable, COLOR_OS_BLUR_PX)
    }

    private class Pane(private val drawable: Drawable, private val blur: Float) : GlassPane {
        private val radius = drawable.javaClass.getMethod("setBlurRadius", Int::class.javaPrimitiveType)
        private val corner = drawable.javaClass.getMethod("setCornerRadius", Float::class.javaPrimitiveType)
        private var lastRadius = 0
        private var lastCorner = -1f

        override fun draw(canvas: Canvas, e: Extent, strength: Float, seen: Float) {
            if (!canvas.isHardwareAccelerated || strength * seen < 0.01f) return
            quietly {
                // Always the same: what is blurred alike is blurred only once by the system, however many cards there are
                val wanted = blur.toInt()
                if (wanted != lastRadius) radius.invoke(drawable, wanted)
                if (e.radius != lastCorner) corner.invoke(drawable, e.radius)
                lastRadius = wanted
                lastCorner = e.radius
                drawable.alpha = (255 * strength * seen).toInt().coerceIn(0, 255)
                drawable.setBounds(e.left.toInt(), e.top.toInt(), e.right.toInt(), e.bottom.toInt())
                drawable.draw(canvas)
            }
        }
    }

    private companion object {
        const val TAG = "WindowGlass"
        const val PLAIN_BLUR_PX = 84f

        /** ColorOS counts differently: its cards ask for this much. */
        const val COLOR_OS_BLUR_PX = 540f

        /** The material of its cards; they are mixed with more grey, here the black above it does that. */
        val BLEND = floatArrayOf(0.345f, 0.345f, 0.345f, 1f)
        val MIX = floatArrayOf(0.10f, 0.10f, 0.11f, 0.42f)
    }
}

/** Where a finger touches a card, and how much light it has made so far. */
internal class Light(val at: Offset, val strength: Float)

/** How much black is left at each height of a card: solid behind the title, almost gone at the lower edge. */
private val BlurredBlack = listOf(0f to 1f, 0.30f to 1f, 0.48f to 0.95f, 0.66f to 0.82f, 0.84f to 0.62f, 1f to 0.46f)

/** Nothing blurs what is behind, so it must not be seen well enough to disturb. */
private val PlainBlack = listOf(0f to 1f, 0.40f to 1f, 0.70f to 0.965f, 1f to 0.90f)

/** The colours of a card of one size. A card that keeps its size makes them once. */
internal class GlassPaint(e: Extent, clear: Float, blurred: Boolean, tint: Color) {
    val black = Brush.verticalGradient(
        *(if (blurred) BlurredBlack else PlainBlack).map { (y, a) -> y to Color.Black.copy(alpha = 1f + (a - 1f) * clear) }.toTypedArray(),
        startY = e.top, endY = e.bottom
    )

    /** The colour of the event rises from below. */
    val colour = Brush.verticalGradient(
        0.45f to Color.Transparent, 1f to tint.copy(alpha = 0.17f * clear), startY = e.top, endY = e.bottom
    )
    val rim = lerp(tint, Color.White, 0.72f).let { edge ->
        Brush.verticalGradient(
            0f to edge.copy(alpha = 0.07f * clear), 0.45f to edge.copy(alpha = 0.10f * clear), 0.8f to edge.copy(alpha = 0.22f * clear),
            1f to edge.copy(alpha = 0.55f * clear), startY = e.top, endY = e.bottom
        )
    }
}

/**
 * The body of a card. [clear] 0 is the pure black of the capsule, 1 is the glass of an open card: black at the top, and
 * further down more and more of what lies behind, with a bright edge below.
 */
internal fun DrawScope.glassBody(e: Extent, clear: Float, pane: GlassPane?, tint: Color, light: Light?) {
    if (clear <= 0.001f) return drawRoundRect(Ink.Body, Offset(e.left, e.top), Size(e.width, e.height), CornerRadius(e.radius))
    glassBody(e, clear, pane, GlassPaint(e, clear, pane != null, tint), light)
}

/** The system draws the blur outside of the canvas, where no layer fades it: it has to be told how much is [seen]. */
internal fun DrawScope.glassBody(e: Extent, clear: Float, pane: GlassPane?, paint: GlassPaint, light: Light?, seen: Float = 1f) {
    val at = Offset(e.left, e.top)
    val size = Size(e.width, e.height)
    val corner = CornerRadius(e.radius)
    if (pane != null) drawIntoCanvas { pane.draw(it.nativeCanvas, e, clear, seen) }
    drawRoundRect(paint.black, at, size, corner)
    drawRoundRect(paint.colour, at, size, corner)
    if (light != null && light.strength > 0.01f) {
        val reach = 150.dp.toPx()
        drawRoundRect(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.24f * light.strength), 0.35f to Color.White.copy(alpha = 0.13f * light.strength),
                1f to Color.Transparent, center = light.at, radius = reach
            ), at, size, corner, blendMode = BlendMode.Plus
        )
    }
    rim(e, paint.rim, light)
}

/** A card without effects: black, with a thin edge that keeps it apart from a dark screen and from the next card. */
internal fun DrawScope.blackBody(e: Extent, clear: Float) {
    drawRoundRect(Ink.Body, Offset(e.left, e.top), Size(e.width, e.height), CornerRadius(e.radius))
    if (clear <= 0.01f) return
    val w = 1.dp.toPx()
    drawRoundRect(
        Color.White.copy(alpha = 0.14f * clear), Offset(e.left + w / 2f, e.top + w / 2f), Size(e.width - w, e.height - w),
        CornerRadius((e.radius - w / 2f).coerceAtLeast(0f)), Stroke(w)
    )
}

internal fun DrawScope.rim(e: Extent, edge: Brush, light: Light?, reach: Float = 120.dp.toPx()) {
    val w = 1.1.dp.toPx()
    val at = Offset(e.left + w / 2f, e.top + w / 2f)
    val size = Size(e.width - w, e.height - w)
    val corner = CornerRadius((e.radius - w / 2f).coerceAtLeast(0f))
    drawRoundRect(edge, at, size, corner, style = Stroke(w))
    if (light == null || light.strength <= 0.01f) return
    drawRoundRect(
        Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.75f * light.strength), 1f to Color.Transparent, center = light.at, radius = reach
        ), at, size, corner, style = Stroke(w), blendMode = BlendMode.Plus
    )
}
