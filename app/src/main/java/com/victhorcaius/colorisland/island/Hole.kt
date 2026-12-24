/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.ShellAccess
import com.victhorcaius.colorisland.util.quietly
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** The camera hole on the upright screen, in pixels of the resolution in use. */
data class Hole(val centreX: Float, val centreY: Float, val size: Float) {
    val top: Float get() = centreY - size / 2f
    val bottom: Float get() = centreY + size / 2f

    companion object {
        /** ColorOS keeps the exact place here ("left,top:right,bottom"); its own island and status bar read it too. */
        const val PROPERTY = "ro.oplus.display.screenhole.positon"

        /** [text] is in pixels of the panel, [nativeWidth] wide; the screen may be running at a lower resolution. */
        fun fromProperty(text: String?, screenWidth: Int, nativeWidth: Int): Hole? {
            val n = text?.trim()?.split(',', ':')?.map { it.trim().toFloatOrNull() ?: return null } ?: return null
            if (n.size < 4 || screenWidth <= 0) return null
            val scale = if (nativeWidth > 0) screenWidth / nativeWidth.toFloat() else 1f
            return fromBounds(n[0] * scale, n[1] * scale, n[2] * scale, n[3] * scale, screenWidth)
        }

        /**
         * What Android calls the cutout is often a box from the edge of the screen down past the lens: the lens is the
         * round part at its lower end.
         */
        fun fromCutout(left: Float, top: Float, right: Float, bottom: Float, screenWidth: Int): Hole? {
            val width = right - left
            val height = bottom - top
            if (width <= 0f || height <= 0f) return null
            val lensTop = if (top <= 1f && height > width * 1.08f) bottom - width else top
            return fromBounds(left, lensTop, right, bottom, screenWidth)
        }

        private fun fromBounds(left: Float, top: Float, right: Float, bottom: Float, screenWidth: Int): Hole? {
            val size = min(right - left, bottom - top)
            if (max(right - left, bottom - top) > size * 2.5f) return null
            val hole = Hole((left + right) / 2f, (top + bottom) / 2f, size)
            // A camera hole is a few millimetres wide and close to the upper edge; anything else is a misreading
            val sane = size >= screenWidth * 0.02f && size <= screenWidth * 0.16f &&
                hole.centreX in 0f..screenWidth.toFloat() && top >= 0f && hole.centreY < screenWidth * 0.25f
            return hole.takeIf { sane }
        }
    }
}

/** Finds the hole and remembers it: the exact place ColorOS knows, else what Android says, else a likely place. */
object HoleFinder {
    enum class Source { ColorOs, Cutout, Guess }

    data class Found(val hole: Hole, val source: Source)

    private const val TAG = "HoleFinder"
    private const val STORE = "hole"
    private const val KEY = "place"
    private const val MIDDLE = 0.2f

    private val _place = MutableStateFlow<String?>(null)

    /** The property's text once known, from whoever could read it. Only phones of one maker have it. */
    val place: StateFlow<String?> = _place

    fun restore(context: Context) {
        if (_place.value == null) _place.value = store(context).getString(KEY, null) ?: ownRead()
    }

    /** The shell has read it. */
    fun learn(context: Context, text: String?) {
        val clean = text?.trim().orEmpty()
        if (clean.isEmpty() || clean == _place.value || clean.split(',', ':').size < 4) return
        _place.value = clean
        store(context).edit().putString(KEY, clean).apply()
        AppLogRecorder.i(TAG, "hole $clean")
    }

    /** Asks the shell when nobody else has told yet. */
    suspend fun ask(context: Context) {
        if (_place.value != null || !ShellAccess.hasPermission()) return
        withContext(Dispatchers.IO) {
            ShellAccess.runShellForOutput("getprop ${Hole.PROPERTY}").onSuccess { learn(context, it) }
        }
    }

    fun find(context: Context, place: String?): Found {
        val display = quietly { context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) }
        val screenWidth = uprightWidth(context, display)
        Hole.fromProperty(place, screenWidth, nativeWidth(display) ?: screenWidth)?.let { return Found(it, Source.ColorOs) }
        // A lens in the corner is no place for an island: it goes to the middle then, as on a phone without one
        fromAndroid(display, screenWidth)?.takeIf { abs(it.centreX - screenWidth / 2f) < screenWidth * MIDDLE }?.let { return Found(it, Source.Cutout) }
        val density = context.resources.displayMetrics.density
        // Low enough for the capsule to have room above it
        return Found(Hole(screenWidth / 2f, max(statusBar(context, density) / 2f, 18f * density), 20f * density), Source.Guess)
    }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun statusBar(context: Context, density: Float): Float {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        val height = if (id > 0) context.resources.getDimensionPixelSize(id).toFloat() else 0f
        return height.coerceIn(24f * density, 60f * density)
    }

    private fun fromAndroid(display: Display?, screenWidth: Int): Hole? = quietly {
        val cutout = display?.cutout ?: return@quietly null
        val path = RectF()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) cutout.cutoutPath?.computeBounds(path, true)
        val box = cutout.boundingRects.filter { it.top <= 8 && !it.isEmpty }
            .minByOrNull { abs(it.exactCenterX() - screenWidth / 2f) } ?: return@quietly null
        val inside = RectF(box)
        val exact = !path.isEmpty && inside.intersect(path)
        val b = if (exact) inside else RectF(box)
        Hole.fromCutout(b.left, b.top, b.right, b.bottom, screenWidth)
    }

    private fun uprightWidth(context: Context, display: Display?): Int {
        val metrics = context.resources.displayMetrics
        val mode = display?.mode ?: return min(metrics.widthPixels, metrics.heightPixels)
        return quietly(min(metrics.widthPixels, metrics.heightPixels)) {
            @Suppress("DEPRECATION")
            android.util.DisplayMetrics().also { display.getRealMetrics(it) }.let { min(it.widthPixels, it.heightPixels) }
        }.takeIf { it > 0 } ?: min(mode.physicalWidth, mode.physicalHeight)
    }

    private fun nativeWidth(display: Display?): Int? =
        display?.supportedModes?.maxOfOrNull { min(it.physicalWidth, it.physicalHeight) }?.takeIf { it > 0 }

    @SuppressLint("PrivateApi")
    private fun ownRead(): String? = quietly {
        val value = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            .invoke(null, Hole.PROPERTY) as? String
        value?.takeIf { it.isNotBlank() }
    }

    private fun store(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
}

/** Sizes of the island, px, made from the hole and what the user changed about it. */
data class IslandFrame(
    val screenWidth: Float,
    val density: Float,
    val hole: Hole,
    /** What the user has set for the capsule, dp. ColorOS draws its own 104 to 167 wide and 30 high. */
    val wide: Float = 140f,
    val high: Float = 30f,
    /** Height of the status bar, 0 when it is not known. */
    val statusBar: Float = 0f,
    /** False on a screen that lies on its side: the camera is elsewhere then, and [hole] only the middle of the status bar. */
    val lens: Boolean = true,
    /** A card is never wider than on the upright screen. */
    val cardRoom: Float = screenWidth
) {
    val centreX: Float get() = hole.centreX
    val centreY: Float get() = hole.centreY

    /** Always taller than the hole, so that the black runs around the whole lens. */
    val capsuleHeight: Float = if (lens) max(high * density, hole.size + 2f * density) else hole.size

    /** Room the lens takes in the middle of the capsule. */
    val lensGap: Float = if (lens) hole.size + 8f * density else 14f * density

    /** The same for everything that is ever in it, so that it stands still while its contents come and go. */
    val capsuleWidth: Float = min(max(wide * density, capsuleHeight), screenWidth * 0.86f)

    /**
     * Middle of the capsule. It is around the lens, but one that is made very high would leave the screen at the top: it
     * grows downwards from there on.
     */
    val capsuleY: Float
        get() = centreY + if (lens) min(max(capsuleHeight / 2f + 2f * density - centreY, 0f), max((capsuleHeight - 44f * density) / 2f, 0f)) else 0f

    /** Room on either side of the lens. */
    val sideLimit: Float = max((capsuleWidth - lensGap) / 2f, 0f)

    /** On its side a screen is low: everything on a card is a little smaller, so that more of them fit in. */
    val cardScale: Float get() = if (lens) 1f else 0.86f

    /** An open card hangs 8 dp below the status bar and 16 dp from either side, as in ColorOS. */
    val cardWidth: Float = min(min(screenWidth, cardRoom) - 2f * 16f * density, 440f * density) * cardScale
    val cardLeft: Float get() = (screenWidth - cardWidth) / 2f

    /** Cards are in the middle of the screen, wherever the lens is. */
    val cardCentreX: Float get() = screenWidth / 2f
    val cardTop: Float get() = max(statusBar + 8f * density, max(capsuleY + capsuleHeight / 2f, hole.bottom) + 5f * density)
    val cardRadius: Float get() = 26f * density * cardScale

    /** Upper edge of the capsule, and of the tile an unlock opens. */
    val capsuleTop: Float get() = max(capsuleY - capsuleHeight / 2f, 3f * density)

    companion object {
        /**
         * The screen lies on its side: everything is around the middle of the status bar, [bar] high. The capsule is as high
         * as fits in there, and so is the round picture it folds up into.
         */
        fun sideways(screenWidth: Float, density: Float, bar: Float, wide: Int, high: Int, upright: Float): IslandFrame {
            val height = min((high - 2f) * density, max(bar - 3f * density, 20f * density))
            return IslandFrame(
                screenWidth, density, Hole(screenWidth / 2f, max(bar / 2f, height / 2f + 1.5f * density), height), wide.toFloat(), high.toFloat(), bar,
                lens = false, cardRoom = upright
            )
        }

        fun of(
            screenWidth: Float, density: Float, found: Hole, offsetXDp: Float, offsetYDp: Float, wide: Int, high: Int, statusBar: Float = 0f
        ) =
            IslandFrame(
                screenWidth, density,
                found.copy(centreX = found.centreX + offsetXDp * density, centreY = found.centreY + offsetYDp * density),
                wide.toFloat(), high.toFloat(), statusBar
            )
    }
}
