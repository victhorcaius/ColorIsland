/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.LyricLine
import com.victhorcaius.colorisland.model.say
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.HapticKind
import com.victhorcaius.colorisland.util.UnlockScan
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the island asks of the world around it. */
interface IslandWorld {
    fun tap()

    /** The bubble was tapped, [card] is in it. */
    fun choose(card: IslandNotification)

    /** The open island is to go on with [card], which had no room on the screen. */
    fun turnTo(card: IslandNotification)
    fun close()
    fun hide()

    /** A swipe to the side has ended, [way] 1 to the left, -1 to the right. */
    fun swipe(way: Int): Swiped

    /** A finger is on the island, or has left it. */
    fun hold(on: Boolean)
    fun engage()

    /** The open card stays a while longer. */
    fun keep() {}
    fun openShade()
    fun openApp(card: IslandNotification)

    /** The system's list of speakers and headphones. */
    fun chooseOutput(card: IslandNotification)
    fun buzz(kind: HapticKind)
    fun unlockDone(session: Int)
}

class IslandLook(
    val speed: AnimationSpeed = AnimationSpeed.NORMAL,
    val lyrics: Boolean = true,
    /** The words run along below the capsule for as long as the song plays. */
    val strip: Boolean = false,
    /** Together with the line that comes next. */
    val stripTwo: Boolean = false,
    /** Lyrics from elsewhere than the net, for trying things out. */
    val words: ((IslandNotification) -> List<LyricLine>)? = null,
    /** How many other events stand beside the capsule as bubbles; without any two small brackets say that there is more. */
    val bubbles: Int = 2,
    /** Covers turn while the music plays. */
    val spin: Boolean = true,
    /** The black at the lens never goes away by itself, neither without an event nor while a card is open below it. */
    val always: Boolean = false,
    /** Locked, and no text is to be seen. */
    val private: Boolean = false,
    val awake: Boolean = true,
    val typing: Boolean = false
)

/** Where the black shape is on the window, px. */
data class Extent(val left: Float, val top: Float, val right: Float, val bottom: Float, val radius: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

private class Goal(val width: Float, val height: Float, val top: Float, val radius: Float, val card: Boolean = false) {
    fun extent(frame: IslandFrame) =
        (if (card) frame.cardCentreX else frame.centreX).let { x -> Extent(x - width / 2f, top, x + width / 2f, top + height, radius) }
}

/** The one black shape. It is only ever drawn from these numbers, so it cannot be in two places. */
@Stable
internal class Blob(frame: IslandFrame) {
    val width = Animatable(frame.restSize)
    val height = Animatable(frame.restSize)
    val top = Animatable(frame.restTop)
    val radius = Animatable(frame.hole.size)
    val seen = Animatable(0f)

    /** 0 the black of the capsule .. 1 the glass of an open card. */
    val clear = Animatable(0f)

    /** Where a finger lies on a card, window px, the light it makes there and how far the card gives way under it. */
    var light by mutableStateOf(Offset.Zero)
    val lit = Animatable(0f)
    val press = Animatable(0f)

    /** A short bounce at the lens, 0 at rest. */
    val beat = Animatable(0f)

    /** 0..1: how far the bubbles have come out of the capsule. */
    val right = Animatable(0f)
    val left = Animatable(0f)

    /** It is the tile of an unlock, which opens and closes in two steps. */
    var tile = false

    /** Its size changes. */
    val moving: Boolean get() = width.isRunning || height.isRunning

    /** What the shape was last. */
    var was = Stage.Hidden

    /** The capsule that stays at the lens while another app's card is open below it. */
    var resting by mutableStateOf<Extent?>(null)

    fun extent(frame: IslandFrame): Extent {
        val give = 1f - 0.03f * press.value * clear.value
        val bounce = 1f + 0.055f * beat.value * (1f - clear.value)
        val w = width.value * give * bounce
        val h = height.value * give * bounce
        val middle = top.value + height.value / 2f
        val x = centre(frame)
        return Extent(x - w / 2f, middle - h / 2f, x + w / 2f, middle + h / 2f, min(radius.value, min(w, h) / 2f))
    }

    /** It leaves the lens for the middle of the screen while it becomes a card. */
    fun centre(frame: IslandFrame): Float = frame.centreX + (frame.cardCentreX - frame.centreX) * clear.value

}

/** At rest the shape hides inside the lens. Where there is none it is small, and gone altogether a moment later. */
private val IslandFrame.restSize: Float get() = hole.size * if (lens) 0.86f else 0.5f

/** Without a lens it comes down from the edge together with the status bar and leaves the same way. */
private val IslandFrame.restTop: Float get() = if (lens) centreY - restSize / 2f else -restSize - 2f * density

internal class BlobShape(private val e: Extent) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(e.left, e.top, e.right, e.bottom, CornerRadius(e.radius)))
}

private sealed interface Face {
    data object None : Face
    data class Dot(val key: String) : Face
    data class Capsule(val key: String) : Face
    data object Plain : Face
    data class Card(val key: String, val brief: Boolean = false) : Face {
        /** The two sizes of a card are built apart from each other. */
        val body: String get() = if (brief) "$key brief" else key
    }
    data class Unlock(val session: Int, val kind: UnlockScan.Kind) : Face
}

private fun faceOf(scene: Scene): Face = when (scene.stage) {
    Stage.Hidden -> Face.None
    Stage.Dot -> Face.Dot(scene.behind.firstOrNull()?.key.orEmpty())
    Stage.Capsule -> Face.Capsule(scene.card?.key.orEmpty())
    Stage.Plain -> Face.Plain
    Stage.Card -> Face.Card(scene.card?.key.orEmpty(), scene.brief)
    Stage.Unlock -> scene.unlock?.let { Face.Unlock(it.session, it.kind) } ?: Face.None
}

/**
 * Draws a [scene]. The window it sits in is as wide as the screen and starts at its upper edge.
 *
 * All sizes the shape can take are measured first and then animated in the drawing step alone: no text is laid out
 * again while it moves, which is what keeps it even.
 */
@Composable
internal fun IslandView(
    scene: Scene,
    frame: IslandFrame,
    look: IslandLook,
    world: IslandWorld,
    actions: CardActions,
    onTyping: (Boolean) -> Unit = {},
    /** The front camera, when some app uses it: light goes round it. */
    eye: Eye? = null,
    /** Where the shape is going, told once before it starts moving. */
    onGoal: (Scene, Extent) -> Unit = { _, _ -> },
    /** What it covers of the status bar from now on, null for nothing. Told once for each movement. */
    onExtent: (Extent?) -> Unit = {},
    onMoving: (Boolean) -> Unit = {},
    onRest: (Stage) -> Unit = {},
    /** Which touches are for it; the window of the real island takes no others anyway. */
    takes: (Offset) -> Boolean = { true }
) {
    // Another screen, another island: nothing slides over from where it was before the phone was turned
    val blob = remember(frame.lens, frame.screenWidth) { Blob(frame) }
    val sizes = remember { mutableStateMapOf<Face, IntSize>() }
    val face = faceOf(scene)
    val goal = goalOf(scene, face, frame, sizes[face])
    val faceNow by rememberUpdatedState(face)
    val sceneNow by rememberUpdatedState(scene)
    val frameNow by rememberUpdatedState(frame)
    val report by rememberUpdatedState(onExtent)
    val aim by rememberUpdatedState(onGoal)
    val rest by rememberUpdatedState(onRest)
    val mine by rememberUpdatedState(takes)
    val moving by rememberUpdatedState(onMoving)
    val scope = rememberCoroutineScope()
    val slow = look.speed.userDurationMs(1000) / 1000f
    val more = if (scene.stage == Stage.Card && scene.whole) scene.others else emptyList()
    val moreHeight = remember { mutableIntStateOf(0) }
    val room = remember { mutableIntStateOf(0) }
    val bodies = remember { Bodies() }

    LaunchedEffect(blob, goal?.width, goal?.height, goal?.top, goal?.radius, face::class) {
        if (goal == null) return@LaunchedEffect
        moving(true)
        // Cut off at the edge of a window that is still small it would only look like a wide bar
        if (room.intValue < goal.top + goal.height) withTimeoutOrNull(ROOM_MS) {
            snapshotFlow { room.intValue }.first { it >= goal.top + goal.height }
        }
        blob.moveTo(goal, face, look.speed, frameNow)
        moving(false)
        rest(faceStage(face))
    }
    val bubbles = look.bubbles > 0 && scene.stage == Stage.Capsule
    val rightBubble = scene.rightBubble.takeIf { bubbles }
    val leftBubble = scene.leftBubble.takeIf { bubbles }
    val reachRight = if (rightBubble != null) frame.bubbleReach else 0f
    val reachLeft = if (leftBubble != null) frame.bubbleReach else 0f
    // The icons beside the island step back once for each movement, and not with every frame of it
    val beside = blob.resting
    LaunchedEffect(blob, goal?.width, face::class, beside, reachRight, reachLeft) {
        val covers = when {
            face is Face.Card -> beside ?: if (look.always && frame.lens) frame.capsule() else null
            goal == null || face == Face.None -> null
            else -> goal.extent(frameNow).let { it.copy(left = it.left - reachLeft, right = it.right + reachRight) }
        }
        // They come back only when it is out of their way
        if (covers == null) delay(if (face is Face.Card) 160L else (300 * slow).toLong())
        report(covers)
    }
    val glass = LocalGlass.current
    val pane = remember(glass, glass.blurs) { glass.pane() }
    val tint by animateColorAsState(cardTint(scene.card ?: scene.behind.firstOrNull()), tween(400), label = "tint")
    val trail = remember { Trail() }.also { it.step(face) }
    val heart = (face as? Face.Capsule)?.key
    LaunchedEffect(heart) {
        // The size stays, so a small bounce tells that there is something else in it now
        if (heart != null && (trail.before is Face.Capsule || trail.before == Face.Plain)) blob.bounce()
    }
    val under = if (more.isEmpty()) 0 else moreHeight.intValue
    LaunchedEffect(blob, goal?.width, goal?.height, goal?.top, face::class, under, reachRight, reachLeft) {
        if (goal != null) aim(sceneNow, goal.extent(frameNow).let { it.copy(left = it.left - reachLeft, right = it.right + reachRight, bottom = it.bottom + under) })
    }
    LaunchedEffect(face) {
        sizes.keys.retainAll { it == face || it is Face.Capsule || it is Face.Card }
    }
    CompositionLocalProvider(
        // The island has fixed room around the lens, a large system font must not push it apart
        LocalDensity provides Density(frame.density, LocalDensity.current.fontScale.coerceIn(0.9f, 1.1f)),
        LocalAwake provides look.awake,
        LocalSpin provides look.spin
    ) {
        Box(
            Modifier.fillMaxSize().onSizeChanged { room.intValue = it.height }
                .islandGestures(scope, blob, { sceneNow }, { frameNow }, world, { mine(it) }, touched = { bodies.hurry = it })
        ) {
            EyeLight(eye, frame.density)
            if (look.lyrics && look.strip) LyricStrip(
                scene.song, !look.private && scene.stage != Stage.Card && scene.stage != Stage.Unlock, look.stripTwo, blob, frame, slow, look.words
            )
            if (look.bubbles > 0) {
                Bubble(rightBubble, blob, blob.right, 1f, frame, slow)
                Bubble(leftBubble, blob, blob.left, -1f, frame, slow)
            }
            else Brackets(blob, frame, scene.stage == Stage.Capsule && scene.others.isNotEmpty())
            val ground = look.always && frame.lens && (scene.stage == Stage.Card || scene.stage == Stage.Capsule || scene.stage == Stage.Plain)
            Ground(ground, scene.stage, frame, slow)
            Resting(blob, scene.others.firstOrNull().takeIf { scene.stage == Stage.Card && !scene.whole }, frame, look, slow)
            // What a tap would open, the first card and the ones below it
            val away = scene.stage == Stage.Hidden || scene.stage == Stage.Dot || scene.stage == Stage.Plain
            val next = if (scene.stage == Stage.Capsule) scene.card else scene.behind.firstOrNull()
            Ahead(next, bodies, frame, look, world, actions, slow, Modifier.onSizeChanged { size -> next?.let { sizes[Face.Card(it.key)] = size } })
            MoreCards(
                if (away) scene.behind.drop(1) else scene.others,
                more.isNotEmpty(), if (goal == null) Int.MAX_VALUE else (room.intValue - goal.top - goal.height - (if (frame.lens) 26f else 10f) * frame.density).toInt(),
                bodies, blob, frame, look, world, actions, slow
            ) { moreHeight.intValue = it }
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = blob.seen.value
                    shape = BlobShape(blob.extent(frame))
                    clip = true
                }.drawBehind {
                    glassBody(blob.extent(frame), blob.clear.value, pane, tint, Light(blob.light, blob.lit.value))
                }
            ) {
                AnimatedContent(
                    face, Modifier.fillMaxSize(),
                    transitionSpec = {
                        change(initialState, targetState, sceneNow.turn, slow) using null
                    },
                    contentAlignment = Alignment.TopCenter, label = "face"
                ) { shown ->
                    val look2 = faceLook(shown, trail, scene.turn != 0, slow)
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            // The others fade by themselves, see below
                            if (shown is Face.Unlock) alpha = look2.alpha.value
                            follow(shown, trail, blob, frame, sizes[shown], look2.alpha.value)
                        }
                    ) {
                        FaceContent(
                            shown, scene, frame, look, world, actions, onTyping, bodies,
                            // Blur and fade are a layer of their own, no larger than what is in it
                            Modifier.onSizeChanged { sizes[shown] = it }.graphicsLayer {
                                alpha = look2.alpha.value
                                picture(blob.moving)
                                val r = look2.blur.value * density
                                renderEffect = if (r > 0.6f) BlurEffect(r, r, TileMode.Decal) else null
                            }
                        )
                    }
                }
            }
        }
    }
}

/** As many as there is room for. */
private const val MORE_CARDS = 4

/**
 * While it grows or shrinks it is one picture that is stretched. Else every letter would be drawn anew for every size on the
 * way, and that takes longer than a frame when there are several cards.
 */
private fun GraphicsLayerScope.picture(moving: Boolean) {
    compositingStrategy = if (moving) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}

/** So little that nobody sees it, and still the phone has to draw all of it. */
private const val UNSEEN = 0.004f

/** Which face came before the present one: how it comes and goes depends on that. */
private class Trail {
    var now: Face = Face.None
    var before: Face = Face.None

    fun step(face: Face) {
        if (face == now) return
        before = now
        now = face
    }
}

private class FaceLook(val alpha: State<Float>, val blur: State<Float>)

/** ColorOS lets a face come out of a blur and go back into one, together with the shape around it. */
@Composable
private fun AnimatedVisibilityScope.faceLook(shown: Face, trail: Trail, turned: Boolean, slow: Float): FaceLook {
    fun ms(base: Int) = (base * slow).roundToInt().coerceAtLeast(1)
    val leaving = trail.now != shown
    val other = if (leaving) trail.now else trail.before
    val sideways = turned && other::class == shown::class
    val spec: FiniteAnimationSpec<Float> = when {
        shown is Face.Unlock -> if (leaving) tween(ms(170), easing = LinearOutSlowInEasing) else snap()
        sideways -> if (leaving) tween(ms(130)) else tween(ms(200), ms(40))
        leaving -> if (shown is Face.Card) tween(ms(300), easing = Middle) else tween(ms(180), easing = LinearEasing)
        shown is Face.Card -> tween(ms(300), easing = Middle)
        other is Face.Unlock -> tween(ms(220), ms(230), Flow)
        shown is Face.Capsule && other is Face.Card -> tween(ms(220), ms(300), Flow)
        shown is Face.Dot -> tween(ms(220), ms(90), Flow)
        shown is Face.Capsule -> tween(ms(250), ms(50), Flow)
        else -> tween(ms(160), ms(120))
    }
    val far = when {
        shown is Face.Unlock || shown is Face.Dot -> 0f
        sideways -> 3f
        shown is Face.Card -> 12f
        else -> 9f
    }
    return FaceLook(
        transition.animateFloat({ spec }, label = "alpha") { if (it == EnterExitState.Visible) 1f else 0f },
        transition.animateFloat({ spec }, label = "blur") { if (it == EnterExitState.Visible) 0f else far }
    )
}

/** What is inside grows and shrinks with the shape. */
private fun GraphicsLayerScope.follow(shown: Face, trail: Trail, blob: Blob, frame: IslandFrame, own: IntSize?, alpha: Float) {
    if (own == null || own.width == 0 || size.minDimension <= 0f) return
    val e = blob.extent(frame)
    val middle: Float
    val s: Float
    when {
        shown is Face.Card -> {
            middle = frame.cardTop + own.height / 2f
            s = (e.width / frame.cardWidth).coerceIn(0.4f, 1.1f)
            translationY = (e.top + e.bottom) / 2f - middle
            translationX = blob.centre(frame) - frame.cardCentreX
        }
        shown is Face.Capsule && trail.now is Face.Card -> {
            // The capsule stays at the lens and draws together while the card leaves it
            middle = frame.centreY
            s = 0.6f + 0.4f * alpha
        }
        shown is Face.Dot -> {
            middle = frame.centreY
            s = (e.height / own.height).coerceIn(0.1f, 1.6f)
        }
        shown is Face.Capsule -> {
            middle = frame.centreY
            s = (e.width / own.width).coerceIn(0.1f, 1.15f)
        }
        else -> return
    }
    transformOrigin = TransformOrigin((if (shown is Face.Card) frame.cardCentreX else frame.centreX) / size.width, middle / size.height)
    scaleX = s
    scaleY = s
}

/** It fades where it was when the camera is let go. */
@Composable
private fun EyeLight(eye: Eye?, density: Float) {
    var last by remember { mutableStateOf(eye) }
    if (eye != null && last != eye) last = eye
    last?.let { LensGlow(eye != null, it, density) }
}

/** Something more is there: ColorOS sets the capsule in flat round brackets then. */
@Composable
private fun Brackets(blob: Blob, frame: IslandFrame, on: Boolean) {
    val seen by animateFloatAsState(if (on) 1f else 0f, tween(if (on) 300 else 110), label = "brackets")
    if (seen <= 0.01f) return
    Canvas(Modifier.fillMaxSize()) {
        val e = blob.extent(frame)
        val d = frame.density
        if (blob.seen.value == 0f || blob.clear.value > 0f || e.height > frame.capsuleHeight * 1.3f) return@Canvas
        val tall = 16f * d * (frame.capsuleHeight / (30f * d))
        val r = 38f * d
        val half = asin(tall / 2f / r) * 180f / PI.toFloat()
        val away = (1.5f + 2.8f * seen) * d
        val y = (e.top + e.bottom) / 2f
        val alpha = seen
        for (left in listOf(true, false)) {
            // The middle of the bracket is [away] from the capsule, the circle it is a part of lies on the capsule's side
            val x = if (left) e.left - away + r else e.right + away - r
            drawArc(
                Bracket, if (left) 180f - half else -half, half * 2f, false, Offset(x - r, y - r), Size(2 * r, 2 * r), alpha,
                Stroke(2.6f * d, cap = StrokeCap.Round)
            )
        }
    }
}

private val Bracket = Color(0xEB444444)

private fun IslandFrame.capsule() =
    Extent(centreX - capsuleWidth / 2f, centreY - capsuleHeight / 2f, centreX + capsuleWidth / 2f, centreY + capsuleHeight / 2f, capsuleHeight / 2f)

/**
 * The black at the lens that is always there. Everything comes out of it and goes back into it, and it keeps its place and size
 * meanwhile. It lies below the moving shape, so nobody sees it come: only when a card opens out of the bare lens it grows.
 */
@Composable
private fun Ground(there: Boolean, stage: Stage, frame: IslandFrame, slow: Float) {
    val grown = remember { Animatable(0f) }
    LaunchedEffect(there) {
        if (!there) return@LaunchedEffect grown.snapTo(0f)
        val ms = (320 * slow).roundToInt().coerceAtLeast(1)
        if (stage == Stage.Card) grown.animateTo(1f, tween(ms, ms / 2, Flow)) else {
            delay(ms.toLong())
            grown.snapTo(1f)
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val p = grown.value
        if (p <= 0f) return@Canvas
        val w = frame.hole.size + (frame.capsuleWidth - frame.hole.size) * p
        val h = frame.hole.size + (frame.capsuleHeight - frame.hole.size) * p
        drawRoundRect(Ink.Body, Offset(frame.centreX - w / 2f, frame.centreY - h / 2f), Size(w, h), CornerRadius(h / 2f))
    }
}

/** A card has opened by itself: what the other apps were showing stays at the lens meanwhile. */
@Composable
private fun Resting(blob: Blob, card: IslandNotification?, frame: IslandFrame, look: IslandLook, slow: Float) {
    fun ms(base: Int) = (base * slow).roundToInt().coerceAtLeast(1)
    var kept by remember { mutableStateOf(card) }
    if (card != null) kept = card
    val seen by animateFloatAsState(
        if (card != null) 1f else 0f, if (card != null) tween(ms(320), ms(170), Flow) else tween(ms(110)), label = "resting"
    )
    val shown = kept
    val size = remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(seen > 0.02f, size.value) {
        val w = size.value.width / 2f
        val h = frame.capsuleHeight / 2f
        blob.resting = if (seen > 0.02f && w > 0f) Extent(frame.centreX - w, frame.centreY - h, frame.centreX + w, frame.centreY + h, h) else null
    }
    if (shown == null || seen <= 0.01f) return
    Box(
        Modifier.centredAt(frame.centreX, frame.centreY).onSizeChanged { size.value = it }.graphicsLayer {
            clip = true
            val w = frame.hole.size + (this.size.width - frame.hole.size) * seen
            val h = frame.hole.size + (this.size.height - frame.hole.size) * seen
            shape = BlobShape(
                Extent((this.size.width - w) / 2f, (this.size.height - h) / 2f, (this.size.width + w) / 2f, (this.size.height + h) / 2f, h / 2f)
            )
        }.background(Ink.Body)
    ) { CapsuleFace(shown, frame, look.private, Modifier.graphicsLayer { alpha = ((seen - 0.4f) / 0.6f).coerceIn(0f, 1f) }) }
}

/**
 * The inside of a card, which can move: it is built while nothing is going on and then handed to the island that opens. To
 * build one takes longer than a frame, and the opening would begin with a jerk.
 */
@Stable
private class Body {
    /** Its bars and glows move only while somebody can see them. */
    var awake by mutableStateOf(false)

    /** On the open island now, or on its way out. */
    var open by mutableStateOf(false)
    val content = movableContentOf<IslandNotification, CardStage, Modifier> { card, stage, modifier ->
        CompositionLocalProvider(LocalAwake provides awake) { CardFace(card, stage, modifier) }
    }
}

@Stable
private class Bodies {
    private val all = HashMap<String, Body>()

    /** A finger is on the island: whatever is not built yet is wanted at once. */
    var hurry by mutableStateOf(false)

    fun of(key: String): Body = all.getOrPut(key) { Body() }

    fun keep(key: String?) {
        all.entries.removeAll { it.key != key && !it.value.open }
    }
}

/** The same one as long as nothing in it changes, so that a card is not gone through again only because the island moves. */
@Composable
private fun rememberStage(
    frame: IslandFrame, look: IslandLook, world: IslandWorld, actions: CardActions, first: Boolean = true, typing: Boolean = false,
    onTyping: (Boolean) -> Unit = {}, brief: Boolean = false
): CardStage = remember(frame, look.private, look.lyrics, look.words, world, actions, first, typing, brief) {
    CardStage(
        frame, actions, look.private, look.lyrics && first, typing, onTyping, onDone = { world.close() }, onTouched = { world.engage() }, onKeep = { world.keep() },
        onOutput = { world.chooseOutput(it) }, lines = if (first) 5 else 2, brief = brief, words = look.words
    )
}

/** Hands the pictures of a card to the graphics chip. */
@Composable
private fun PicturesAhead(card: IslandNotification) = LaunchedEffect(card.largeIcon, card.icon, card.media) {
    val still = card.media.lastOrNull { it.inLatestMessage }?.still
    for (picture in listOfNotNull(card.largeIcon, card.icon, still)) if (!picture.isRecycled) picture.prepareToDraw()
}

/** Builds the first card of a closed island, measured but neither drawn nor touched. */
@Composable
private fun Ahead(
    card: IslandNotification?,
    bodies: Bodies,
    frame: IslandFrame,
    look: IslandLook,
    world: IslandWorld,
    actions: CardActions,
    slow: Float,
    measured: Modifier
) {
    var built by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(card?.key, bodies.hurry) {
        if (built != card?.key) {
            built = null
            if (card != null) {
                // Not while something is still on its way
                if (!bodies.hurry) delay((BUILD_AFTER_MS * slow).toLong())
                built = card.key
            }
        }
        bodies.keep(card?.key)
    }
    if (card == null || built != card.key) return
    val body = bodies.of(card.key)
    if (body.open) return
    SideEffect { body.awake = false }
    PicturesAhead(card)
    // A finger is there: its letters and pictures go to the graphics chip before anything has to move
    val warm = bodies.hurry
    Box(
        Modifier.layout { measurable, _ ->
            val p = measurable.measure(Constraints())
            layout(0, 0) {
                if (warm) p.placeWithLayer(frame.cardLeft.roundToInt(), frame.cardTop.roundToInt()) {
                    alpha = UNSEEN
                    picture(true)
                }
            }
        }
    ) { body.content(card, rememberStage(frame, look, world, actions), measured) }
}

/** A window that grows needs a frame or two. */
private const val ROOM_MS = 160L

/**
 * The other apps' cards, one below the other under the open one. They follow its lower edge.
 *
 * They are built while the island rests, too, one card at a time. When it opens they are only drawn.
 */
@Composable
private fun MoreCards(
    all: List<IslandNotification>,
    open: Boolean,
    /** Height left below the first card, px. What does not fit in is left out, not cut off. */
    left: Int,
    bodies: Bodies,
    blob: Blob,
    frame: IslandFrame,
    look: IslandLook,
    world: IslandWorld,
    actions: CardActions,
    slow: Float,
    onHeight: (Int) -> Unit
) {
    fun ms(base: Int) = (base * slow).roundToInt().coerceAtLeast(1)
    val cards = all.take(MORE_CARDS)
    var kept by remember { mutableStateOf(cards) }
    if (cards.isNotEmpty() && kept != cards) kept = cards
    val built = remember { mutableStateListOf<String>() }
    val keys = cards.map { it.key }
    LaunchedEffect(keys, open, bodies.hurry) {
        if (keys.isEmpty()) {
            delay(ms(320).toLong())
            built.clear()
            kept = emptyList()
            return@LaunchedEffect
        }
        built.retainAll(keys)
        // Not while the capsule is still on its way
        if (!open && !bodies.hurry) delay(ms(BUILD_AFTER_MS + 60).toLong())
        for (key in keys) if (key !in built) {
            built += key
            withFrameNanos { }
        }
    }
    if (kept.isEmpty()) return
    val heights = remember { mutableStateMapOf<String, Int>() }
    val ends = kept.runningFold(0) { sum, card -> sum + (heights[card.key] ?: 0) }.drop(1)
    // When not all of them find room, a line below says how many there still are
    val line = (REST_LINE * frame.density).roundToInt()
    val complete = all.size <= kept.size && (ends.lastOrNull() ?: 0) <= left
    val count = if (complete) kept.size else ends.takeWhile { it <= left - line }.size
    val cardsEnd = if (count == 0) 0 else ends[count - 1]
    val rest = all.drop(count)
    val fitting = if (complete) cardsEnd else cardsEnd + line
    LaunchedEffect(fitting) { onHeight(fitting) }
    if (open || !complete) RestLine(rest, open && !complete && left >= line, frame, slow, { world.turnTo(it) }) { blob.extent(frame).bottom + cardsEnd }
    Column(Modifier.placedAt(frame.cardLeft, 0f).graphicsLayer { translationY = blob.extent(frame).bottom }) {
        kept.forEachIndexed { i, card ->
            key(card.key) {
                if (card.key in built) Box(Modifier.onSizeChanged { heights[card.key] = it.height }) {
                    MoreCard(card, i, open && i < count, bodies.hurry && !open, blob, frame, look, world, actions, slow)
                }
            }
        }
    }
}

/** Height of the line under the last card with what is above it, dp. */
private const val REST_LINE = 42f

/** How many are left over. A tap brings them to the front. */
@Composable
private fun RestLine(
    rest: List<IslandNotification>, on: Boolean, frame: IslandFrame, slow: Float, turnTo: (IslandNotification) -> Unit, top: () -> Float
) {
    val seen by animateFloatAsState(if (on) 1f else 0f, tween(((if (on) 260 else 120) * slow).roundToInt(), if (on) (240 * slow).roundToInt() else 0), label = "rest")
    var count by remember { mutableIntStateOf(rest.size) }
    if (on && count != rest.size) count = rest.size
    if (seen <= 0.01f) return
    Box(
        Modifier.placedAt(frame.cardLeft, 0f).graphicsLayer {
            translationY = top()
            alpha = seen
        }.width(with(LocalDensity.current) { frame.cardWidth.toDp() }).height(REST_LINE.dp).padding(top = 8.dp),
        Alignment.TopCenter
    ) {
        Box(
            Modifier.height(32.dp).clip(CircleShape).background(Ink.Body.copy(alpha = 0.86f)).border(0.8.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                .clickable(remember { MutableInteractionSource() }, null) { rest.firstOrNull()?.let(turnTo) }.padding(horizontal = 16.dp),
            Alignment.Center
        ) { Line(say("+$count thông báo", "+$count more"), 13.sp, Ink.Soft) }
    }
}

private const val BUILD_AFTER_MS = 900

@Composable
private fun MoreCard(
    card: IslandNotification,
    place: Int,
    open: Boolean,
    /** It may be wanted in a moment. */
    warm: Boolean,
    blob: Blob,
    frame: IslandFrame,
    look: IslandLook,
    world: IslandWorld,
    actions: CardActions,
    slow: Float
) {
    fun ms(base: Int) = (base * slow).roundToInt().coerceAtLeast(1)
    val out = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (open) out.animateTo(1f, tween(ms(380), ms(50 + 45 * place), Flow)) else out.animateTo(0f, tween(ms(160), easing = Middle))
    }
    val there by remember { derivedStateOf { out.value > 0f } }
    PicturesAhead(card)
    // It fades faster than it moves, both ways
    val seen = { (out.value * 1.8f - 0.1f).coerceIn(0f, 1f) }
    CompositionLocalProvider(LocalAwake provides (look.awake && there)) {
        Box(
            Modifier.layout { measurable, limits ->
                val p = measurable.measure(limits)
                // Measured, but neither drawn nor touched until it is wanted
                layout(p.width, p.height) { if (there || warm) p.place(0, 0) }
            }.graphicsLayer {
                val s = 0.76f + 0.24f * out.value
                alpha = if (warm) max(seen(), UNSEEN) else seen()
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0.5f, 0f)
                translationY = -size.height * 0.42f * (1f - out.value)
            }.padding(top = 8.dp).glassCard(card, blob, frame, seen)
                .clickable(remember { MutableInteractionSource() }, null) { world.openApp(card) }
        ) {
            CardFace(card, rememberStage(frame, look, world, actions, first = false), Modifier.graphicsLayer { picture(out.value < 1f) })
        }
    }
}

@Composable
private fun Modifier.glassCard(card: IslandNotification, blob: Blob, frame: IslandFrame, seen: () -> Float): Modifier {
    val glass = LocalGlass.current
    val pane = remember(glass, glass.blurs) { glass.pane() }
    val tint = cardTint(card)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { place[0] = it }.clip(RoundedCornerShape(frame.cardRadius)).drawWithCache {
        val body = Extent(0f, 0f, size.width, size.height, frame.cardRadius)
        val paint = GlassPaint(body, 1f, pane != null, tint)
        onDrawBehind {
            val lit = blob.lit.value
            val light = if (lit > 0.01f) Light(blob.light - (place[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero), lit) else null
            glassBody(body, 1f, pane, paint, light, seen())
        }
    }
}

private fun faceStage(face: Face): Stage = when (face) {
    Face.None -> Stage.Hidden
    is Face.Dot -> Stage.Dot
    is Face.Capsule -> Stage.Capsule
    Face.Plain -> Stage.Plain
    is Face.Card -> Stage.Card
    is Face.Unlock -> Stage.Unlock
}

/**
 * What takes a touch: the island with a little room for the finger, or the lens when something waits behind it. Null as long
 * as it is not known where the island is going.
 */
internal fun touchArea(scene: Scene, goal: Extent?, f: IslandFrame): Extent? {
    val d = f.density
    fun lens(side: Float) = Extent(f.centreX - f.hole.size / 2f - side * d, 0f, f.centreX + f.hole.size / 2f + side * d, f.hole.bottom + 9f * d, 0f)
    return when (scene.stage) {
        Stage.Unlock -> Extent(0f, 0f, 0f, 0f, 0f)
        Stage.Card -> goal?.copy(bottom = goal.bottom + 2f * d)
        Stage.Capsule, Stage.Plain -> goal?.copy(left = goal.left - 12f * d, top = 0f, right = goal.right + 12f * d, bottom = goal.bottom + 7f * d)
        Stage.Dot -> lens(22f)
        Stage.Hidden -> if (scene.waiting) lens(30f) else Extent(0f, 0f, 0f, 0f, 0f)
    }
}

/** Null until the content has been measured once. */
private fun goalOf(scene: Scene, face: Face, frame: IslandFrame, size: IntSize?): Goal? {
    fun round(d: Float) = Goal(d, d, frame.centreY - d / 2f, d / 2f)
    return when (face) {
        Face.None -> Goal(frame.restSize, frame.restSize, frame.restTop, frame.restSize / 2f)
        is Face.Dot -> round(frame.hole.size)
        is Face.Unlock -> frame.scanTile().let { Goal(it.width, it.height, frame.capsuleTop, frame.scanRadius()) }
        is Face.Capsule, Face.Plain -> Goal(frame.capsuleWidth, frame.capsuleHeight, frame.centreY - frame.capsuleHeight / 2f, frame.capsuleHeight / 2f)
        is Face.Card -> size?.let { Goal(frame.cardWidth, it.height.toFloat(), frame.cardTop, frame.cardRadius, card = true) }
    }.takeIf { scene.stage == faceStage(face) }
}

/** The curve nearly everything of the ColorOS island moves on, and the plainer one it uses for going away. */
private val Flow = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
private val Middle = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)
private val Return = CubicBezierEasing(0.6f, 0f, 0.1f, 1f)

/** Out of the lens straight into a card: slow enough at the beginning to be seen, and it runs out softly. */
private suspend fun Blob.unfold(goal: Goal, from: Float, stiffness: Float) = coroutineScope {
    // What is still inside the lens is nothing to wait for
    if (width.value < from) {
        top.snapTo(top.value + (height.value - from) / 2f)
        width.snapTo(from)
        height.snapTo(from)
    }
    val spec = spring<Float>(1f, stiffness, 0.5f)
    launch { width.animateTo(goal.width, spec) }
    launch { height.animateTo(goal.height, spec) }
    launch { top.animateTo(goal.top, spec) }
    launch { radius.animateTo(goal.radius, spec) }
}

private suspend fun Blob.bounce() {
    beat.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
    beat.animateTo(0f, spring(0.42f, 420f))
}

private suspend fun Blob.go(w: Float, h: Float, t: Float, r: Float, ms: Int, ease: Easing, easeTop: Easing = ease) = coroutineScope {
    launch { width.animateTo(w, tween(ms, easing = ease)) }
    launch { height.animateTo(h, tween(ms, easing = ease)) }
    launch { top.animateTo(t, tween(ms, easing = easeTop)) }
    launch { radius.animateTo(r, tween(ms, easing = ease)) }
}

/**
 * The movements of the ColorOS island. A capsule comes out of the lens 16 dp too wide and settles; a card grows out of it
 * to 103 % and settles, and goes back through a short capsule.
 */
private suspend fun Blob.moveTo(goal: Goal, face: Face, speed: AnimationSpeed, frame: IslandFrame) {
    fun ms(base: Int) = speed.userDurationMs(base)
    val bar = frame.capsuleHeight
    val extra = 16f * frame.density
    if (face != Face.None && frame.lens && seen.value < 1f) seen.snapTo(1f)
    if (tile && face !is Face.Unlock) {
        // Folds up like a shutter, only then does it run together or out to the sides
        tile = false
        coroutineScope {
            launch { radius.animateTo(bar / 2f, tween(ms(190), easing = FastOutSlowInEasing)) }
            height.animateTo(bar * 0.9f, tween(ms(190), easing = FastOutSlowInEasing))
        }
    }
    val from = was
    was = faceStage(face)
    coroutineScope {
        // Without a lens to come out of and to go into it appears and fades
        if (!frame.lens) launch { if (face == Face.None) seen.animateTo(0f, tween(ms(160), ms(300))) else seen.animateTo(1f, tween(ms(120))) }
        if (face !is Face.Card && clear.value > 0f) launch { clear.animateTo(0f, tween(ms(170), easing = LinearEasing)) }
        when (face) {
            is Face.Unlock -> if (!tile) {
                // A short bar first, whatever was there; then it drops open
                tile = true
                go(goal.width * 0.88f, bar, goal.top, bar / 2f, ms(190), FastOutSlowInEasing)
                launch { radius.animateTo(goal.radius, tween(ms(200), easing = FastOutSlowInEasing)) }
                launch { width.animateTo(goal.width, spring(0.86f, speed.stiffness(420f))) }
                launch { height.animateTo(goal.height, spring(0.84f, speed.stiffness(460f))) }
            }
            is Face.Card -> {
                launch { clear.animateTo(1f, tween(ms(230), if (from == Stage.Card) 0 else ms(80), LinearEasing)) }
                if (from == Stage.Hidden || from == Stage.Dot) return@coroutineScope unfold(goal, frame.hole.size, speed.stiffness(290f))
                if (from != Stage.Card) go(
                    goal.width * 1.03f, goal.height * 1.03f, goal.top - goal.height * 0.015f, goal.radius, ms(300), Flow
                )
                go(goal.width, goal.height, goal.top, goal.radius, ms(300), Flow)
            }
            is Face.Capsule, Face.Plain -> {
                if (from == Stage.Card) {
                    go(min(80f * frame.density, goal.width), goal.height, goal.top, goal.radius, ms(330), Middle, Return)
                    go(goal.width + extra * 0.7f, goal.height, goal.top, goal.radius, ms(220), Flow)
                    go(goal.width, goal.height, goal.top, goal.radius, ms(420), Flow)
                } else if (from == Stage.Capsule || from == Stage.Plain || from == Stage.Dot) {
                    go(goal.width, goal.height, goal.top, goal.radius, ms(320), Flow)
                } else {
                    go(goal.width + extra, goal.height, goal.top, goal.radius, ms(300), Flow)
                    go(goal.width, goal.height, goal.top, goal.radius, ms(500), Flow)
                }
            }
            else -> if (from == Stage.Card) go(goal.width, goal.height, goal.top, goal.radius, ms(340), Middle, Return)
            // The status bar draws back slowly, and the island with it
            else go(goal.width, goal.height, goal.top, goal.radius, ms(if (frame.lens) 340 else 440), Flow)
        }
    }
    // Only once it is inside the lens does it go out altogether
    if (face == Face.None) seen.snapTo(0f)
}

/** Only a switch from one app to the next moves sideways; all else is done by [faceLook] and [follow]. */
private fun change(from: Face, to: Face, turn: Int, slow: Float): ContentTransform {
    fun ms(base: Int) = (base * slow).roundToInt().coerceAtLeast(1)
    if (turn == 0 || from::class != to::class || from == to) return EnterTransition.None togetherWith ExitTransition.None
    return slideInHorizontally(tween(ms(260), easing = LinearOutSlowInEasing)) { it / 7 * turn } togetherWith
        slideOutHorizontally(tween(ms(180), easing = FastOutLinearInEasing)) { -it / 7 * turn }
}

@Composable
private fun FaceContent(
    shown: Face,
    scene: Scene,
    frame: IslandFrame,
    look: IslandLook,
    world: IslandWorld,
    actions: CardActions,
    onTyping: (Boolean) -> Unit,
    bodies: Bodies,
    measured: Modifier
) {
    // What is on its way out keeps showing the event it was about
    val card = remember(shown) { Held() }.of(scene, shown)
    when (shown) {
        Face.None, Face.Plain -> Unit
        is Face.Dot -> scene.behind.firstOrNull()?.let {
            DotFace(it, with(LocalDensity.current) { frame.hole.size.toDp() }, Modifier.centredAt(frame.centreX, frame.centreY).then(measured))
        }
        is Face.Capsule -> if (card != null) {
            CapsuleFace(card, frame, look.private, Modifier.centredAt(frame.centreX, frame.centreY).then(measured))
        }
        is Face.Card -> if (card != null) {
            val body = bodies.of(shown.body)
            SideEffect { body.awake = look.awake }
            DisposableEffect(body) {
                body.open = true
                onDispose { body.open = false }
            }
            body.content(
                card,
                rememberStage(frame, look, world, actions, typing = look.typing, onTyping = onTyping, brief = shown.brief),
                Modifier.placedAt(frame.cardLeft, frame.cardTop).then(measured)
            )
        }
        is Face.Unlock -> {
            val state = remember(shown) { HeldUnlock() }.of(scene, shown) ?: return
            UnlockPicture(
                state, look.speed.durationScale,
                onVerdict = { if (it == UnlockScan.Verdict.Match) world.buzz(HapticKind.Lock) },
                onDone = { world.unlockDone(shown.session) },
                Modifier.centredAt(frame.centreX, frame.scanCentreY())
            )
        }
    }
}

private class Held {
    private var last: IslandNotification? = null
    fun of(scene: Scene, face: Face): IslandNotification? {
        if (faceOf(scene) == face || last != null && scene.card?.key == last?.key) last = scene.card ?: last
        return last
    }
}

private class HeldUnlock {
    private var last: UnlockScan.State? = null
    fun of(scene: Scene, face: Face.Unlock): UnlockScan.State? {
        scene.unlock?.takeIf { it.session == face.session }?.let { last = it }
        return last
    }
}

/** Measured free of the window's size, so a small window does not squeeze it. */
private fun Modifier.centredAt(x: Float, y: Float) = layout { measurable, _ ->
    val p = measurable.measure(Constraints())
    layout(p.width, p.height) { p.place((x - p.width / 2f).roundToInt(), (y - p.height / 2f).roundToInt()) }
}

private fun Modifier.placedAt(x: Float, y: Float) = layout { measurable, _ ->
    val p = measurable.measure(Constraints())
    layout(p.width, p.height) { p.place(x.roundToInt(), y.roundToInt()) }
}

// ---- touch

private enum class Way { None, Side, Up, Down }

/** Nothing moves along with the finger: it is watched, and only once it leaves does the island act. */
private fun Modifier.islandGestures(
    scope: CoroutineScope,
    blob: Blob,
    scene: () -> Scene,
    frame: () -> IslandFrame,
    world: IslandWorld,
    takes: (Offset) -> Boolean,
    touched: (Boolean) -> Unit
) = pointerInput(world) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!takes(down.position)) return@awaitEachGesture
        val at = frame()
        val density = at.density
        val slop = 7f * density
        val stage = scene().stage
        if (stage == Stage.Unlock) return@awaitEachGesture
        world.hold(true)
        touched(true)
        val onCard = stage == Stage.Card
        if (onCard) {
            blob.light = down.position
            scope.launch { blob.lit.animateTo(1f, tween(130)) }
            scope.launch { blob.press.animateTo(1f, tween(160, easing = Flow)) }
        }
        val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
        var way = Way.None
        var moved = Offset.Zero
        var last: PointerInputChange = down
        var taken = false
        try {
            while (true) {
                val event = awaitPointerEvent(if (way == Way.None) PointerEventPass.Main else PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                last = change
                if (onCard) blob.light = change.position
                velocity.addPosition(change.uptimeMillis, change.position)
                // A button takes the first touch for itself, that is no reason not to swipe across it
                if (change.isConsumed && way == Way.None && change.uptimeMillis != down.uptimeMillis) taken = true
                moved = change.position - down.position
                if (way == Way.None && !taken && moved.getDistance() > slop) {
                    way = wayOf(stage, moved, scene().brief)
                    if (way == Way.None) taken = true
                }
                if (way != Way.None) change.consume()
                if (change.changedToUp() || !change.pressed) break
            }
        } finally {
            world.hold(false)
            touched(false)
            if (onCard) {
                scope.launch { blob.lit.animateTo(0f, tween(460)) }
                scope.launch { blob.press.animateTo(0f, tween(260, easing = Flow)) }
            }
        }
        val speed = velocity.calculateVelocity()
        val fast = 420f * density
        val far = abs(moved.x) > 16f * density || abs(speed.x) > fast
        // Flung back again: the user has thought better of it
        val meant = far && !(abs(speed.x) > fast && moved.x * speed.x < 0f)
        when (way) {
            Way.None -> if (!taken && !last.isConsumed && moved.getDistance() <= slop) when (stage) {
                Stage.Card -> scene().card?.let(world::openApp)
                Stage.Hidden, Stage.Dot, Stage.Capsule, Stage.Plain -> {
                    val e = blob.extent(at)
                    val room = at.bubbleGap * 0.4f
                    val second = when {
                        stage != Stage.Capsule -> null
                        down.position.x > e.right + room -> scene().rightBubble.takeIf { blob.right.value > 0.6f }
                        down.position.x < e.left - room -> scene().leftBubble.takeIf { blob.left.value > 0.6f }
                        else -> null
                    }
                    if (second != null) {
                        world.buzz(HapticKind.Swipe)
                        world.choose(second)
                    } else if (stage == Stage.Plain && !scene().waiting) {
                        // There is nothing to open, but it has felt the finger
                        world.buzz(HapticKind.Swipe)
                        scope.launch { blob.bounce() }
                    } else {
                        if (scene().stage != Stage.Hidden || scene().waiting) world.buzz(HapticKind.Expand)
                        world.tap()
                    }
                }
                Stage.Unlock -> Unit
            }
            Way.Side -> if (meant) when (world.swipe(if (moved.x < 0f) 1 else -1)) {
                Swiped.ToAnother -> world.buzz(HapticKind.Swipe)
                Swiped.Away -> world.buzz(HapticKind.Collapse)
                Swiped.Back -> world.buzz(HapticKind.Expand)
                Swiped.Nowhere -> Unit
            }
            Way.Up -> if (moved.y < -(if (stage == Stage.Card) 30f else 8f) * density || speed.y < -fast) {
                world.buzz(HapticKind.Collapse)
                if (stage == Stage.Card) world.close() else world.hide()
            }
            Way.Down -> if (moved.y > 14f * density || speed.y > fast) {
                if (stage == Stage.Capsule || stage == Stage.Plain && scene().waiting) {
                    world.buzz(HapticKind.Expand)
                    world.tap()
                } else if (stage == Stage.Card) {
                    // Pulled down the short card shows all there is
                    world.buzz(HapticKind.Expand)
                    world.engage()
                } else world.openShade()
            }
        }
    }
}

private fun wayOf(stage: Stage, moved: Offset, brief: Boolean): Way = when {
    stage == Stage.Unlock -> Way.None
    abs(moved.x) > abs(moved.y) * 1.1f -> Way.Side
    moved.y < 0f -> if (stage == Stage.Hidden || stage == Stage.Dot) Way.None else Way.Up
    else -> if (stage == Stage.Card && !brief) Way.None else Way.Down
}
