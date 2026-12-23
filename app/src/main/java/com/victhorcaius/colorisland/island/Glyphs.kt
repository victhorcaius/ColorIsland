/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** An hourglass with blue sand; [left] of it is still in the upper half. */
@Composable
internal fun Hourglass(left: Float, running: Boolean, size: Dp) {
    val seconds = rememberSeconds(running && LocalAwake.current)
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        val body = Path().apply {
            moveTo(0.26f * s, 0.14f * s)
            cubicTo(0.26f * s, 0.36f * s, 0.455f * s, 0.40f * s, 0.455f * s, 0.50f * s)
            cubicTo(0.455f * s, 0.60f * s, 0.26f * s, 0.64f * s, 0.26f * s, 0.86f * s)
            lineTo(0.74f * s, 0.86f * s)
            cubicTo(0.74f * s, 0.64f * s, 0.545f * s, 0.60f * s, 0.545f * s, 0.50f * s)
            cubicTo(0.545f * s, 0.40f * s, 0.74f * s, 0.36f * s, 0.74f * s, 0.14f * s)
            close()
        }
        drawPath(body, Brush.verticalGradient(listOf(Color(0x66CFE6FF), Color(0x403D8BFF))))
        val sand = Brush.verticalGradient(listOf(Color(0xFF7CC0FF), Color(0xFF1F7BFF)))
        clipPath(body) {
            val share = left.coerceIn(0f, 1f)
            val top = 0.18f + 0.30f * (1f - share)
            drawRect(sand, p(0f, top), Size(s, (0.50f - top) * s))
            val heap = 0.86f - 0.05f - 0.24f * (1f - share)
            drawRect(sand, p(0f, heap), Size(s, (0.88f - heap) * s))
            if (running) {
                val drip = 0.012f * sin(seconds() * 9f)
                drawLine(Color(0xFF5AAEFF), p(0.5f + drip * 0.3f, 0.48f), p(0.5f, heap), 0.035f * s, StrokeCap.Round)
            }
        }
        for (y in listOf(0.12f, 0.88f)) drawLine(Color(0xFFF2F6FF), p(0.22f, y), p(0.78f, y), 0.085f * s, StrokeCap.Round)
    }
}

/** A stopwatch whose hand goes round once a minute. */
@Composable
internal fun StopwatchDial(ms: Long, size: Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val c = Offset(0.5f * s, 0.55f * s)
        val r = 0.36f * s
        val blue = Brush.verticalGradient(listOf(Color(0xFF86C4FF), Color(0xFF2A7DFF)))
        drawLine(Color(0xFFBFDDFF), Offset(0.5f * s, 0.05f * s), Offset(0.5f * s, 0.16f * s), 0.09f * s, StrokeCap.Round)
        drawLine(Color(0xFF6FB2FF), Offset(0.80f * s, 0.20f * s), Offset(0.85f * s, 0.25f * s), 0.07f * s, StrokeCap.Round)
        drawCircle(Color(0x332A7DFF), r, c)
        drawCircle(blue, r, c, style = Stroke(0.075f * s))
        val a = (ms % 60_000L) / 60_000f * 2f * PI.toFloat()
        drawLine(Color.White, c, Offset(c.x + sin(a) * r * 0.62f, c.y - cos(a) * r * 0.62f), 0.07f * s, StrokeCap.Round)
        drawCircle(Color.White, 0.055f * s, c)
    }
}

/** What the microphone hears runs up to a red line. */
@Composable
internal fun VoiceWave(running: Boolean, size: DpSize) {
    val seconds = rememberSeconds(running && LocalAwake.current)
    val level by animateFloatAsState(if (running) 1f else 0.35f, tween(260), label = "voice")
    Canvas(Modifier.size(size)) {
        val step = this.size.width / 9.5f
        val w = step * 0.42f
        val mid = this.size.height / 2f
        val at = this.size.width * 0.74f
        val move = seconds() * 3.2f
        val first = move.toInt()
        for (i in 0..7) {
            val n = first - i
            val x = at - step * 0.9f - (i + (move - first)) * step
            if (x < -w) continue
            val loud = 0.30f + 0.70f * abs(sin(n * 1.7f) * cos(n * 0.61f + 1f))
            val h = (this.size.height * loud * level).coerceAtLeast(w)
            val edge = ((x + step) / (step * 1.6f)).coerceIn(0f, 1f)
            drawRoundRect(Color.White.copy(alpha = 0.95f * edge), Offset(x, mid - h / 2f), Size(w, h), CornerRadius(w / 2f))
        }
        val line = Rect(at - w * 0.35f, 0f, at + w * 0.35f, this.size.height)
        drawRoundRect(Ink.Red, line.topLeft, line.size, CornerRadius(w))
        for (i in 1..2) drawCircle(Color.White.copy(alpha = 0.4f), w * 0.42f, Offset(at + step * i, mid))
    }
}

/** Rings of sound over a small speaker. */
internal val OutputGlyph: ImageVector by lazy {
    ImageVector.Builder("output", 24.dp, 24.dp, 24f, 24f).apply {
        fun ring(r: Float, open: Float) {
            // An arc that is open at the bottom, [open] radians to either side
            val x = r * sin(open)
            val y = r * cos(open)
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.75f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f - x, 11.5f + y)
                arcTo(r, r, 0f, true, true, 12f + x, 11.5f + y)
            }
        }
        ring(9.4f, 0.62f)
        ring(5.6f, 0.75f)
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 9.6f)
            arcTo(1.9f, 1.9f, 0f, true, true, 11.99f, 9.6f)
            close()
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 15.6f)
            curveTo(12.5f, 15.6f, 16.4f, 20f, 16.4f, 20.7f)
            curveTo(16.4f, 21.3f, 16f, 21.6f, 15.4f, 21.6f)
            lineTo(8.6f, 21.6f)
            curveTo(8f, 21.6f, 7.6f, 21.3f, 7.6f, 20.7f)
            curveTo(7.6f, 20f, 11.5f, 15.6f, 12f, 15.6f)
            close()
        }
    }.build()
}
