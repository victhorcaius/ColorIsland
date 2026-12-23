/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.util.UnlockScan
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private const val RING_DP = 52f

/** Size of the tile an unlock opens, px: nearly square, with the picture just below the lens. */
internal fun IslandFrame.scanTile(): Size =
    Size(108f * density, (hole.bottom - capsuleTop) + (9f + RING_DP + 25f) * density)

internal fun IslandFrame.scanRadius(): Float = 30f * density

/** Middle of the picture inside the window, px. */
internal fun IslandFrame.scanCentreY(): Float = hole.bottom + (9f + RING_DP / 2f) * density

private const val TURN = PI.toFloat()

/**
 * The unlock picture as numbers over time, seconds. Face: rings turn in space around one middle, slow down once the face
 * is known, lie flat as one circle and leave a tick. Finger: the ridges of a fingerprint are drawn, lift off, turn the
 * same way and end as the same circle.
 */
internal class UnlockScore(val kind: UnlockScan.Kind) {
    /** When the verdict was taken over, NaN while the phone still looks. */
    var settle = Float.NaN
        private set
    var failed = false
        private set

    fun decide(at: Float, fail: Boolean) {
        settle = at
        failed = fail
    }

    /** From here the rings are one circle. */
    val closedAt: Float
        get() = when {
            settle.isNaN() -> Float.MAX_VALUE
            kind == UnlockScan.Kind.Finger -> if (failed) settle else LIFT_AT + LIFT_LAG * (RIDGES.size - 1) + LIFT_S
            else -> settle + SPINS.maxOf { it.slowing(settle).second }
        }
    /** The last bit of the slowing down cannot be seen any more. */
    val tickAt: Float get() = closedAt - if (kind == UnlockScan.Kind.Face) 0.15f else 0.03f
    val endAt: Float get() = if (failed) closedAt + 0.75f else tickAt + TICK_S + HOLD_S

    fun tick(t: Float): Float = ((t - tickAt) / TICK_S).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }

    fun red(t: Float): Float = if (failed) ((t - closedAt + 0.12f) / 0.16f).coerceIn(0f, 1f) else 0f

    /** -1..1 */
    fun shake(t: Float): Float {
        val x = (t - closedAt) / 0.42f
        return if (!failed || x !in 0f..1f) 0f else sin(x * 5f * TURN) * (1f - x)
    }

    /** One ring turning in space. On the screen it is an oval: [flat] says how much of its height is left. */
    class Pose(val angle: Float, val flat: Float)

    private class Spin(val tilt: Float, val turn: Float, val strength: Float) {
        /** How far it still has to tilt to lie flat, and how long that takes without a jolt in its speed. */
        fun slowing(from: Float): Pair<Float, Float> {
            val now = FIRST_TILT + tilt * from
            val left = ceil((now + 0.3f * TURN) / TURN) * TURN - now
            return left to (3f * left / tilt).coerceIn(0.34f, 0.62f)
        }

        fun at(t: Float, settle: Float): Pose {
            if (settle.isNaN() || t <= settle) return pose(FIRST_TILT + tilt * t, FIRST_ANGLE + turn * t)
            val (left, time) = slowing(settle)
            val eased = 1f - (1f - ((t - settle) / time).coerceIn(0f, 1f)).pow(3)
            return pose(FIRST_TILT + tilt * settle + left * eased, FIRST_ANGLE + turn * (settle + time / 3f * eased))
        }

        private fun pose(tilt: Float, angle: Float) = Pose(angle, abs(cos(tilt)))
    }

    fun rings(): Int = SPINS.size
    fun ring(i: Int, t: Float): Pose = SPINS[i].at(t, settle)
    fun strength(i: Int): Float = SPINS[i].strength

    /** A piece of a ridge: [radius] 1 = the circle, [from] and [sweep] in degrees. */
    class Piece(val radius: Float, val from: Float, val sweep: Float, val angle: Float, val flat: Float, val alpha: Float)

    fun ridge(i: Int, t: Float): Piece {
        val (radius, from, sweep) = RIDGES[i]
        val drawn = ease(((t - DRAW_AT - 0.04f * i) / DRAW_S).coerceIn(0f, 1f))
        val up = if (failed) 0f else ((t - LIFT_AT - LIFT_LAG * i) / LIFT_S).coerceIn(0f, 1f)
        val way = if (i % 2 == 0) 1f else -1f
        // First it closes to a ring, already turning, then the ring tips over in space and lies flat again at full size
        val closed = smooth((up / 0.42f).coerceAtMost(1f))
        val wide = smooth(up)
        val tipped = smooth(((up - 0.16f) / 0.84f).coerceIn(0f, 1f))
        val length = (sweep + (360f - sweep) * closed) * drawn
        // Five rings in space are a tangle: every other one goes out on the way and is back in the circle
        val thin = if (i % 2 == 1) 1f - 0.85f * sin(TURN * tipped) else 1f
        return Piece(
            radius + (1f - radius) * wide, from + (sweep - sweep * drawn) / 2f + 150f * closed * way, length,
            1.1f * TURN * tipped * way * (0.6f + 0.13f * i), abs(cos(TURN * tipped)), drawn * thin
        )
    }

    val ridges: Int get() = RIDGES.size

    companion object {
        /** A face that is known at once still gets a moment of turning rings. */
        const val LEAST_SPIN_S = 0.56f
        const val TICK_S = 0.21f
        const val HOLD_S = 0.5f

        /** The phone gives up long before this; it only ends a scan nobody ended. */
        const val LIMIT_S = 6f

        private const val FIRST_TILT = 1.12f
        private const val FIRST_ANGLE = -1.05f
        private val SPINS = listOf(Spin(5.4f, 3.7f, 1f), Spin(7.3f, 5.6f, 0.85f), Spin(6.3f, -4.6f, 0.8f))

        /** The tile has to be open before there is anything to see. */
        private const val DRAW_AT = 0.17f
        private const val DRAW_S = 0.28f
        const val LIFT_AT = 0.56f
        private const val LIFT_LAG = 0.04f
        private const val LIFT_S = 0.6f

        /** Radius, start and length of the ridges, from the inside out. */
        private val RIDGES = listOf(
            Triple(0.17f, 178f, 214f), Triple(0.38f, 150f, 224f), Triple(0.59f, 196f, 196f), Triple(0.79f, 158f, 206f),
            Triple(1.0f, 205f, 128f)
        )

        private fun ease(x: Float) = 1f - (1f - x).pow(3)
        private fun smooth(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }
}

/** Plays [state] and calls [onDone] when the picture is through. */
@Composable
internal fun UnlockPicture(
    state: UnlockScan.State,
    speed: Float,
    onVerdict: (UnlockScan.Verdict) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val score = remember(state.session) { UnlockScore(state.kind) }
    var t by remember(state.session) { mutableFloatStateOf(0f) }
    val now by rememberUpdatedState(state)
    val tell by rememberUpdatedState(onVerdict)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(state.session) {
        var last = withFrameNanos { it }
        var told = false
        while (true) {
            val frame = withFrameNanos { it }
            t += ((frame - last) / 1e9f).coerceIn(0f, 0.05f) / speed
            last = frame
            if (score.settle.isNaN()) when (now.verdict) {
                UnlockScan.Verdict.None -> if (t > UnlockScore.LIMIT_S) break
                UnlockScan.Verdict.Gone -> break
                else -> if (t >= (if (score.kind == UnlockScan.Kind.Face) UnlockScore.LEAST_SPIN_S else 0.52f)) {
                    score.decide(t, now.verdict == UnlockScan.Verdict.Fail)
                }
            }
            if (!told && t >= score.closedAt) {
                told = true
                tell(now.verdict)
            }
            if (!score.settle.isNaN() && t >= score.endAt) break
        }
        done()
    }
    Canvas(modifier.size(RING_DP.dp)) { unlockPicture(score, t) }
}

/** Draws the moment [t] of [score] into the whole canvas. */
internal fun DrawScope.unlockPicture(score: UnlockScore, t: Float) {
    val color = lerp(Ink.Scan, Ink.Red, score.red(t))
    val width = size.minDimension * 0.066f
    translate(left = score.shake(t) * size.width * 0.09f) {
        if (score.kind == UnlockScan.Kind.Face) spinningRings(score, t, color, width) else ridges(score, t, color, width)
        val drawn = score.tick(t)
        if (drawn > 0f) if (score.failed) { if (score.kind == UnlockScan.Kind.Face) cross(drawn, color, width) } else tick(drawn, lerp(color, Color.White, 0.16f), width)
    }
}

private fun DrawScope.circle(color: Color, width: Float) =
    drawCircle(color, size.minDimension / 2f - width / 2f, center, style = Stroke(width))

/** Every ring drags a fading copy of where it has just been behind it. */
private fun DrawScope.spinningRings(score: UnlockScore, t: Float, color: Color, width: Float) {
    if (t >= score.closedAt + TRAIL_S) return circle(color, width)
    val bright = ((t - 0.16f) / 0.46f).coerceIn(0f, 1f)
    for (i in 0 until score.rings()) {
        for (step in TRAIL_STEPS downTo 0) {
            val at = t - step * TRAIL_S / TRAIL_STEPS
            if (at < 0f) continue
            val share = 1f - step / (TRAIL_STEPS + 1f)
            val pose = score.ring(i, at)
            val alpha = bright * score.strength(i) * if (step == 0) 0.92f else 0.17f * share * share
            oval(1f, pose.angle, pose.flat, 0f, 360f, color, alpha, width * if (step == 0) 1f else 1.15f)
        }
    }
}

private fun DrawScope.ridges(score: UnlockScore, t: Float, color: Color, width: Float) {
    if (t >= score.closedAt + TRAIL_S && !score.failed) return circle(color, width)
    for (i in 0 until score.ridges) {
        for (step in TRAIL_STEPS downTo 0) {
            // While the print is only being drawn nothing moves, so there is no trail
            if (step > 0 && (score.failed || t < UnlockScore.LIFT_AT)) continue
            val at = t - step * TRAIL_S / TRAIL_STEPS
            val share = 1f - step / (TRAIL_STEPS + 1f)
            val p = score.ridge(i, max(at, 0f))
            if (p.sweep < 1f) continue
            oval(p.radius, p.angle, p.flat, p.from, p.sweep, color, p.alpha * if (step == 0) 0.95f else 0.15f * share * share, width)
        }
    }
}

private const val TRAIL_S = 0.11f
private const val TRAIL_STEPS = 11

private fun DrawScope.oval(
    radius: Float, angle: Float, flat: Float, from: Float, sweep: Float, color: Color, alpha: Float, width: Float
) {
    val r = (size.minDimension / 2f - width / 2f) * radius
    val h = max(r * flat, 0.4f)
    rotate(angle * 180f / TURN) {
        val at = Offset(center.x - r, center.y - h)
        val box = Size(2f * r, 2f * h)
        val stroke = Stroke(width, cap = StrokeCap.Round)
        if (sweep >= 359.5f) drawOval(color, at, box, alpha, stroke)
        else drawArc(color, from, sweep, false, at, box, alpha, stroke)
    }
}

private fun DrawScope.tick(share: Float, color: Color, width: Float) {
    val r = size.minDimension / 2f
    val path = Path().apply {
        moveTo(center.x - 0.37f * r, center.y + 0.05f * r)
        lineTo(center.x - 0.10f * r, center.y + 0.36f * r)
        lineTo(center.x + 0.40f * r, center.y - 0.28f * r)
    }
    val measure = PathMeasure().apply { setPath(path, false) }
    val part = Path().also { measure.getSegment(0f, measure.length * share, it, true) }
    drawPath(part, color, alpha = (share * 2.5f).coerceAtMost(1f), style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.cross(share: Float, color: Color, width: Float) {
    // On a print it would only be a scribble more: there the red and the shake say it
    val r = size.minDimension * 0.15f * share
    drawLine(color, Offset(center.x - r, center.y - r), Offset(center.x + r, center.y + r), width, StrokeCap.Round)
    drawLine(color, Offset(center.x + r, center.y - r), Offset(center.x - r, center.y + r), width, StrokeCap.Round)
}
