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
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.HapticKind
import com.victhorcaius.colorisland.util.UnlockScan
import kotlin.math.PI
import kotlin.math.asin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the island asks of the world around it. */
interface IslandWorld {
    fun tap()
    fun close()
    fun hide()
    fun reveal()
    fun turn(step: Int): Boolean
    fun canTurn(): Boolean
    fun hold(on: Boolean)
    fun engage()
    fun openShade()
    fun openApp(card: IslandNotification)
    fun buzz(kind: HapticKind)
    fun unlockDone(session: Int)
}

class IslandLook(
    val speed: AnimationSpeed = AnimationSpeed.NORMAL,
    val lyrics: Boolean = true,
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

private class Goal(val width: Float, val height: Float, val top: Float, val radius: Float) {
    fun extent(frame: IslandFrame) =
        Extent(frame.centreX - width / 2f, top, frame.centreX + width / 2f, top + height, radius)
}

/** The one black shape. It is only ever drawn from these numbers, so it cannot be in two places. */
@Stable
internal class Blob(frame: IslandFrame) {
    val width = Animatable(frame.hole.size * REST)
    val height = Animatable(frame.hole.size * REST)
    val top = Animatable(frame.centreY - frame.hole.size * REST / 2f)
    val radius = Animatable(frame.hole.size)
    val seen = Animatable(0f)

    /** 0..1: a finger is pushing the capsule into the lens. */
    val push = Animatable(0f)

    /** Px, a finger is lifting the card. */
    val lift = Animatable(0f)

    /** Px, a finger is moving on to the next event. */
    val slide = Animatable(0f)

    /** 0 the black of the capsule .. 1 the glass of an open card. */
    val clear = Animatable(0f)

    /** Where a finger lies on a card, window px, the light it makes there and how far the card gives way under it. */
    var light by mutableStateOf(Offset.Zero)
    val lit = Animatable(0f)
    val press = Animatable(0f)

    /** It is the tile of an unlock, which opens and closes in two steps. */
    var tile = false

    /** What the shape was last. */
    var was = Stage.Hidden

    /** The capsule that stays at the lens while another app's card is open below it. */
    var resting by mutableStateOf<Extent?>(null)

    fun extent(frame: IslandFrame): Extent {
        val full = width.value
        val give = 1f - 0.03f * press.value * clear.value
        val w = (full + (frame.dotSize - full) * push.value) * give
        val h = height.value * give
        val middle = top.value + height.value / 2f + lift.value * 0.6f
        return Extent(
            frame.centreX - w / 2f, middle - h / 2f, frame.centreX + w / 2f, middle + h / 2f, min(radius.value, min(w, h) / 2f)
        )
    }

    /** What the island covers of the status bar. A card hangs below it. */
    fun cover(frame: IslandFrame): Extent? {
        if (seen.value <= 0f) return null
        return extent(frame).takeIf { it.top < frame.hole.bottom } ?: resting
    }

    companion object {
        /** At rest the shape hides inside the lens. */
        const val REST = 0.86f
    }
}

private class BlobShape(private val e: Extent) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(e.left, e.top, e.right, e.bottom, CornerRadius(e.radius)))
}

private sealed interface Face {
    data object None : Face
    data class Dot(val key: String) : Face
    data class Capsule(val key: String) : Face
    data class Card(val key: String) : Face
    data class Unlock(val session: Int, val kind: UnlockScan.Kind) : Face
}

private fun faceOf(scene: Scene): Face = when (scene.stage) {
    Stage.Hidden -> Face.None
    Stage.Dot -> Face.Dot(scene.card?.key.orEmpty())
    Stage.Capsule -> Face.Capsule(scene.card?.key.orEmpty())
    Stage.Card -> Face.Card(scene.card?.key.orEmpty())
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
    /** Where the shape is going, told once before it starts moving. */
    onGoal: (Scene, Extent) -> Unit = { _, _ -> },
    /** Every frame: where the shape is, null while it is gone. */
    onExtent: (Extent?) -> Unit = {},
    onRest: (Stage) -> Unit = {}
) {
    val blob = remember { Blob(frame) }
    val sizes = remember { mutableStateMapOf<Face, IntSize>() }
    val face = faceOf(scene)
    val goal = goalOf(scene, face, frame, sizes[face])
    val faceNow by rememberUpdatedState(face)
    val sceneNow by rememberUpdatedState(scene)
    val frameNow by rememberUpdatedState(frame)
    val report by rememberUpdatedState(onExtent)
    val aim by rememberUpdatedState(onGoal)
    val rest by rememberUpdatedState(onRest)
    val scope = rememberCoroutineScope()
    val slow = look.speed.userDurationMs(1000) / 1000f
    val more = if (scene.stage == Stage.Card && scene.whole) scene.others.take(MORE_CARDS) else emptyList()
    val moreHeight = remember { mutableIntStateOf(0) }

    LaunchedEffect(goal?.width, goal?.height, goal?.top, goal?.radius, face::class) {
        if (goal == null) return@LaunchedEffect
        blob.moveTo(goal, face, look.speed, frameNow)
        rest(faceStage(face))
    }
    val glass = LocalGlass.current
    val pane = remember(glass, glass.blurs) { glass.pane() }
    val tint by animateColorAsState(cardTint(scene.card), tween(400), label = "tint")
    val trail = remember { Trail() }.also { it.step(face) }
    val under = if (more.isEmpty()) 0 else moreHeight.intValue
    LaunchedEffect(goal?.width, goal?.height, goal?.top, face::class, under) {
        if (goal != null) aim(sceneNow, goal.extent(frameNow).let { it.copy(bottom = it.bottom + under) })
    }
    LaunchedEffect(face) {
        sizes.keys.retainAll { it == face || it is Face.Capsule || it is Face.Card }
        launch { if (blob.slide.value != 0f) blob.slide.animateTo(0f, spring(0.9f, 500f)) }
        blob.push.takeIf { face !is Face.Capsule || it.value != 0f }?.animateTo(0f, spring(0.9f, 420f))
    }
    LaunchedEffect(Unit) {
        snapshotFlow { blob.cover(frameNow) }.collectLatest { report(it) }
    }

    CompositionLocalProvider(
        // The island has fixed room around the lens, a large system font must not push it apart
        LocalDensity provides Density(frame.density, LocalDensity.current.fontScale.coerceIn(0.9f, 1.1f)),
        LocalAwake provides look.awake
    ) {
        Box(Modifier.fillMaxSize().islandGestures(scope, blob, { sceneNow }, { frameNow }, world)) {
            Brackets(blob, frame, scene.stage == Stage.Capsule && scene.others.isNotEmpty())
            Resting(blob, scene.others.firstOrNull().takeIf { scene.stage == Stage.Card && !scene.whole }, frame, look, slow)
            MoreCards(more, blob, frame, look, world, actions, slow) { moreHeight.intValue = it }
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
                            alpha = look2.alpha.value * (1f - (blob.push.value * 1.7f).coerceIn(0f, 1f))
                            translationX = blob.slide.value
                            follow(shown, trail, blob, frame, sizes[shown], look2.alpha.value)
                            val r = look2.blur.value * density
                            renderEffect = if (r > 0.6f) BlurEffect(r, r, TileMode.Decal) else null
                        }
                    ) {
                        FaceContent(
                            shown, scene, frame, look, world, actions, onTyping,
                            Modifier.onSizeChanged { sizes[shown] = it }
                        )
                    }
                }
            }
        }
    }
}

private const val MORE_CARDS = 3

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
        }
        shown is Face.Capsule && trail.now is Face.Card -> {
            // The capsule stays at the lens and draws together while the card leaves it
            middle = frame.centreY
            s = 0.6f + 0.4f * alpha
        }
        shown is Face.Capsule -> {
            middle = frame.centreY
            s = (e.width / own.width).coerceIn(0.1f, 1.15f)
        }
        else -> return
    }
    transformOrigin = TransformOrigin(frame.centreX / size.width, middle / size.height)
    scaleX = s
    scaleY = s
}

/** Something more is there: ColorOS sets the capsule in flat round brackets then. */
@Composable
private fun Brackets(blob: Blob, frame: IslandFrame, on: Boolean) {
    val seen by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "brackets")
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
        val alpha = (seen * (1f - blob.push.value * 2f)).coerceIn(0f, 1f)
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

/** The other apps' cards, one below the other under the open one. They follow its lower edge. */
@Composable
private fun MoreCards(
    cards: List<IslandNotification>,
    blob: Blob,
    frame: IslandFrame,
    look: IslandLook,
    world: IslandWorld,
    actions: CardActions,
    slow: Float,
    onHeight: (Int) -> Unit
) {
    var kept by remember { mutableStateOf(cards) }
    if (cards.isNotEmpty() && kept != cards) kept = cards
    if (kept.isEmpty()) return
    fun ms(base: Int) = (base * slow).roundToInt().coerceAtLeast(1)
    Column(
        Modifier.placedAt(frame.cardLeft, 0f).graphicsLayer { translationY = blob.extent(frame).bottom }.onSizeChanged { onHeight(it.height) }
    ) {
        kept.forEachIndexed { i, card ->
            key(card.key) {
                AnimatedVisibility(
                    remember { MutableTransitionState(false) }.apply { targetState = cards.isNotEmpty() },
                    enter = fadeIn(tween(ms(200), ms(110 + 50 * i))) +
                        scaleIn(tween(ms(360), ms(70 + 50 * i), Flow), 0.72f, TransformOrigin(0.5f, 0f)) +
                        slideInVertically(tween(ms(360), ms(40 + 40 * i), Flow)) { -it / 2 },
                    exit = fadeOut(tween(ms(120))) + scaleOut(tween(ms(220), easing = Middle), 0.7f, TransformOrigin(0.5f, 0f))
                ) {
                    Box(
                        Modifier.padding(top = 8.dp).glassCard(card, blob, frame)
                            .clickable(remember { MutableInteractionSource() }, null) { world.openApp(card) }
                    ) {
                        CardFace(
                            card,
                            CardStage(frame, actions, look.private, false, false, {}, onDone = { world.close() }, onTouched = { world.engage() })
                        )
                    }
                }
            }
        }
    }
    LaunchedEffect(cards.isEmpty()) {
        if (cards.isEmpty()) {
            delay(ms(320).toLong())
            kept = emptyList()
        }
    }
}

@Composable
private fun Modifier.glassCard(card: IslandNotification, blob: Blob, frame: IslandFrame): Modifier {
    val glass = LocalGlass.current
    val pane = remember(glass, glass.blurs) { glass.pane() }
    val tint = cardTint(card)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { place[0] = it }.clip(RoundedCornerShape(frame.cardRadius)).drawBehind {
        val at = place[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        glassBody(Extent(0f, 0f, size.width, size.height, frame.cardRadius), 1f, pane, tint, Light(blob.light - at, blob.lit.value))
    }
}

private fun faceStage(face: Face): Stage = when (face) {
    Face.None -> Stage.Hidden
    is Face.Dot -> Stage.Dot
    is Face.Capsule -> Stage.Capsule
    is Face.Card -> Stage.Card
    is Face.Unlock -> Stage.Unlock
}

/** Null until the content has been measured once. */
private fun goalOf(scene: Scene, face: Face, frame: IslandFrame, size: IntSize?): Goal? {
    fun round(d: Float) = Goal(d, d, frame.centreY - d / 2f, d / 2f)
    return when (face) {
        Face.None -> round(frame.hole.size * Blob.REST)
        is Face.Dot -> round(frame.dotSize)
        is Face.Unlock -> frame.scanTile().let { Goal(it.width, it.height, frame.capsuleTop, frame.scanRadius()) }
        is Face.Capsule -> size?.let {
            Goal(it.width.toFloat(), frame.capsuleHeight, frame.centreY - frame.capsuleHeight / 2f, frame.capsuleHeight / 2f)
        }
        is Face.Card -> size?.let { Goal(frame.cardWidth, it.height.toFloat(), frame.cardTop, frame.cardRadius) }
    }.takeIf { scene.stage == faceStage(face) }
}

/** The curve nearly everything of the ColorOS island moves on, and the plainer one it uses for going away. */
private val Flow = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
private val Middle = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)
private val Return = CubicBezierEasing(0.6f, 0f, 0.1f, 1f)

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
    if (face != Face.None && seen.value < 1f) seen.snapTo(1f)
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
                if (from != Stage.Card) go(
                    goal.width * 1.03f, goal.height * 1.03f, goal.top - goal.height * 0.015f, goal.radius, ms(300), Flow
                )
                go(goal.width, goal.height, goal.top, goal.radius, ms(300), Flow)
            }
            is Face.Capsule -> {
                if (from == Stage.Card) {
                    go(min(80f * frame.density, goal.width), goal.height, goal.top, goal.radius, ms(330), Middle, Return)
                    go(goal.width + extra * 0.7f, goal.height, goal.top, goal.radius, ms(220), Flow)
                    go(goal.width, goal.height, goal.top, goal.radius, ms(420), Flow)
                } else if (from == Stage.Capsule) {
                    go(goal.width, goal.height, goal.top, goal.radius, ms(320), Flow)
                } else {
                    go(goal.width + extra, goal.height, goal.top, goal.radius, ms(300), Flow)
                    go(goal.width, goal.height, goal.top, goal.radius, ms(500), Flow)
                }
            }
            else -> if (from == Stage.Card) go(goal.width, goal.height, goal.top, goal.radius, ms(340), Middle, Return)
            else go(goal.width, goal.height, goal.top, goal.radius, ms(300), Flow)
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
    measured: Modifier
) {
    // What is on its way out keeps showing the event it was about
    val card = remember(shown) { Held() }.of(scene, shown)
    when (shown) {
        Face.None -> Unit
        is Face.Dot -> if (card != null) DotFace(card, with(LocalDensity.current) { frame.dotSize.toDp() }, Modifier.centredAt(frame.centreX, frame.centreY))
        is Face.Capsule -> if (card != null) {
            CapsuleFace(card, frame, look.private, Modifier.centredAt(frame.centreX, frame.centreY).then(measured))
        }
        is Face.Card -> if (card != null) {
            CardFace(
                card,
                CardStage(frame, actions, look.private, look.lyrics, look.typing, onTyping, onDone = { world.close() }, onTouched = { world.engage() }),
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

/** A ring of the app's own colours around the lens: its picture, of which the lens leaves only the rim. */
@Composable
private fun DotFace(card: IslandNotification, size: Dp, modifier: Modifier) {
    val picture = pictureOf(card)
    if (picture != null) Picture(picture, size, modifier = modifier)
    else Box(modifier.size(size).clip(CircleShape).background(signOf(card).color))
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

private enum class Way { None, Push, Turn, Up, Down, Reveal }

private fun Modifier.islandGestures(
    scope: CoroutineScope,
    blob: Blob,
    scene: () -> Scene,
    frame: () -> IslandFrame,
    world: IslandWorld
) = pointerInput(world) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val at = frame()
        val density = at.density
        val slop = 7f * density
        val stage = scene().stage
        if (stage == Stage.Unlock) return@awaitEachGesture
        world.hold(true)
        val onCard = stage == Stage.Card
        if (onCard) {
            blob.light = down.position
            scope.launch { blob.lit.animateTo(1f, tween(130)) }
            scope.launch { blob.press.animateTo(1f, spring(0.8f, 480f)) }
        }
        val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
        var way = Way.None
        var moved = Offset.Zero
        var last: PointerInputChange = down
        var taken = false
        // Which half of the capsule the finger landed on decides where the lens is from there
        val side = if (down.position.x < at.centreX) -1f else 1f
        try {
            while (true) {
                val event = awaitPointerEvent(if (way == Way.None) PointerEventPass.Main else PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                last = change
                if (onCard) blob.light = change.position
                velocity.addPosition(change.uptimeMillis, change.position)
                if (change.isConsumed && way == Way.None) taken = true
                moved = change.position - down.position
                if (way == Way.None && !taken && moved.getDistance() > slop) {
                    way = wayOf(stage, moved, side, world)
                    // A swipe that leads nowhere moves nothing at all
                    if (way == Way.None) taken = true
                }
                if (way != Way.None) {
                    change.consume()
                    when (way) {
                        Way.Push -> {
                            val reach = max(blob.width.value / 2f - at.lensGap / 2f, 24f * density)
                            val p = ((-side * moved.x - slop) / reach).coerceIn(0f, 1f)
                            scope.launch { blob.push.snapTo(p) }
                        }
                        Way.Turn -> scope.launch { blob.slide.snapTo(moved.x * 0.55f) }
                        Way.Up -> if (stage == Stage.Card) scope.launch { blob.lift.snapTo(min(0f, moved.y + slop)) }
                        else -> Unit
                    }
                }
                if (change.changedToUp() || !change.pressed) break
            }
        } finally {
            world.hold(false)
            if (onCard) {
                scope.launch { blob.lit.animateTo(0f, tween(460)) }
                scope.launch { blob.press.animateTo(0f, spring(0.5f, 340f)) }
            }
        }
        val speed = velocity.calculateVelocity()
        val fast = 420f * density
        when (way) {
            Way.None -> if (!taken && !last.isConsumed && moved.getDistance() <= slop) when (stage) {
                Stage.Card -> scene().card?.let(world::openApp)
                Stage.Hidden, Stage.Dot, Stage.Capsule -> {
                    if (scene().stage != Stage.Hidden || scene().waiting) world.buzz(HapticKind.Expand)
                    world.tap()
                }
                Stage.Unlock -> Unit
            }
            Way.Push -> if (blob.push.value > 0.38f || -side * speed.x > fast) {
                world.buzz(HapticKind.Collapse)
                world.hide()
            } else scope.launch { blob.push.animateTo(0f, spring(0.7f, 420f)) }
            Way.Turn -> {
                val step = if (moved.x < 0f) 1 else -1
                if (abs(moved.x) > 44f * density || abs(speed.x) > fast) {
                    if (world.turn(step)) world.buzz(HapticKind.Swipe)
                }
                scope.launch { blob.slide.animateTo(0f, spring(0.85f, 420f)) }
            }
            Way.Up -> {
                if (stage == Stage.Card) {
                    if (moved.y < -36f * density || speed.y < -fast) {
                        world.buzz(HapticKind.Collapse)
                        world.close()
                    }
                    scope.launch { blob.lift.animateTo(0f, spring(0.85f, 380f)) }
                } else {
                    world.buzz(HapticKind.Collapse)
                    world.hide()
                }
            }
            Way.Down -> if (moved.y > 14f * density || speed.y > fast) {
                if (stage == Stage.Capsule) {
                    world.buzz(HapticKind.Expand)
                    world.tap()
                } else world.openShade()
            }
            Way.Reveal -> if (abs(moved.x) > 12f * density || abs(speed.x) > fast) {
                world.buzz(HapticKind.Expand)
                world.reveal()
            }
        }
    }
}

private fun wayOf(stage: Stage, moved: Offset, side: Float, world: IslandWorld): Way {
    val sideways = abs(moved.x) > abs(moved.y) * 1.1f
    return when (stage) {
        Stage.Capsule -> when {
            sideways && moved.x * side < 0f -> Way.Push
            sideways -> if (world.canTurn()) Way.Turn else Way.None
            moved.y < 0f -> Way.Up
            else -> Way.Down
        }
        Stage.Card -> when {
            sideways -> if (world.canTurn()) Way.Turn else Way.None
            moved.y < 0f -> Way.Up
            else -> Way.None
        }
        Stage.Hidden, Stage.Dot -> if (sideways) Way.Reveal else if (moved.y > 0f) Way.Down else Way.None
        Stage.Unlock -> Way.None
    }
}
