/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.CameraDot
import com.victhorcaius.colorisland.model.CutoutArea
import com.victhorcaius.colorisland.util.SystemAnimScale
import com.victhorcaius.colorisland.util.UnlockScan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The unlock animation: a rounded square drops out of the camera, a face in a frame turns into a spinning ring and the
// ring closes around a tick. A fingerprint draws itself and closes the same way. All shapes are drawn here

private const val SQUARE_DP = 112f
private const val SQUARE_CORNER_DP = 36f

/** How far above the camera hole the square begins. */
private const val SQUARE_ABOVE_DP = 6f
private const val GLYPH_DOWN_DP = 3f
private const val STROKE_DP = 3.2f

private const val FRAME_HALF = 22f
private const val FRAME_CORNER = 13f
private const val FRAME_PART = 0.52f
private const val RING_PART = 0.72f
private const val SEGMENT_STEPS = 20

private const val GLYPH_IN_MS = 240
private const val LOOK_MS = 260L
private const val TO_RING_MS = 320
private const val SPIN_TURN_MS = 1100f
private const val TILT_MS = 900f
private const val MIN_SPIN_MS = 380L
private const val CLOSE_RING_MS = 260
private const val TICK_MS = 260
private const val HOLD_MS = 420L
private const val FINGER_DRAW_MS = 340
private const val FINGER_BEAT_MS = 90L
private const val SHAKE_MS = 420
private const val SHAKE_DP = 6f
private const val SHAKE_CYCLES = 3
private const val SHUT_MS = 300
private const val GLYPH_OUT_MS = 130

/** ColorOS gives up looking for a face before this. */
private const val LOOK_LIMIT_MS = 6_000L

private val MatchGreen = Color(0xFF34D16A)
private val Settle = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)

private class UnlockAnims {
    /** 0 = the camera hole, 1 = the square. */
    val open = Animatable(0f)
    val glyph = Animatable(0f)

    /** 0 = the frame with the face, 1 = the ring. */
    val ring = Animatable(0f)

    /** 0 = open, spinning segments, 1 = one closed circle. */
    val closed = Animatable(0f)
    val tick = Animatable(0f)
    val shake = Animatable(0f)

    /** How much of the fingerprint is drawn, and how far it has given way to the ring. */
    val finger = Animatable(0f)
    val fingerOut = Animatable(0f)
    val spinMs = mutableFloatStateOf(0f)

    suspend fun resetGlyph() {
        for (a in listOf(glyph, ring, closed, tick, shake, finger, fingerOut)) a.snapTo(0f)
        spinMs.floatValue = 0f
    }
}

/** Drawn over everything else, and nothing at all while nobody unlocks the phone. */
@Composable
internal fun BoxScope.UnlockLayer(settings: ColorIslandSettings, isLandscape: Boolean) {
    val state by UnlockScan.state.collectAsState()
    val anims = remember { UnlockAnims() }
    LaunchedEffect(state.session) {
        if (!state.active) return@LaunchedEffect
        // Sideways the camera is at an edge, and a phone is hardly ever unlocked that way
        if (isLandscape || UnlockScan.stale(state)) UnlockScan.finish(state.session)
        else play(anims, state.session, state.kind)
    }
    if (!state.active || isLandscape) return
    val hole = rememberCameraCutoutArea(settings, isLandscape = false, withNotchHole = true, assumeCentre = true)
    val circle = remember(hole) { CameraDot.circle(hole ?: CutoutArea(0f, 12f, 24f, 24f), 0f) }
    val finger = state.kind == UnlockScan.Kind.Finger
    val windowTop = settings.yOffset
    val paths = remember { UnlockPaths() }
    Canvas(Modifier.fillMaxSize()) { drawUnlock(anims, paths, circle, windowTop, finger) }
}

private suspend fun play(a: UnlockAnims, session: Int, kind: UnlockScan.Kind) {
    try {
        if (SystemAnimScale.animationsOff()) return
        // A finger that takes over from a face scan finds the square already open
        a.resetGlyph()
        coroutineScope {
            val opening = launch { a.open.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 300f)) }
            val clock = launch { runClock(a) }
            if (kind == UnlockScan.Kind.Face) playFace(a, session) else playFinger(a, session)
            opening.cancel()
            launch { a.glyph.animateTo(0f, tween(GLYPH_OUT_MS, easing = LinearEasing)) }
            a.open.animateTo(0f, tween(SHUT_MS, easing = FastOutSlowInEasing))
            clock.cancel()
        }
    } finally {
        UnlockScan.finish(session)
    }
}

private suspend fun runClock(a: UnlockAnims) {
    var last = withFrameNanos { it }
    while (true) {
        withFrameNanos { now ->
            a.spinMs.floatValue += (now - last) / 1_000_000f
            last = now
        }
    }
}

private suspend fun CoroutineScope.playFace(a: UnlockAnims, session: Int) {
    delay(70)
    a.glyph.animateTo(1f, tween(GLYPH_IN_MS, easing = Settle))
    delay(LOOK_MS)
    val turning = launch { a.ring.animateTo(1f, tween(TO_RING_MS, easing = FastOutSlowInEasing)) }
    val answer = withTimeoutOrNull(LOOK_LIMIT_MS) {
        UnlockScan.state.first { it.session != session || it.verdict != UnlockScan.Verdict.None }.verdict
    }
    turning.join()
    when (answer) {
        UnlockScan.Verdict.Match -> {
            delay(MIN_SPIN_MS)
            closeWithTick(a)
        }
        UnlockScan.Verdict.Fail -> {
            a.ring.animateTo(0f, tween(TO_RING_MS, easing = FastOutSlowInEasing))
            a.shake.animateTo(1f, tween(SHAKE_MS, easing = LinearEasing))
            delay(HOLD_MS / 2)
        }
        else -> Unit
    }
}

private suspend fun CoroutineScope.playFinger(a: UnlockAnims, session: Int) {
    delay(60)
    launch { a.glyph.animateTo(1f, tween(GLYPH_IN_MS, easing = Settle)) }
    a.finger.animateTo(1f, tween(FINGER_DRAW_MS, easing = FastOutSlowInEasing))
    val answer = withTimeoutOrNull(LOOK_LIMIT_MS) {
        UnlockScan.state.first { it.session != session || it.verdict != UnlockScan.Verdict.None }.verdict
    }
    delay(FINGER_BEAT_MS)
    if (answer == UnlockScan.Verdict.Match) {
        a.ring.snapTo(1f)
        launch { a.fingerOut.animateTo(1f, tween(CLOSE_RING_MS, easing = FastOutSlowInEasing)) }
        closeWithTick(a)
    } else if (answer == UnlockScan.Verdict.Fail) {
        a.shake.animateTo(1f, tween(SHAKE_MS, easing = LinearEasing))
        delay(HOLD_MS / 2)
    }
}

private suspend fun CoroutineScope.closeWithTick(a: UnlockAnims) {
    val closing = launch { a.closed.animateTo(1f, tween(CLOSE_RING_MS, easing = FastOutSlowInEasing)) }
    delay(CLOSE_RING_MS / 2L)
    a.tick.animateTo(1f, tween(TICK_MS, easing = Settle))
    closing.join()
    delay(HOLD_MS)
}

// ---- drawing, in dp around the middle of the square

private class UnlockPaths {
    val segment = Path()
    val trimmed = Path()
    val measure = PathMeasure()
    val tick = Path().apply {
        moveTo(-9.4f, 0.8f)
        lineTo(-2.9f, 7.4f)
        lineTo(9.8f, -6.8f)
    }
    val ridges: List<Path> = fingerRidges()
}

private fun DrawScope.drawUnlock(a: UnlockAnims, p: UnlockPaths, circle: CutoutArea, windowTopDp: Float, finger: Boolean) {
    val o = a.open.value
    if (o <= 0.001f) return
    val d = density
    val side = lerp(circle.widthDp, SQUARE_DP, o)
    val top = lerp(circle.topDp, (circle.topDp - SQUARE_ABOVE_DP).coerceAtLeast(windowTopDp), o) - windowTopDp
    val corner = lerp(circle.widthDp / 2f, SQUARE_CORNER_DP, o.coerceIn(0f, 1f))
    val middleX = size.width / 2f + circle.centreXDp * d
    drawRoundRect(
        Color.Black,
        topLeft = Offset(middleX - side * d / 2f, top * d),
        size = Size(side * d, side * d),
        cornerRadius = CornerRadius(corner * d)
    )
    val seen = a.glyph.value
    if (seen <= 0f) return
    val shake = sin(2.0 * PI * SHAKE_CYCLES * a.shake.value).toFloat() * SHAKE_DP * (1f - a.shake.value)
    val pop = 1f + 0.08f * sin(PI * a.tick.value).toFloat()
    val scale = d * lerp(0.72f, 1f, seen) * lerp(0.6f, 1f, o.coerceIn(0f, 1f)) * pop
    withTransform({
        translate(middleX + shake * d, (top + side / 2f + GLYPH_DOWN_DP) * d)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        val white = Color.White.copy(alpha = seen.coerceIn(0f, 1f))
        val done = lerp(white, MatchGreen.copy(alpha = white.alpha), a.closed.value)
        if (finger) drawFinger(p, a, white)
        if (!finger || a.closed.value > 0f) drawRing(p, a, done, finger)
        if (!finger) drawFace(p, a, white)
        if (a.tick.value > 0f) {
            p.measure.setPath(p.tick, false)
            p.trimmed.rewind()
            p.measure.getSegment(0f, p.measure.length * a.tick.value, p.trimmed, true)
            drawPath(p.trimmed, done, style = Stroke(STROKE_DP + 0.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Two eyes and a smile that look about a little, and give way to the ring. */
private fun DrawScope.drawFace(p: UnlockPaths, a: UnlockAnims, color: Color) {
    val there = 1f - a.ring.value
    if (there <= 0f) return
    val turn = sin(2.0 * PI * a.spinMs.floatValue / 1_250f).toFloat()
    val failed = a.shake.value > 0f
    val ink = color.copy(alpha = color.alpha * there)
    val stroke = Stroke(STROKE_DP, cap = StrokeCap.Round, join = StrokeJoin.Round)
    withTransform({
        translate(if (failed) 0f else 2.4f * turn, 0f)
        scale((1f - 0.10f * turn * turn) * lerp(0.7f, 1f, there), lerp(0.7f, 1f, there), pivot = Offset.Zero)
    }) {
        for (x in floatArrayOf(-7.6f, 7.6f)) {
            drawLine(ink, Offset(x, -8.2f), Offset(x, -3.2f), STROKE_DP, cap = StrokeCap.Round)
        }
        p.segment.rewind()
        p.segment.moveTo(-8.2f, if (failed) 9.4f else 5.4f)
        p.segment.quadraticTo(0f, if (failed) 4.6f else 13f, 8.2f, if (failed) 9.4f else 5.4f)
        drawPath(p.segment, ink, style = stroke)
    }
}

/**
 * Four parts of one outline. As a frame they are the corners of a rounded square, as a ring they turn, and two by two
 * they tilt in depth, until they lie flat again and meet
 */
private fun DrawScope.drawRing(p: UnlockPaths, a: UnlockAnims, color: Color, finger: Boolean) {
    val ring = a.ring.value
    val closed = a.closed.value
    val corner = lerp(FRAME_CORNER, FRAME_HALF, ring)
    val part = lerp(lerp(FRAME_PART, RING_PART, ring), 1.02f, closed) * if (finger) closed else 1f
    val time = a.spinMs.floatValue
    val spin = if (finger) 0f else ring * 2f * PI.toFloat() * time / SPIN_TURN_MS
    val deep = if (finger) 0f else ring * (1f - closed)
    val style = Stroke(STROKE_DP, cap = StrokeCap.Round, join = StrokeJoin.Round)
    for (k in 0 until 4) {
        val pair = k % 2
        val tilt = deep * 1.05f * sin(2.0 * PI * time / TILT_MS + pair * PI / 2.0).toFloat()
        val axis = spin * 0.35f + pair * PI.toFloat() / 2f
        val ax = cos(axis)
        val ay = sin(axis)
        val flat = cos(tilt)
        p.segment.rewind()
        for (i in 0..SEGMENT_STEPS) {
            val u = 0.5f + part * (i.toFloat() / SEGMENT_STEPS - 0.5f)
            val (x0, y0) = outlinePoint(k, u, corner)
            val x1 = x0 * cos(spin) - y0 * sin(spin)
            val y1 = x0 * sin(spin) + y0 * cos(spin)
            // Turned about an axis that lies in the picture: only the distance from that axis gets shorter
            val along = x1 * ax + y1 * ay
            val across = (-x1 * ay + y1 * ax) * flat
            val x = along * ax - across * ay
            val y = along * ay + across * ax
            if (i == 0) p.segment.moveTo(x, y) else p.segment.lineTo(x, y)
        }
        drawPath(p.segment, color, style = style)
    }
}

/** A point of the rounded square's quarter [k], [u] = 0..1 from the middle of one side round the corner to the next. */
private fun outlinePoint(k: Int, u: Float, corner: Float): Pair<Float, Float> {
    val straight = FRAME_HALF - corner
    val arc = corner * PI.toFloat() / 2f
    val s = u.coerceIn(-0.05f, 1.05f) * (2f * straight + arc)
    val x: Float
    val y: Float
    when {
        s <= straight -> { x = FRAME_HALF; y = s }
        s <= straight + arc -> {
            val angle = (s - straight) / corner
            x = straight + corner * cos(angle)
            y = straight + corner * sin(angle)
        }
        else -> { x = 2f * straight + arc - s; y = FRAME_HALF }
    }
    return when (k) {
        0 -> x to y
        1 -> -y to x
        2 -> -x to -y
        else -> y to -x
    }
}

private fun DrawScope.drawFinger(p: UnlockPaths, a: UnlockAnims, color: Color) {
    val there = 1f - a.fingerOut.value
    if (there <= 0f) return
    val ink = color.copy(alpha = color.alpha * there)
    val scale = lerp(0.72f, 1f, there)
    withTransform({ scale(scale, scale, pivot = Offset.Zero) }) {
        p.ridges.forEachIndexed { i, ridge ->
            // One ridge after another, from the inside out
            val from = i * 0.09f
            val shown = ((a.finger.value - from) / (1f - 0.09f * (p.ridges.size - 1))).coerceIn(0f, 1f)
            if (shown > 0f) {
                p.measure.setPath(ridge, false)
                p.trimmed.rewind()
                p.measure.getSegment(0f, p.measure.length * shown, p.trimmed, true)
                drawPath(p.trimmed, ink, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Arches around one point, each with legs of its own length. */
private fun fingerRidges(): List<Path> {
    fun arch(r: Float, left: Float, right: Float) = Path().apply {
        moveTo(-r, left)
        lineTo(-r, 0f)
        arcTo(androidx.compose.ui.geometry.Rect(-r, -r, r, r), 180f, 180f, false)
        lineTo(r, right)
    }
    val down = Offset(0f, -1.5f)
    return listOf(
        Path().apply { moveTo(0f, 0.5f); lineTo(0f, 12f) },
        arch(5.4f, 15.5f, 9f),
        arch(10.8f, 11f, 15f),
        arch(16.2f, 7.5f, 9.5f),
        Path().apply { arcTo(androidx.compose.ui.geometry.Rect(-21.4f, -21.4f, 21.4f, 21.4f), 205f, 130f, true) }
    ).onEach { it.translate(down) }
}
