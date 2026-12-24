/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Turns so slow that a dot moves by less than its own size from one of these to the next. */
internal const val SLOW_BEATS = 30
internal const val BEATS = 60

/**
 * Calls [step] with the time in the first frame after the next of [rate] beats a second and returns that time; [last] is the
 * one before. In between nobody is woken: a capsule that plays music all day must not have the phone draw every frame there
 * is. All beats start from the same clock, so what runs side by side is drawn in the same frames. And they come evenly, which
 * a mere wait of so many milliseconds does not.
 */
internal suspend fun onBeat(rate: Int, last: Long, step: (Long) -> Unit): Long {
    val beat = 1_000_000_000L / rate
    val due = (last / beat + 1L) * beat
    // A beat that has been missed is left out
    val wait = due / 1_000_000L + 1L - SystemClock.uptimeMillis()
    if (wait > 0L) delay(wait)
    return withFrameNanos {
        step(it)
        it
    }
}

/** Seconds, running only while [run], [rate] times a second. */
@Composable
internal fun rememberSeconds(run: Boolean, rate: Int = SLOW_BEATS): () -> Float {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(run, rate) {
        if (!run) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val before = last
            last = onBeat(rate, last) { t += ((it - before) / 1e9f).coerceIn(0f, 0.1f) }
        }
    }
    return remember { { t } }
}

/**
 * A line that fills with light. Its head is white hot and, while [live], pulls a flame of [color] behind it: widest a
 * good way back, drawn together at the head.
 */
@Composable
internal fun GlowLine(share: Float, color: Color, live: Boolean, held: Boolean, modifier: Modifier = Modifier) {
    val effects = LocalEffects.current
    val seconds = rememberSeconds(live && effects && LocalAwake.current, BEATS)
    val glow by animateFloatAsState(if (live && effects && !held) 1f else 0f, tween(520), label = "glow")
    val thick by animateFloatAsState(if (held) 8f else 5f, spring(0.75f, 500f), label = "thick")
    Canvas(modifier.height(26.dp)) { glowLine(share.coerceIn(0f, 1f), color, glow, thick.dp.toPx(), seconds()) }
}

internal fun DrawScope.glowLine(share: Float, color: Color, glow: Float, thick: Float, t: Float) {
    val y = size.height / 2f
    val round = CornerRadius(thick / 2f)
    drawRoundRect(Color.White.copy(alpha = 0.17f), Offset(0f, y - thick / 2f), Size(size.width, thick), round)
    val head = (size.width * share).coerceAtLeast(thick)
    val light = lerp(color, Color.White, 0.30f)
    if (glow > 0.01f) {
        val beat = 0.86f + 0.14f * sin(t * 2.3f)
        val length = min(head * 0.98f, 104.dp.toPx() * (0.94f + 0.06f * sin(t * 1.7f + 1f)))
        val tall = 58.dp.toPx() * min(1f, length / 60.dp.toPx())
        flame(head, y, length, tall, light, glow * beat)
        flame(head, y, length * 0.9f, tall * 0.6f, lerp(light, Color.White, 0.45f), 0.8f * glow * beat)
    }
    drawRoundRect(
        Brush.horizontalGradient(
            0f to color, 0.55f to lerp(color, Color.White, 0.12f + 0.25f * glow), 1f to lerp(light, Color.White, 0.35f + 0.65f * glow),
            startX = 0f, endX = head
        ), Offset(0f, y - thick / 2f), Size(head, thick), round
    )
    // A gleam that runs up to the head now and then
    val run = (t / 2.8f) % 1f
    if (glow > 0.01f && head > 24.dp.toPx()) {
        val x = head * (run * 1.25f - 0.1f)
        val half = 22.dp.toPx()
        val from = (x - half).coerceIn(0f, head)
        val to = (x + half).coerceIn(0f, head)
        if (to > from) drawRoundRect(
            Brush.horizontalGradient(
                0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.75f * glow), 1f to Color.Transparent, startX = x - half, endX = x + half
            ), Offset(from, y - thick / 2f), Size(to - from, thick), round
        )
    }
}

private fun DrawScope.flame(head: Float, y: Float, length: Float, tall: Float, color: Color, alpha: Float) {
    if (length < 2f || tall < 2f) return
    drawImage(
        FlameShape, IntOffset.Zero, IntSize(FlameShape.width, FlameShape.height),
        IntOffset((head - length).roundToInt(), (y - tall / 2f).roundToInt()), IntSize(length.roundToInt(), tall.roundToInt()),
        alpha.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(color), blendMode = BlendMode.Plus
    )
}

/** The flame, once worked out and then only stretched and coloured: no blur has to run while it moves. */
private val FlameShape: ImageBitmap by lazy {
    val w = 128
    val h = 48
    val pixels = IntArray(w * h) { i ->
        val x = (i % w + 0.5f) / w
        val y = ((i / w + 0.5f) / h * 2f - 1f)
        val wide = 0.05f + 0.46f * (1f - x).pow(1.05f)
        val along = smooth(x / 0.62f) * (0.62f + 0.38f * x)
        // Fades to nothing before the border, or the picture's edge would show
        val a = exp(-(y / wide).pow(2)) * along * smooth((1f - kotlin.math.abs(y)) / 0.45f)
        ((a.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or 0xFFFFFF
    }
    android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal fun smooth(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
