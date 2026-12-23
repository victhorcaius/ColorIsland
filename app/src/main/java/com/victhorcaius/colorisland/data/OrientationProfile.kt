/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.data

import com.victhorcaius.colorisland.model.CutoutArea
import com.victhorcaius.colorisland.model.EdgeCamera
import com.victhorcaius.colorisland.model.EdgePillLayoutMath
import com.victhorcaius.colorisland.model.EdgePillTuning
import com.victhorcaius.colorisland.model.FoldPosture
import com.victhorcaius.colorisland.model.LandscapeClassicPulse
import com.victhorcaius.colorisland.model.LandscapeLayoutStyle
import kotlin.math.abs

private const val FALLBACK_CUTOUT_SIZE_DP = 21f

data class LandscapeCamera(
    val xOffsetDp: Float,
    val centerYDp: Float,
    /** Width of the reported cutout rectangle in dp; 0 when unknown. */
    val widthDp: Float = 0f,
    val lengthDp: Float = 0f
)

data class OrientationState(
    val isLandscape: Boolean = false,
    val screenWidthDp: Float = 0f,
    /** Landscape height (the short side) in dp; 0 when unknown. */
    val screenHeightDp: Float = 0f,
    val camera: LandscapeCamera? = null,
    /** Portrait: width of the detected camera hole in dp (0 = none detected). */
    val portraitCameraWidthDp: Float = 0f,
    /** Side the camera sits on when no cutout was reported. */
    val rotationSide: String = ColorIslandSettings.LANDSCAPE_POSITION_LEFT,
    /** Reverse landscape (display rotation 270, the camera on the right). */
    val reversed: Boolean = false,
    val posture: FoldPosture = FoldPosture.Standard,
    val portraitCutout: CutoutArea? = null
)

fun ColorIslandSettings.forOrientation(
    state: OrientationState,
    hasContent: Boolean = false,
    hasCards: Boolean = hasContent
): ColorIslandSettings {
    if (colorOsStyleOn(state.isLandscape)) {
        // The pill keeps its place with and without cards: an empty island sinks into the camera instead of shrinking
        return (if (hasContent) withContentPillWidth(state.screenWidthDp) else this)
            .withColorOsPlacement(CutoutPlacement.placedFor(this, state.screenWidthDp) ?: state.portraitCutout)
    }
    val profile = orientationProfile(state, hasContent, hasCards)
    if (hasContent || !hideWhenIdle) return profile
    val hole = if (state.isLandscape) {
        state.camera?.takeIf { it.widthDp > 0f && it.lengthDp > 0f }?.let {
            CutoutArea(it.xOffsetDp, it.centerYDp - it.lengthDp / 2f, it.widthDp, it.lengthDp)
        }
    } else {
        CutoutPlacement.placedFor(this, state.screenWidthDp) ?: state.portraitCutout
    }
    // Keep the orientation's idle placement when the display reports no camera.
    val holeWidth = hole?.widthDp ?: FALLBACK_CUTOUT_SIZE_DP
    val width = if (state.screenWidthDp > 0f) minOf(holeWidth, state.screenWidthDp) else holeWidth
    val height = hole?.heightDp ?: FALLBACK_CUTOUT_SIZE_DP
    val reach = (state.screenWidthDp - width).coerceAtLeast(0f) / 2f
    return profile.copy(
        idleCutout = true,
        enableNotchMode = false,
        width = width,
        height = height,
        cornerRadius = minOf(width, height) / 2f,
        xOffset = (hole?.centreXDp ?: profile.xOffset).coerceIn(-reach, reach),
        yOffset = (hole?.topDp ?: profile.yOffset).coerceAtLeast(0f)
    )
}

/** Whether the root edition's ColorOS 16 style draws the island now: portrait, not in the notch look. */
fun ColorIslandSettings.colorOsStyleOn(isLandscape: Boolean): Boolean =
    colorOsIsland && !isLandscape && !enableNotchMode

/**
 * ColorOS style: a centre camera puts the pill on the screen's own centre, and the pill's top never sits below the
 * hole's, because the window starts there and the dot behind the camera is drawn in it
 */
private fun ColorIslandSettings.withColorOsPlacement(hole: CutoutArea?): ColorIslandSettings {
    val centred = hole == null || abs(hole.centreXDp) <= COLOR_OS_CENTRE_TOLERANCE_DP
    return copy(
        hideWhenIdle = false,
        autoHidePill = false,
        xOffset = if (centred) 0f else xOffset,
        yOffset = if (hole == null) yOffset else minOf(yOffset, hole.topDp - colorOsDotExtraDp / 2f).coerceAtLeast(0f)
    )
}

private const val COLOR_OS_CENTRE_TOLERANCE_DP = 12f

private fun ColorIslandSettings.orientationProfile(
    state: OrientationState,
    hasContent: Boolean,
    hasCards: Boolean
): ColorIslandSettings {
    if (!state.isLandscape) return if (hasContent) withContentPillWidth(state.screenWidthDp) else this

    val base = copy(
        disabledEvents = disabledEventsLandscape,
        noAutoExpandEvents = noAutoExpandEventsLandscape,
        enableNotchMode = false,
        // The overlay reads one `mergeStyle`; in landscape it is the landscape choice
        mergeStyle = mergeStyleLandscape,
        // The idle widgets' switches are per orientation too
        idleWidgetsEnabled = idleWidgetsEnabledLandscape,
        idleOffAfterTapClose = idleOffAfterTapCloseLandscape,
        idleOffAfterLongPress = idleOffAfterLongPressLandscape,
        idleOffWhenStored = idleOffWhenStoredLandscape
    )

    if (hasContent) {
        // Edge pill layout with a card on the island
        val edge = if (hasCards && LandscapeLayoutStyle.isEdge(landscapeLayoutStyle)) {
            state.edgeCamera(edgePill, withContent = true)
        } else null
        return if (edge != null) base.withEdgePill(edge) else base.landscapeContentPillFor(this, state, hasCards)
    }

    // Idle cutout
    val flip = if (state.reversed) -1f else 1f
    val size = landscapeCircleSize
    val halfScreen = state.screenWidthDp / 2f
    val camera = state.camera
    val cornerX = (halfScreen - landscapeCircleEdgeInset - size / 2f).coerceAtLeast(0f)

    val baseX: Float
    val baseY: Float
    val side: String
    when (mirrorLandscapeSide(landscapeCirclePosition, state.reversed)) {
        ColorIslandSettings.LANDSCAPE_POSITION_LEFT -> {
            side = ColorIslandSettings.LANDSCAPE_POSITION_LEFT
            baseX = -cornerX
            baseY = landscapeCircleYOffset
        }
        ColorIslandSettings.LANDSCAPE_POSITION_RIGHT -> {
            side = ColorIslandSettings.LANDSCAPE_POSITION_RIGHT
            baseX = cornerX
            baseY = landscapeCircleYOffset
        }
        ColorIslandSettings.LANDSCAPE_POSITION_MIDDLE -> {
            side = ColorIslandSettings.LANDSCAPE_POSITION_MIDDLE
            baseX = 0f
            baseY = landscapeCircleYOffset
        }
        else -> if (camera != null) {
            side = if (camera.xOffsetDp < 0f) ColorIslandSettings.LANDSCAPE_POSITION_LEFT
            else ColorIslandSettings.LANDSCAPE_POSITION_RIGHT
            baseX = camera.xOffsetDp
            baseY = camera.centerYDp - size / 2f
        } else {
            side = state.rotationSide
            val sign = if (side == ColorIslandSettings.LANDSCAPE_POSITION_LEFT) -1f else 1f
            baseX = sign * cornerX
            baseY = if (state.screenHeightDp > 0f) state.screenHeightDp / 2f - size / 2f else landscapeCircleYOffset
        }
    }

    // a second notification opens its companion circle on the inner side
    val innerSide = innerCircleSide(side, mirrorCirclePosition(circlePosition, state.reversed))

    return base.copy(
        width = size,
        height = size,
        xOffset = (baseX + flip * landscapeCircleXAdjust)
            .coerceIn(-ColorIslandSettings.MAX_LANDSCAPE_X_OFFSET, ColorIslandSettings.MAX_LANDSCAPE_X_OFFSET),
        yOffset = (baseY + landscapeCircleYAdjust)
            .coerceIn(ColorIslandSettings.MIN_Y_OFFSET, maxOf(ColorIslandSettings.MAX_LANDSCAPE_Y_OFFSET,
                state.screenHeightDp - size)),
        cornerRadius = size / 2f,
        opacity = landscapeCircleOpacity,
        circlePosition = innerSide
    )
}

/**
 * Whether the collapsed pill pulses in landscape: classic style,
 * wherever the pill sits. Inside [LandscapeClassicPulse.CENTRE_BAND_DP] of the screen centre it takes the centre
 * layout, beyond it the left or right layout ([LandscapeClassicPulse.sideOf])
 */
fun ColorIslandSettings.landscapeClassicPulses(state: OrientationState): Boolean =
    state.isLandscape && !LandscapeLayoutStyle.isEdge(landscapeLayoutStyle)

/** Whether the edge pill pulses in landscape: every camera position, in the notch and compact looks too. */
fun ColorIslandSettings.edgePulses(state: OrientationState): Boolean =
    state.isLandscape && LandscapeLayoutStyle.isEdge(landscapeLayoutStyle)

/** Whether the collapsed pill pulses at all now: always in portrait, see [landscapeClassicPulses] and [edgePulses] in landscape. */
fun ColorIslandSettings.collapsedPulses(state: OrientationState): Boolean =
    !state.isLandscape || landscapeClassicPulses(state) || edgePulses(state)

fun ColorIslandSettings.withContentPillWidth(screenWidthDp: Float): ColorIslandSettings {
    val stretched = contentPillWidthDp(screenWidthDp)
    return if (stretched == width) this else copy(width = stretched)
}

fun ColorIslandSettings.portraitCameraWidthDp(state: OrientationState): Float = when {
    enableNotchMode -> 0f
    CutoutPlacement.isPlaced(this) -> cameraCutoutWidth
    else -> state.portraitCameraWidthDp
}

fun ColorIslandSettings.contentPillWidthDp(screenWidthDp: Float): Float {
    if (contentPillSameAsIdle) return width
    val room = if (screenWidthDp > 0f) (screenWidthDp - 2f * CONTENT_PILL_SCREEN_MARGIN_DP)
        .coerceAtLeast(width) else Float.MAX_VALUE
    val percent = if (contentPillWidthPercent.isNaN()) ColorIslandSettings.DEFAULT_CONTENT_PILL_PERCENT
    else contentPillWidthPercent.coerceIn(ColorIslandSettings.MIN_CONTENT_PILL_PERCENT,
        ColorIslandSettings.MAX_CONTENT_PILL_PERCENT)
    return (width * percent / 100f).coerceAtMost(room).coerceAtLeast(width)
}

fun ColorIslandSettings.landscapeContentWidthDp(screenWidthDp: Float): Float {
    if (contentPillSameAsIdleLandscape) return landscapeWidth
    val percent = if (contentPillWidthPercentLandscape.isNaN()) ColorIslandSettings.DEFAULT_CONTENT_PILL_PERCENT
    else contentPillWidthPercentLandscape.coerceIn(ColorIslandSettings.MIN_CONTENT_PILL_PERCENT,
        ColorIslandSettings.MAX_CONTENT_PILL_PERCENT)
    val room = if (screenWidthDp > 0f) (screenWidthDp - 2f * CONTENT_PILL_SCREEN_MARGIN_DP)
        .coerceAtLeast(landscapeWidth) else Float.MAX_VALUE
    return (landscapeWidth * percent / 100f).coerceAtMost(room).coerceAtLeast(landscapeWidth)
}

private const val CONTENT_PILL_SCREEN_MARGIN_DP = 24f

fun ColorIslandSettings.landscapeCameraSide(state: OrientationState): String =
    when (mirrorLandscapeSide(landscapeCirclePosition, state.reversed)) {
        ColorIslandSettings.LANDSCAPE_POSITION_LEFT -> ColorIslandSettings.LANDSCAPE_POSITION_LEFT
        ColorIslandSettings.LANDSCAPE_POSITION_RIGHT -> ColorIslandSettings.LANDSCAPE_POSITION_RIGHT
        else -> state.camera?.let {
            if (it.xOffsetDp < 0f) ColorIslandSettings.LANDSCAPE_POSITION_LEFT
            else ColorIslandSettings.LANDSCAPE_POSITION_RIGHT
        } ?: state.rotationSide
    }

internal fun mirrorLandscapeSide(side: String, reversed: Boolean): String = when {
    !reversed -> side
    side == ColorIslandSettings.LANDSCAPE_POSITION_LEFT -> ColorIslandSettings.LANDSCAPE_POSITION_RIGHT
    side == ColorIslandSettings.LANDSCAPE_POSITION_RIGHT -> ColorIslandSettings.LANDSCAPE_POSITION_LEFT
    else -> side
}

internal fun mirrorCirclePosition(position: String, reversed: Boolean): String = when {
    !reversed -> position
    position == ColorIslandSettings.CIRCLE_POSITION_LEFT -> ColorIslandSettings.CIRCLE_POSITION_RIGHT
    else -> ColorIslandSettings.CIRCLE_POSITION_LEFT
}

private fun innerCircleSide(side: String, portraitCirclePosition: String): String = when (side) {
    ColorIslandSettings.LANDSCAPE_POSITION_LEFT -> ColorIslandSettings.CIRCLE_POSITION_RIGHT
    ColorIslandSettings.LANDSCAPE_POSITION_RIGHT -> ColorIslandSettings.CIRCLE_POSITION_LEFT
    else -> portraitCirclePosition
}

private fun ColorIslandSettings.landscapeContentPillFor(
    portrait: ColorIslandSettings,
    state: OrientationState,
    hasCards: Boolean
): ColorIslandSettings {
    val flip = if (state.reversed) -1f else 1f
    val side = mirrorLandscapeSide(portrait.landscapePillSide(), state.reversed)
    // With a card on it the width may stretch
    val pillWidth = if (hasCards) portrait.landscapeContentWidthDp(state.screenWidthDp) else portrait.landscapeWidth
    val baseX = landscapePillBaseX(
        side = side,
        pillWidthDp = pillWidth,
        screenWidthDp = state.screenWidthDp,
        edgeInsetDp = portrait.landscapeCircleEdgeInset,
        cameraXDp = null,
        useCamera = false
    )
    val maxX = ColorIslandSettings.MAX_LANDSCAPE_X_OFFSET
    val x = (baseX + flip * portrait.landscapeXOffset).coerceIn(-maxX, maxX)
    // the companion side follows where the pill really ended up
    val placedSide = when {
        x < -CENTRE_BAND_DP -> ColorIslandSettings.LANDSCAPE_POSITION_LEFT
        x > CENTRE_BAND_DP -> ColorIslandSettings.LANDSCAPE_POSITION_RIGHT
        else -> ColorIslandSettings.LANDSCAPE_POSITION_MIDDLE
    }
    val y = portrait.landscapeYOffset
    return copy(
        width = pillWidth,
        height = portrait.landscapeHeight,
        xOffset = x,
        yOffset = y,
        cornerRadius = portrait.landscapeCornerRadius,
        opacity = portrait.landscapeOpacity,
        circlePosition = innerCircleSide(placedSide, mirrorCirclePosition(portrait.circlePosition, state.reversed))
    )
}

fun ColorIslandSettings.landscapePillSide(): String =
    when (landscapePillPosition) {
        ColorIslandSettings.LANDSCAPE_POSITION_LEFT -> ColorIslandSettings.LANDSCAPE_POSITION_LEFT
        ColorIslandSettings.LANDSCAPE_POSITION_RIGHT -> ColorIslandSettings.LANDSCAPE_POSITION_RIGHT
        else -> ColorIslandSettings.LANDSCAPE_POSITION_MIDDLE
    }

internal fun landscapePillBaseX(
    side: String,
    pillWidthDp: Float,
    screenWidthDp: Float,
    edgeInsetDp: Float,
    cameraXDp: Float?,
    useCamera: Boolean
): Float {
    if (useCamera && cameraXDp != null) return cameraXDp
    val cornerX = (screenWidthDp / 2f - edgeInsetDp - pillWidthDp / 2f).coerceAtLeast(0f)
    return when (side) {
        ColorIslandSettings.LANDSCAPE_POSITION_LEFT -> -cornerX
        ColorIslandSettings.LANDSCAPE_POSITION_RIGHT -> cornerX
        else -> 0f
    }
}

private const val CENTRE_BAND_DP = LandscapeClassicPulse.CENTRE_BAND_DP

fun collapsedCompanionSizeDp(settings: ColorIslandSettings): Float = minOf(settings.width, settings.height)
fun OrientationState.edgeCamera(
    tuning: EdgePillTuning = EdgePillTuning(),
    withContent: Boolean = false
): EdgeCamera? {
    if (!isLandscape || screenWidthDp <= 0f || screenHeightDp <= 0f) return null
    return EdgePillLayoutMath.resolveCamera(
        cameraXOffsetDp = camera?.xOffsetDp,
        cameraCenterYDp = camera?.centerYDp,
        cameraWidthDp = camera?.widthDp ?: 0f,
        cameraLengthDp = camera?.lengthDp ?: 0f,
        tuning = tuning,
        withContent = withContent,
        rotationOnLeft = rotationSide == ColorIslandSettings.LANDSCAPE_POSITION_LEFT,
        screenWidthDp = screenWidthDp,
        screenHeightDp = screenHeightDp
    )
}

fun ColorIslandSettings.withEdgePill(camera: EdgeCamera): ColorIslandSettings = copy(
    idleCutout = false,
    width = camera.pillWidthDp,
    height = camera.pillHeightDp,
    cornerRadius = camera.tuning.cornerRadiusDp,
    opacity = camera.tuning.opacity,
    xOffset = 0f,
    yOffset = 0f,
    enableNotchMode = false
)
