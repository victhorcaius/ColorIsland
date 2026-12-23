/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.model

/**
 * Root edition, ColorOS style: the small circle that sits exactly behind the camera hole and stands for the events
 * that were put away, and the swipes that hide the island into it and bring it back
 */
object CameraDot {
    /** A hole this much taller than wide is a box reaching up to the screen edge: the lens is at its lower end. */
    private const val EDGE_BOX_RATIO = 1.25f

    /** How far past the hole a finger may land on either side and still mean the dot. */
    const val TOUCH_SIDE_DP = 26f

    const val TOUCH_BELOW_DP = 8f

    /** Travel of a sideways swipe that brings the island back. */
    const val REVEAL_SWIPE_DP = 12f

    /** Strip beside the collapsed pill in which a swipe toward the camera may start. */
    const val SIDE_STRIP_DP = 28f

    const val HIDE_SWIPE_DP = 14f

    const val SHADE_SWIPE_DP = 16f

    /** The circle drawn for [hole], [extraDp] wider than the hole itself. */
    fun circle(hole: CutoutArea, extraDp: Float): CutoutArea {
        val lens = minOf(hole.widthDp, hole.heightDp)
        val top = if (hole.heightDp > hole.widthDp * EDGE_BOX_RATIO) hole.topDp + hole.heightDp - lens
        else hole.topDp + (hole.heightDp - lens) / 2f
        val size = lens + extraDp
        return CutoutArea(hole.centreXDp, top - extraDp / 2f, size, size)
    }

    /** Touch area around the circle: wide enough to start a sideways swipe on, no taller than the status bar needs. */
    fun touchArea(circle: CutoutArea): CutoutArea = CutoutArea(
        circle.centreXDp,
        0f,
        circle.widthDp + 2f * TOUCH_SIDE_DP,
        circle.topDp + circle.heightDp + TOUCH_BELOW_DP
    )

    /**
     * Whether a sideways swipe on the collapsed pill goes into the camera: it started beside the hole and moves
     * toward it. [startFromHolePx] is where the finger landed, right of the hole's centre is positive
     */
    fun swipesIntoCamera(startFromHolePx: Float, holeHalfWidthPx: Float, toRight: Boolean): Boolean = when {
        startFromHolePx < -holeHalfWidthPx -> toRight
        startFromHolePx > holeHalfWidthPx -> !toRight
        else -> false
    }

    /** What the dot shows: a song its artwork, everything else the app's icon. */
    fun prefersLargeIcon(mode: IslandMode): Boolean = mode == IslandMode.Music || mode == IslandMode.IncomingCall
}

/** The part of the screen the island covers (px): from [leftPx] to [rightPx], starting [topPx] below the top. */
data class IslandCover(val leftPx: Float, val rightPx: Float, val topPx: Float)
