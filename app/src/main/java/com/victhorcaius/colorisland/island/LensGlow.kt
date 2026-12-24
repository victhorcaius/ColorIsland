/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.SweepGradient
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.victhorcaius.colorisland.util.quietly
import kotlin.math.min

/** Where the lens of the front camera is on the screen as it is held now, window px. */
data class Eye(val x: Float, val y: Float, val size: Float)

/**
 * The front camera has been opened: a ray of light starts at the top of the lens and runs round it once, white hot at its
 * head and with a flame behind it as on the line of a song, and fine rays shine out where it passes. Then its tail burns
 * out slowly from where it began, and nothing is left.
 */
@Composable
internal fun LensGlow(on: Boolean, eye: Eye, density: Float) {
    val time = remember { Animatable(0f) }
    val there = remember { Animatable(0f) }
    LaunchedEffect(on) {
        if (on) {
            time.snapTo(0f)
            there.snapTo(1f)
            time.animateTo(TOTAL_S, tween((TOTAL_S * 1000).toInt(), easing = LinearEasing))
        } else there.animateTo(0f, tween(240))
    }
    val shown by remember { derivedStateOf { there.value > 0f && time.value < TOTAL_S } }
    // A graphics driver that does not take the light leaves the lens dark, nothing more
    val light = remember { quietly { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LensLight() else LensRing() } }
    if (!shown || light == null) return
    Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { light.draw(it.nativeCanvas, eye, density, time.value, there.value) } }
}

private interface LensRay {
    fun draw(canvas: Canvas, eye: Eye, density: Float, t: Float, there: Float)
}

/** Before Android 13: the same ray without its flame, as a ring that is bright at its head. */
private class LensRing : LensRay {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val turn = Matrix()

    override fun draw(canvas: Canvas, eye: Eye, density: Float, t: Float, there: Float) {
        val head = Run.transform((t / ROUND_S).coerceIn(0f, 1f))
        val tail = min(Burn.transform(((t - BURN_AT_S) / (TOTAL_S - 0.2f - BURN_AT_S)).coerceIn(0f, 1f)), head)
        if (head - tail < 0.004f) return
        val fade = there * smooth(t / 0.1f) * (1f - smooth((t - (TOTAL_S - 0.7f)) / 0.7f))
        val clear = Color.argb(0, 255, 255, 255)
        turn.setRotate(-90f, eye.x, eye.y)
        paint.shader = SweepGradient(eye.x, eye.y, intArrayOf(clear, Color.argb(90, 214, 230, 255), Color.WHITE), floatArrayOf(tail, tail + (head - tail) * 0.4f, head))
            .apply { setLocalMatrix(turn) }
        for ((width, seen) in listOf(5f to 0.16f, 3f to 0.30f, 1.3f to 1f)) {
            val r = eye.size / 2f + (0.4f + width / 2f) * density
            paint.strokeWidth = width * density
            paint.alpha = (255 * seen * fade).toInt()
            canvas.drawArc(eye.x - r, eye.y - r, eye.x + r, eye.y + r, tail * 360f - 90f, (head - tail) * 360f, false, paint)
        }
    }
}

/** Worked out for each dot by the graphics chip: how far it is from the lens, and how long ago the head went by. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LensLight : LensRay {
    private val shader = RuntimeShader(LIGHT)
    private val paint = Paint().apply { blendMode = BlendMode.PLUS }

    override fun draw(canvas: Canvas, eye: Eye, density: Float, t: Float, there: Float) {
        if (!canvas.isHardwareAccelerated) return
        val head = Run.transform((t / ROUND_S).coerceIn(0f, 1f))
        val tail = Burn.transform(((t - BURN_AT_S) / (TOTAL_S - 0.2f - BURN_AT_S)).coerceIn(0f, 1f))
        shader.setFloatUniform("centre", eye.x, eye.y)
        shader.setFloatUniform("edge", eye.size / 2f)
        shader.setFloatUniform("dp", density)
        shader.setFloatUniform("head", head)
        shader.setFloatUniform("tail", min(tail, head))
        // Back at the top the head goes out, and what is left of the trail ends softly there
        shader.setFloatUniform("spark", smooth(t / 0.16f) * (1f - smooth((t - ROUND_S * 0.94f) / 0.6f)))
        shader.setFloatUniform("soft", smooth((t - ROUND_S * 0.94f) / 0.6f))
        shader.setFloatUniform("fade", there * smooth(t / 0.1f) * (1f - smooth((t - (TOTAL_S - 0.7f)) / 0.7f)))
        shader.setFloatUniform("time", t)
        paint.shader = shader
        val reach = eye.size / 2f + REACH_DP * density
        canvas.drawRect(eye.x - reach, eye.y - reach, eye.x + reach, eye.y + reach, paint)
    }
}

private const val LIGHT = """
uniform float2 centre;
uniform float edge;
uniform float dp;
uniform float head;
uniform float tail;
uniform float spark;
uniform float soft;
uniform float fade;
uniform float time;

half4 main(float2 p) {
    float2 d = p - centre;
    float far = (length(d) - edge) / dp;
    if (far < -1.5 || far > 25.0) return half4(0.0);
    float a = atan(d.x, -d.y) / 6.2831853;
    if (a < 0.0) a += 1.0;
    float span = max(head - tail, 0.0005);
    float u = (a - tail) / span;
    float along = smoothstep(0.0, 0.35, u) * (1.0 - smoothstep(1.0, 1.0 + 0.010 / span, u));
    along *= 1.0 - soft * smoothstep(1.0 - 0.16 / max(span, 0.16), 1.0, u);
    along *= mix(1.0, smoothstep(0.01, 0.14, head - tail), soft);
    float v = clamp(u, 0.0, 1.0);
    float bright = along * (0.22 + 0.78 * v * v);
    // The flame of the song's line, bent round: widest a good way behind the head, drawn together at it
    float wide = 0.9 + 4.4 * smoothstep(0.05, 0.60, v) * (1.0 - 0.72 * smoothstep(0.68, 1.0, v) * (1.0 - soft));
    float from = smoothstep(-1.0, 0.7, far);
    float line = exp(-pow((far - 1.0) / 0.80, 2.0));
    float glow = from * exp(-max(far - 0.8, 0.0) / wide);
    // Fine rays that shine out behind it
    float turn = a * 6.2831853;
    float k = 0.5 + 0.5 * sin(turn * 31.0 + 2.2 * sin(turn * 4.0 + 0.8));
    float m = 0.5 + 0.5 * sin(turn * 47.0 + 1.3 + 2.8 * sin(turn * 3.0 - time * 0.5));
    float raySize = 3.6 + 3.4 * (0.5 + 0.5 * sin(turn * 7.0 + 1.9));
    float rays = (0.75 * pow(k, 6.0) + 0.60 * pow(m, 9.0)) * smoothstep(0.4, 3.0, far) * exp(-max(far, 0.0) / raySize);
    float at = head * 6.2831853;
    float2 tip = centre + (edge + 1.1 * dp) * float2(sin(at), -cos(at));
    float near = length(p - tip) / dp;
    float star = spark * from * (1.10 * exp(-near * near / 2.4) + 0.40 * exp(-near / 2.6));
    float light = fade * (bright * (0.95 * line + 0.40 * glow + 0.46 * rays) + star);
    // Fades out before the edge of what is drawn
    light *= 1.0 - smoothstep(17.0, 25.0, far);
    float alpha = clamp(light, 0.0, 1.0);
    half3 colour = mix(half3(0.80, 0.89, 1.0), half3(1.0), half(smoothstep(0.10, 0.65, alpha)));
    return half4(colour * half(alpha), half(alpha));
}
"""

/** Quick away from the top, gentle on the way back to it. */
private val Run = CubicBezierEasing(0.42f, 0.02f, 0.28f, 1f)
private val Burn = CubicBezierEasing(0.40f, 0f, 0.50f, 1f)
private const val REACH_DP = 26f
private const val ROUND_S = 1.6f
private const val BURN_AT_S = 1.2f
private const val TOTAL_S = 3.4f
