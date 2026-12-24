/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Between the capsule and the bubble beside it once it has come loose. */
internal val IslandFrame.bubbleGap: Float get() = 5f * density

/** As high as the capsule, or as large as there is room left beside a very wide one. */
internal val IslandFrame.bubbleSize: Float
    get() = min(capsuleHeight, max(min(centreX, screenWidth - centreX) - capsuleWidth / 2f - bubbleGap - 3f * density, 18f * density))

/** What a bubble takes beside the capsule. */
internal val IslandFrame.bubbleReach: Float get() = bubbleGap + bubbleSize

private val Drop = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/**
 * Another thing that goes on: a round bubble that comes loose from the capsule like a drop, and runs back into it when it
 * is over. [side] 1 is the one on the right, -1 the one on the left; a swipe brings the next ones along.
 */
@Composable
internal fun Bubble(card: IslandNotification?, blob: Blob, out: Animatable<Float, AnimationVector1D>, side: Float, frame: IslandFrame, slow: Float) {
    fun ms(base: Int) = (base * slow).toInt().coerceAtLeast(1)
    var kept by remember { mutableStateOf(card) }
    if (card != null && kept != card) kept = card
    LaunchedEffect(card != null) {
        if (card == null) {
            out.animateTo(0f, tween(ms(190), easing = Drop))
            return@LaunchedEffect
        }
        // The capsule finds its place first
        delay(ms(if (blob.clear.value > 0f) 520 else 330).toLong())
        out.animateTo(1f, spring(0.8f, 210f / (slow * slow)))
    }
    // Two that change places touch for a moment
    val swap = remember { arrayOf(card?.key) }
    LaunchedEffect(card?.key) {
        val before = swap[0]
        swap[0] = card?.key
        if (before == null || card == null || before == card.key || out.value < 0.9f) return@LaunchedEffect
        out.animateTo(0.5f, tween(ms(130), easing = Drop))
        out.animateTo(1f, spring(0.8f, 260f / (slow * slow)))
    }
    val shown = kept ?: return
    val path = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        if (out.value > 0f && blob.seen.value > 0f) drop(path, blob, out.value, side, frame)
    }
    val size = with(LocalDensity.current) { frame.bubbleSize.toDp() }
    Box(
        Modifier.size(size).graphicsLayer {
            val e = blob.extent(frame)
            val p = out.value
            alpha = smooth((p - 0.35f) / 0.5f) * blob.seen.value
            val s = 0.6f + 0.4f * p
            scaleX = s
            scaleY = s
            translationX = bubbleCentre(e, frame, p, side) - this.size.width / 2f
            translationY = (e.top + e.bottom) / 2f - this.size.height / 2f
        },
        Alignment.Center
    ) {
        Crossfade(shown.key, animationSpec = tween(ms(200)), label = "bubble") { key ->
            val now = remember(key) { arrayOf(shown) }.also { if (shown.key == key) it[0] = shown }[0]
            Box(Modifier.size(size), Alignment.Center) { BubbleSign(now, size) }
        }
    }
}

@Composable
private fun BubbleSign(card: IslandNotification, size: Dp) {
    val picture = pictureOf(card)
    if (picture != null) CapsulePicture(card, picture, size * 0.70f, round = true) else LeftSign(card, signOf(card), size * if (card.mode == IslandMode.Shelf) 0.68f else 0.58f)
}

private fun bubbleRadius(frame: IslandFrame, p: Float) = frame.bubbleSize / 2f * (0.72f + 0.28f * p.coerceIn(0f, 1f))

private fun bubbleCentre(e: Extent, frame: IslandFrame, p: Float, side: Float): Float {
    val edge = if (side > 0f) e.right else e.left
    val from = edge - side * e.height / 2f
    val to = edge + side * (frame.bubbleGap + frame.bubbleSize / 2f)
    return from + (to - from) * p
}

/** The bubble and, as long as they are close, the neck between the two. */
private fun DrawScope.drop(path: Path, blob: Blob, p: Float, side: Float, frame: IslandFrame) {
    val e = blob.extent(frame)
    val y = (e.top + e.bottom) / 2f
    val r2 = bubbleRadius(frame, p)
    val x2 = bubbleCentre(e, frame, p, side)
    val alpha = blob.seen.value
    drawCircle(Ink.Body, r2, Offset(x2, y), alpha)
    val edge = if (side > 0f) e.right else e.left
    val r1 = e.height / 2f
    val x1 = edge - side * r1
    // 0 while they still overlap, 1 when the neck tears
    val apart = ((side * (x2 - edge) - r2) / (frame.bubbleGap * 0.86f)).coerceIn(0f, 1f)
    if (side * (x2 - x1) <= 0f || apart >= 1f) return
    val open = (1f - apart)
    val a = (18f + 40f * open) * PI.toFloat() / 180f
    val thin = minOf(r1, r2) * 0.62f * open * open
    val near = x1 + side * r1 * cos(a)
    val far = x2 - side * r2 * cos(a)
    val mid = (near + far) / 2f
    path.rewind()
    path.moveTo(near, y - r1 * sin(a))
    path.quadraticTo(mid, y - thin, far, y - r2 * sin(a))
    path.lineTo(far, y + r2 * sin(a))
    path.quadraticTo(mid, y + thin, near, y + r1 * sin(a))
    path.close()
    drawPath(path, Ink.Body, alpha)
}
