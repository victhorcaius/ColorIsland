/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.CameraDot
import com.victhorcaius.colorisland.model.HideSink
import com.victhorcaius.colorisland.model.IslandCover
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.SinkPivot
import com.victhorcaius.colorisland.util.HapticKind
import com.victhorcaius.colorisland.util.HapticStrength
import com.victhorcaius.colorisland.util.IslandHaptics
import com.victhorcaius.colorisland.util.SystemAnimScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * ColorOS style: the circle behind the camera hole that stands for the put-away events, with the app's icon (a song's
 * artwork) in it. It takes the swipes sideways out of the hole, which bring the island back, and a swipe down, which
 * opens the notification shade as the status bar would have. Nothing is drawn or touched while [stored] is false
 */
@Composable
internal fun BoxScope.CameraDotLayer(
    settings: ColorIslandSettings,
    /** The pill is away and nothing else of the island is on screen. */
    resting: Boolean,
    /** Events wait behind the camera. */
    stored: Boolean,
    card: IslandNotification?,
    onReveal: () -> Unit,
    onOpenShade: () -> Unit
) {
    // the camera of the portrait layout, guessed at the screen's centre when the phone reports none
    val hole = rememberCameraCutoutArea(settings, isLandscape = false, withNotchHole = true, assumeCentre = true) ?: return
    val circle = remember(hole, settings.colorOsDotExtraDp) { CameraDot.circle(hole, settings.colorOsDotExtraDp) }
    var last by remember { mutableStateOf<IslandNotification?>(null) }
    SideEffect { if (card != null) last = card }
    val shown = resting && stored && card != null && settings.colorOsDot
    val presence = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (SystemAnimScale.animationsOff()) {
            presence.snapTo(if (shown) 1f else 0f)
        } else if (shown) {
            // The pill sinks into the hole first, the dot springs out where it went; on the way back it makes room at once
            delay(DOT_IN_DELAY_MS)
            presence.animateTo(1f, spring(DOT_IN_DAMPING, DOT_IN_STIFFNESS))
        } else {
            presence.animateTo(0f, tween(DOT_OUT_MS))
        }
    }
    val drawn = card ?: last
    if (drawn != null && (shown || presence.value > 0f)) {
        DotCircle(circle.widthDp.dp, drawn, Modifier.align(Alignment.TopCenter)
            .offset(x = circle.centreXDp.dp, y = (circle.topDp - settings.yOffset).dp)
            .graphicsLayer {
                alpha = presence.value.coerceIn(0f, 1f)
                val scale = DOT_FROM_SCALE + (1f - DOT_FROM_SCALE) * presence.value
                scaleX = scale
                scaleY = scale
            })
    }
    if (resting && stored) {
        val touch = remember(circle) { CameraDot.touchArea(circle) }
        val context = LocalContext.current
        val haptic = rememberUpdatedState(settings.hapticStrength)
        val reveal = rememberUpdatedState(onReveal)
        val shade = rememberUpdatedState(onOpenShade)
        Box(
            Modifier.align(Alignment.TopCenter)
                .offset(x = touch.centreXDp.dp)
                .width(touch.widthDp.dp)
                .height((touch.heightDp - settings.yOffset).coerceAtLeast(circle.heightDp).dp)
                .pointerInput(Unit) {
                    cameraSwipes(
                        sidewaysPx = CameraDot.REVEAL_SWIPE_DP.dp.toPx(),
                        downPx = CameraDot.SHADE_SWIPE_DP.dp.toPx(),
                        onTap = { reveal.value() },
                        onSideways = {
                            IslandHaptics.play(context, HapticStrength.fromId(haptic.value), HapticKind.Swipe)
                            reveal.value()
                            true
                        },
                        onDown = { shade.value() }
                    )
                }
        )
    }
}

@Composable
private fun DotCircle(size: Dp, card: IslandNotification, modifier: Modifier) {
    val picture = remember(card) { dotPicture(card) }
    Box(modifier.size(size).clip(CircleShape).background(Color.Black)) {
        if (picture != null) {
            Image(
                bitmap = remember(picture) { picture.asImageBitmap() },
                contentDescription = card.appName,
                contentScale = ContentScale.Crop,
                // app icons keep a little air around them: the ring that shows past the lens must be the icon's
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = ICON_FILL_SCALE
                    scaleY = ICON_FILL_SCALE
                }
            )
        }
    }
}

private fun dotPicture(card: IslandNotification): Bitmap? =
    if (CameraDot.prefersLargeIcon(card.mode)) card.largeIcon ?: card.icon ?: card.smallIcon
    else card.icon ?: card.largeIcon ?: card.smallIcon

/**
 * The strips left and right of the collapsed pill: a swipe that starts out there and goes toward the camera hides the
 * island, a swipe down opens the shade. The pill itself handles a swipe that starts on it ([hidesIntoCamera])
 */
@Composable
internal fun BoxScope.SideHideTargets(
    settings: ColorIslandSettings,
    pillCentre: Dp,
    onHide: () -> Boolean,
    onOpenShade: () -> Unit
) {
    val context = LocalContext.current
    val haptic = rememberUpdatedState(settings.hapticStrength)
    val hide = rememberUpdatedState(onHide)
    val shade = rememberUpdatedState(onOpenShade)
    for (left in booleanArrayOf(true, false)) {
        val away = (settings.width / 2f + CameraDot.SIDE_STRIP_DP / 2f).dp
        Box(
            Modifier.align(Alignment.TopCenter)
                .offset(x = if (left) pillCentre - away else pillCentre + away)
                .width(CameraDot.SIDE_STRIP_DP.dp)
                .height(settings.height.dp)
                .pointerInput(left) {
                    cameraSwipes(
                        sidewaysPx = CameraDot.HIDE_SWIPE_DP.dp.toPx(),
                        downPx = CameraDot.SHADE_SWIPE_DP.dp.toPx(),
                        onTap = {},
                        onSideways = { toRight ->
                            if (toRight != left) false
                            else {
                                if (hide.value()) {
                                    IslandHaptics.play(context, HapticStrength.fromId(haptic.value), HapticKind.Merge)
                                }
                                true
                            }
                        },
                        onDown = { shade.value() }
                    )
                }
        )
    }
}

/** One finger's swipe, answered as soon as it has gone far enough. [onSideways] returns false to keep on watching. */
private suspend fun PointerInputScope.cameraSwipes(
    sidewaysPx: Float,
    downPx: Float,
    onTap: () -> Unit,
    onSideways: (toRight: Boolean) -> Boolean,
    onDown: () -> Unit
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    down.consume()
    var moved = Offset.Zero
    var farthest = 0f
    var answered = false
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (change.changedToUpIgnoreConsumed()) {
            val quiet = farthest < minOf(sidewaysPx, downPx) * TAP_SHARE
            if (!answered && quiet && !change.isConsumed) onTap()
            change.consume()
            break
        }
        moved += change.positionChange()
        farthest = maxOf(farthest, moved.getDistance())
        change.consume()
        if (answered) continue
        if (abs(moved.x) >= sidewaysPx && abs(moved.x) > abs(moved.y)) {
            answered = onSideways(moved.x > 0f)
        } else if (moved.y >= downPx && moved.y > abs(moved.x)) {
            answered = true
            onDown()
        }
    }
}

/**
 * Reports what the island covers whenever it changes, so that the system UI hides the status bar icons behind it. The
 * pill's bounds are its laid-out ones; while it sinks into the camera ([presence], [pivot]) only its drawing shrinks
 */
@Composable
internal fun IslandCoverEffect(
    bounds: State<Rect?>,
    pivot: SinkPivot?,
    presence: () -> Float,
    report: (IslandCover?) -> Unit
) {
    val pivotNow = rememberUpdatedState(pivot)
    val presenceNow = rememberUpdatedState(presence)
    val reportNow = rememberUpdatedState(report)
    LaunchedEffect(Unit) {
        try {
            snapshotFlow { islandCover(bounds.value, pivotNow.value, presenceNow.value()) }
                .distinctUntilChanged()
                .collect { reportNow.value(it) }
        } finally {
            reportNow.value(null)
        }
    }
}

internal fun islandCover(bounds: Rect?, pivot: SinkPivot?, presence: Float): IslandCover? {
    if (bounds == null || bounds.width <= 0f || presence <= COVER_GONE) return null
    val scale = if (pivot == null) 1f else HideSink.scale(HideSink.sink(presence), pivot.endScaleX)
    val half = bounds.width / 2f * scale
    return IslandCover(bounds.center.x - half, bounds.center.x + half, bounds.top)
}

private const val DOT_IN_DELAY_MS = 170L
private const val DOT_IN_DAMPING = 0.55f
private const val DOT_IN_STIFFNESS = 420f
private const val DOT_OUT_MS = 80
private const val DOT_FROM_SCALE = 0.6f
private const val ICON_FILL_SCALE = 1.12f
private const val TAP_SHARE = 0.7f
private const val COVER_GONE = 0.03f
