/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.app.Activity
import android.content.Context
import android.text.format.DateFormat
import android.view.WindowInsets
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WebAsset
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.island.BrainRules
import com.victhorcaius.colorisland.island.Extent
import com.victhorcaius.colorisland.island.Eye
import com.victhorcaius.colorisland.island.GlassMaker
import com.victhorcaius.colorisland.island.GlassPane
import com.victhorcaius.colorisland.island.Hole
import com.victhorcaius.colorisland.island.HoleFinder
import com.victhorcaius.colorisland.island.IslandFrame
import com.victhorcaius.colorisland.island.IslandLook
import com.victhorcaius.colorisland.island.IslandView
import com.victhorcaius.colorisland.island.IslandWorld
import com.victhorcaius.colorisland.island.LocalGlass
import com.victhorcaius.colorisland.island.Stage
import com.victhorcaius.colorisland.island.Swiped
import com.victhorcaius.colorisland.island.touchArea
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.shelf.LocalShelf
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.HapticKind
import com.victhorcaius.colorisland.util.HapticStrength
import com.victhorcaius.colorisland.util.IslandHaptics
import com.victhorcaius.colorisland.util.quietly
import java.util.Date
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** How the little phone is held and what is on its screen besides the island. */
@Stable
internal class DemoState {
    /** On its side. */
    var side by mutableStateOf(false)

    /** Its status bar is there. */
    var bar by mutableStateOf(true)
    var shade by mutableStateOf(false)

    /** The island is being dragged about instead of used. */
    var adjusting by mutableStateOf(false)

    /** As large as the phone itself, so that the island lies on the real lens. */
    var full by mutableStateOf(false)

    /** Height of the little phone at the top of a page, px. */
    var rest by mutableFloatStateOf(0f)
}

/** The phone this app runs on: its sizes are those of the little one, too. */
private data class Phone(val wide: Float, val tall: Float, val density: Float, val hole: Hole, val bar: Float) {
    fun screenWidth(side: Boolean) = if (side) tall else wide

    /** Where the lens is when it lies on its side. */
    val sideLens: Offset get() = Offset(hole.centreY, wide - hole.centreX)

    fun frame(s: ColorIslandSettings, side: Boolean): IslandFrame =
        if (side) IslandFrame.sideways(tall, density, bar, s.islandWidth, s.islandHeight, wide)
        else IslandFrame.of(wide, density, hole, s.islandX, s.islandY, s.islandWidth, s.islandHeight, bar)
}

@Composable
private fun rememberPhone(): Phone {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val place by HoleFinder.place.collectAsState()
    return remember(place, density) { readPhone(context, density, place) }
}

private fun readPhone(context: Context, density: Float, place: String?): Phone {
    val manager = context.getSystemService(WindowManager::class.java)
    val metrics = context.resources.displayMetrics
    val all = quietly { manager.maximumWindowMetrics.bounds }?.takeIf { !it.isEmpty }
    val w = (all?.width() ?: metrics.widthPixels).toFloat()
    val h = (all?.height() ?: metrics.heightPixels).toFloat()
    val hole = HoleFinder.find(context, place).hole
    val bar = quietly { manager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top } ?: 0
    return Phone(min(w, h), max(w, h), density, hole, max(bar.toFloat(), hole.bottom + 5f * density))
}

private val HIGH = 196.dp
private val LOW = 52.dp
private val CONTROLS = 58.dp

/** How far the page can move before the little phone is as low as it gets, dp. */
internal val DEMO_SHRINKS: Dp = HIGH - LOW

/**
 * A small phone with the real island on it, to be used like a real one: tapped, swiped, turned and dragged about. It shows
 * the settings as they are being tried.
 */
@Composable
internal fun DemoPhone(
    deck: DemoDeck,
    state: DemoState,
    editor: SettingsEditor,
    /** 1 all of it .. 0 as low as it gets while the page below is read. */
    room: () -> Float,
    modifier: Modifier = Modifier
) {
    val phone = rememberPhone()
    val scene by deck.brain.scene.collectAsState()
    var need by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))) {
        val wide = constraints.maxWidth.toFloat()
        val scale = wide / phone.screenWidth(state.side)
        val tall = if (state.side) phone.wide else min(phone.tall, phone.wide * 1.55f)
        val grown = animateFloatAsState(if (need > 0f) min(need, tall) * scale else 0f, spring(0.95f, 420f), label = "need")
        val density = LocalDensity.current
        val high = with(density) { HIGH.toPx() }
        val low = with(density) { LOW.toPx() } + phone.bar * scale
        val base = if (state.side) tall * scale else high
        SideEffect { state.rest = base + with(density) { CONTROLS.toPx() } }
        Wallpaper(state, Modifier.matchParentSize())
        Column {
            Box(
                Modifier.fillMaxWidth().layout { measurable, limits ->
                    // Dragging needs all of it
                    val share = if (state.adjusting) 1f else room()
                    val open = grown.value.let { if (it > 1f) it + 12.dp.toPx() else 0f }
                    val h = max(if (state.side) base else low + (high - low) * share, open).roundToInt()
                    val p = measurable.measure(Constraints.fixed(limits.maxWidth, h))
                    layout(p.width, h) { p.place(0, 0) }
                }.clipToBounds()
            ) {
                Box(
                    Modifier.layout { measurable, limits ->
                        val p = measurable.measure(Constraints.fixed((wide / scale).roundToInt(), tall.roundToInt()))
                        layout(limits.maxWidth, limits.maxHeight) {
                            p.placeWithLayer(0, 0) {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = scale
                                scaleY = scale
                            }
                        }
                    }
                ) { PhoneScreen(deck, state, editor, phone, lens = true) { need = it } }
                val quiet = scene.stage == Stage.Card || scene.stage == Stage.Unlock || state.shade
                Text(
                    hintFor(state, deck, scene.stage, scene.waiting, editor.now), style = AppType.note, textAlign = TextAlign.Center,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 8.dp).graphicsLayer {
                        alpha = if (quiet) 0f else if (state.adjusting || state.side) 1f else ((room() - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    }
                )
            }
            Controls(deck, state, editor, Modifier.height(CONTROLS))
        }
    }
}

/** The same in the size of the phone itself: here the island lies exactly on the lens it will lie on. */
@Composable
internal fun FullDemo(deck: DemoDeck, state: DemoState, editor: SettingsEditor) {
    val phone = rememberPhone()
    val scene by deck.brain.scene.collectAsState()
    val activity = LocalContext.current as? Activity
    BackHandler { state.full = false }
    DisposableEffect(activity) {
        // The clock and icons of the real bar would lie under those of the sample
        val bars = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.hide(WindowInsetsCompat.Type.statusBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.statusBars()) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) {
        val scale = constraints.maxWidth / phone.screenWidth(state.side)
        val tall = constraints.maxHeight / scale
        Wallpaper(state, Modifier.matchParentSize())
        Box(
            Modifier.layout { measurable, limits ->
                val p = measurable.measure(Constraints.fixed(phone.screenWidth(state.side).roundToInt(), tall.roundToInt()))
                layout(limits.maxWidth, limits.maxHeight) {
                    p.placeWithLayer(0, 0) {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = scale
                    }
                }
            }
        ) { PhoneScreen(deck, state, editor, phone, lens = state.side) {} }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                hintFor(state, deck, scene.stage, scene.waiting, editor.now), style = AppType.body, textAlign = TextAlign.Center,
                color = Color.White, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp)
            )
            Controls(deck, state, editor, Modifier.height(CONTROLS))
        }
    }
}

@Composable
private fun hintFor(state: DemoState, deck: DemoDeck, stage: Stage, waiting: Boolean, s: ColorIslandSettings): String = when {
    state.adjusting -> stringResource(R.string.demo_hint_adjust, half(s.islandX), half(s.islandY), s.islandWidth, s.islandHeight, s.clockGap, s.batteryGap)
    deck.still && s.dnd == DndChoice.Off -> stringResource(R.string.demo_hint_dnd)
    !state.bar && state.side -> stringResource(R.string.demo_hint_bar)
    !state.bar -> stringResource(R.string.demo_hint_film)
    deck.cards.isEmpty() -> stringResource(R.string.demo_hint_empty)
    stage == Stage.Card -> stringResource(R.string.demo_hint_card)
    waiting || stage == Stage.Hidden || stage == Stage.Dot -> stringResource(R.string.demo_hint_hidden)
    else -> stringResource(R.string.demo_hint_capsule)
}

private fun half(v: Float): String = (if (v > 0f) "+" else "") + if (v % 1f == 0f) "${v.toInt()}" else "$v"

@Composable
private fun Wallpaper(state: DemoState, modifier: Modifier) {
    // Without a status bar it is a film
    val film = !state.bar && !state.side || state.side
    val a by animateColorAsState(if (film) Color(0xFF0B1B2B) else Color(0xFF0F6FDB), tween(420), label = "a")
    val b by animateColorAsState(if (film) Color(0xFF14513F) else Color(0xFF18A79B), tween(420), label = "b")
    val c by animateColorAsState(if (film) Color(0xFF7A4A2B) else Color(0xFFF2A27E), tween(420), label = "c")
    Canvas(modifier) { drawRect(Brush.linearGradient(listOf(a, b, c))) }
}

// ---- its screen, drawn in the pixels of the real one

/** What lies behind is one soft colour, so there is nothing to blur: it only has to be let through. */
private object ClearGlass : GlassMaker {
    override val blurs = true
    override fun pane(): GlassPane = object : GlassPane {
        override fun draw(canvas: android.graphics.Canvas, e: Extent, strength: Float, seen: Float) = Unit
    }
}

@Composable
private fun PhoneScreen(
    deck: DemoDeck, state: DemoState, editor: SettingsEditor, phone: Phone,
    /** Draws the lens; at full size there is a real one. */
    lens: Boolean,
    /** How far down it needs the screen, px, 0 for no further than usual. */
    onNeed: (Float) -> Unit
) {
    val context = LocalContext.current
    val s = editor.now
    val side = state.side
    val frame = remember(s.islandX, s.islandY, s.islandWidth, s.islandHeight, side, phone) { phone.frame(s, side) }
    val scene by deck.brain.scene.collectAsState()
    var typing by remember { mutableStateOf(false) }
    var finger by remember { mutableStateOf(false) }
    var goal by remember { mutableStateOf<Extent?>(null) }
    var covers by remember { mutableStateOf<Extent?>(null) }
    val busy = finger || scene.stage == Stage.Card

    fun type(on: Boolean) {
        typing = on
        deck.brain.typing(on)
    }
    LaunchedEffect(s, side, state.adjusting, deck.still) {
        deck.settings = s
        deck.brain.rules = BrainRules(!s.idleTimeoutNever && !state.adjusting, s.idleTimeoutMs.toLong(), dot = side, bubbles = s.bubbles, middle = s.middle, always = s.alwaysThere)
        deck.tell()
    }
    val gone = state.shade || deck.camera || deck.still && s.dnd == DndChoice.Off || !state.bar && !busy && (side || s.hideInFullscreen)
    LaunchedEffect(gone) { deck.brain.cover(gone) }
    LaunchedEffect(side) {
        type(false)
        deck.brain.close()
        state.bar = true
    }
    // On its side the status bar leaves by itself, as over a film or a game
    LaunchedEffect(side, state.bar, busy) {
        if (!side || !state.bar || busy) return@LaunchedEffect
        delay(BAR_MS)
        state.bar = false
    }
    LaunchedEffect(state.adjusting) {
        deck.calm = state.adjusting
        if (!state.adjusting) return@LaunchedEffect
        state.side = false
        state.bar = true
        state.shade = false
        if (deck.cards.isEmpty()) listOf(DemoKind.Music, DemoKind.Timer, DemoKind.Torch).forEach(deck::send)
        deck.brain.close()
        deck.brain.reveal()
    }
    LaunchedEffect(scene.stage) { if (scene.stage != Stage.Card && scene.stage != Stage.Unlock) onNeed(if (state.shade) SHADE_DP * phone.density else 0f) }
    LaunchedEffect(state.shade) { onNeed(if (state.shade) SHADE_DP * phone.density else 0f) }
    val look = remember(s, typing) {
        IslandLook(
            speed = AnimationSpeed.fromId(s.animSpeedPortrait), lyrics = s.showMusicLyrics, strip = s.lyricStrip, stripTwo = s.lyricStripTwo, words = DemoWords::of, bubbles = s.bubbles, spin = s.spinCover, effects = s.effects, typing = typing
        )
    }
    val strength by rememberUpdatedState(s.hapticStrength)
    val world = remember(deck, state) {
        object : IslandWorld {
            override fun tap() = deck.brain.tap()
            override fun choose(card: IslandNotification) = deck.brain.choose(card.key)
            override fun turnTo(card: IslandNotification) = deck.brain.turnTo(card.key)
            override fun close() = deck.brain.close()
            override fun hide() = deck.brain.hide()
            override fun swipe(way: Int): Swiped = deck.brain.swipe(way)
            override fun hold(on: Boolean) {
                finger = on
                deck.brain.hold(on)
            }

            override fun engage() = deck.brain.engage()
            override fun keep() = deck.brain.keep()
            override fun openShade() {
                state.shade = true
            }

            override fun openApp(card: IslandNotification) = deck.opened(card)
            override fun chooseOutput(card: IslandNotification) = deck.brain.stepAside()
            override fun buzz(kind: HapticKind) = IslandHaptics.play(context, HapticStrength.fromId(strength), kind)
            override fun unlockDone(session: Int) = deck.unlockDone(session)
        }
    }
    Box(Modifier.fillMaxSize()) {
        StatusBar(phone, side, state.bar, deck, covers.takeIf { s.hideIconsBehindIsland }, s)
        CompositionLocalProvider(LocalGlass provides ClearGlass, LocalShelf provides deck.shelf) {
            IslandView(
                scene, frame, look, world, deck.actions, onTyping = ::type,
                eye = when {
                    !deck.camera -> null
                    side -> Eye(phone.sideLens.x, phone.sideLens.y, phone.hole.size)
                    else -> Eye(frame.centreX, frame.centreY, frame.hole.size)
                },
                onGoal = { at, extent ->
                    goal = extent
                    if (at.stage == Stage.Card || at.stage == Stage.Unlock) onNeed(extent.bottom)
                },
                onExtent = { covers = it },
                takes = { p ->
                    val area = touchArea(scene, goal, frame)
                    val on = !state.adjusting && !state.shade && area != null && p.x in area.left..area.right && p.y in area.top..area.bottom
                    if (!on && !state.adjusting) {
                        if (scene.stage == Stage.Card && !typing) deck.brain.close()
                        // The upper edge pulled down brings the bar back
                        if (!state.bar && p.y < phone.bar * 2f) state.bar = true
                    }
                    on
                }
            )
        }
        if (lens) Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0xFF06080B), phone.hole.size / 2f, if (side) phone.sideLens else Offset(phone.hole.centreX, phone.hole.centreY))
        }
        if (state.adjusting && !side) Adjuster(covers, frame, phone, editor)
        Shade(state, deck)
    }
}

private const val BAR_MS = 4_500L
private const val SHADE_DP = 236f

/** Clock and icons where the phone has them. Those the island covers go in the same way as in ColorOS. */
@Composable
private fun StatusBar(phone: Phone, side: Boolean, there: Boolean, deck: DemoDeck, covers: Extent?, s: ColorIslandSettings) {
    val context = LocalContext.current
    val d = phone.density
    val width = phone.screenWidth(side)
    val middle = if (side) phone.bar / 2f else phone.hole.centreY
    val time by produceState(DateFormat.getTimeFormat(context).format(Date())) {
        while (true) {
            value = DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Date()).toString()
            delay(5_000L)
        }
    }
    val battery = remember { deck.battery() }
    val up by animateFloatAsState(if (there) 0f else 1f, tween(260), label = "bar")
    val from = covers?.let { it.left - s.clockGap * d }
    val to = covers?.let { it.right + s.batteryGap * d }

    /** ColorOS draws both ends together a little while something is at the lens; [end] is the side with the battery. */
    @Composable
    fun Item(start: Float, size: Float, end: Boolean, content: @Composable () -> Unit) {
        val shrink = if (covers == null || side) 1f else if (end) 0.85f else 0.95f
        val pivot = if (end) width - 24f * d else 24f * d
        val a = pivot + (start - pivot) * shrink
        val b = pivot + (start + size - pivot) * shrink
        val behind = from != null && to != null && (a > from && a < to || b > from && b < to)
        val seen by animateFloatAsState(if (behind) 0f else 1f, tween(180), label = "icon")
        val x by animateFloatAsState(a, tween(200), label = "x")
        val scale by animateFloatAsState(shrink, tween(200), label = "scale")
        Box(
            Modifier.offset { IntOffset(x.roundToInt(), (middle - 10f * d).roundToInt()) }.height(20.dp).graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0.5f)
                scaleX = scale
                scaleY = scale
                alpha = seen * (1f - up)
                translationY = -up * phone.bar
            }.size(with(LocalDensity.current) { size.toDp() }, 20.dp), Alignment.Center
        ) { content() }
    }

    fun right(edge: Float, size: Float) = width - (edge + size) * d
    val ink = Color.White
    Item(29.3f * d, 36f * d, false) {
        Text(time, style = AppType.chip.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1, softWrap = false)
    }
    listOf(Color(0xFFF1F3F5), Color(0xFFE5484D), Color(0xFF3E8BFF)).forEachIndexed { i, color ->
        Item((71f + 16f * i) * d, 12f * d, false) { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.5.dp)).background(color)) }
    }
    Item(right(28.7f, 14.3f), 14.3f * d, true) {
        Canvas(Modifier.size(14.3.dp)) {
            val line = Stroke(2.6.dp.toPx())
            val inset = Offset(line.width / 2f, line.width / 2f)
            val box = Size(size.width - line.width, size.height - line.width)
            drawArc(ink.copy(alpha = 0.4f), 0f, 360f, false, inset, box, style = line)
            drawArc(ink, -90f, 3.6f * battery, false, inset, box, style = line)
        }
    }
    for (edge in listOf(48f, 70f)) Item(right(edge, 14f), 14f * d, true) {
        Canvas(Modifier.size(14.dp, 12.dp)) {
            for (i in 0..3) {
                val h = size.height * (0.34f + 0.22f * i)
                drawRoundRect(ink, Offset(size.width * 0.27f * i, size.height - h), Size(size.width * 0.18f, h), CornerRadius(1.dp.toPx()))
            }
        }
    }
    Item(right(92f, 17f), 17f * d, true) { Icon(Icons.Rounded.Wifi, null, Modifier.size(17.dp), ink) }
    Item(right(113.8f, 12f), 12f * d, true) { Icon(Icons.Rounded.Bluetooth, null, Modifier.size(14.dp), ink) }
    Item(right(131f, 13.3f), 13.3f * d, true) {
        Icon(if (deck.still) Icons.Rounded.Bedtime else Icons.Rounded.Vibration, null, Modifier.size(15.dp), ink)
    }
}

private enum class Grip { Move, Clock, Battery, Size }

/** Dragging: the island itself, its size, and how far the icons beside it go. */
@Composable
private fun Adjuster(covers: Extent?, frame: IslandFrame, phone: Phone, editor: SettingsEditor) {
    val e = covers ?: return
    val d = phone.density
    val s = editor.now
    val left = e.left - s.clockGap * d
    val right = e.right + s.batteryGap * d
    val low = phone.bar + 15f * d
    val knob = Offset(frame.centreX, e.bottom + 30f * d)
    var held by remember { mutableStateOf<Grip?>(null) }
    val places by rememberUpdatedState(Triple(Offset(left, low), Offset(right, low), knob))
    val accent = LocalAppColors.current.accent
    Canvas(
        Modifier.fillMaxSize().pointerInput(editor) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val near = 24f * d
                val at = down.position
                val grip = when {
                    (at - places.third).getDistance() < near -> Grip.Size
                    abs(at.x - places.first.x) < near && at.y < places.first.y + near -> Grip.Clock
                    abs(at.x - places.second.x) < near && at.y < places.second.y + near -> Grip.Battery
                    else -> Grip.Move
                }
                held = grip
                val start = editor.now
                var way = Offset.Zero
                drag(down.id) { change ->
                    way += change.positionChange() / d
                    change.consume()
                    editor.change { it.pulled(grip, start, way) }
                }
                held = null
            }
        }
    ) {
        drawRect(accent.copy(alpha = 0.30f), Offset(left, 0f), Size(right - left, phone.bar))
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4f * d, 3f * d))
        for ((x, grip) in listOf(left to Grip.Clock, right to Grip.Battery)) {
            drawLine(Color.White, Offset(x, 0f), Offset(x, low), 1.2f * d, pathEffect = dashes)
            val r = if (held == grip) 9f * d else 7f * d
            drawCircle(Color.White, r, Offset(x, low))
            drawCircle(accent, r * 0.45f, Offset(x, low))
        }
        val box = 3.5f * d
        drawRoundRect(
            Color.White.copy(alpha = if (held == Grip.Move) 1f else 0.7f), Offset(e.left - box, e.top - box),
            Size(e.width + 2 * box, e.height + 2 * box), CornerRadius(e.radius + box), style = Stroke(1.4f * d, pathEffect = dashes)
        )
        drawLine(Color.White.copy(alpha = 0.7f), Offset(knob.x, e.bottom + box), knob, 1.2f * d, StrokeCap.Round)
        val r = if (held == Grip.Size) 12f * d else 10f * d
        drawCircle(Color.White, r, knob)
        // Sideways for the width, up and down for the height
        for (turn in 0..3) rotate(90f * turn, knob) {
            val tip = Offset(knob.x, knob.y + 6.5f * d)
            drawLine(accent, tip, tip + Offset(-2.6f * d, -2.6f * d), 1.6f * d, StrokeCap.Round)
            drawLine(accent, tip, tip + Offset(2.6f * d, -2.6f * d), 1.6f * d, StrokeCap.Round)
        }
    }
}

/** [way] in dp since the finger came down, when the settings were [start]. */
private fun ColorIslandSettings.pulled(grip: Grip, start: ColorIslandSettings, way: Offset): ColorIslandSettings {
    // Half a dp is a pixel or two; at the place that was found for it, it clicks in
    fun step(v: Float) = ((v * 2f).roundToInt() / 2f).let { if (abs(it) < 1.5f) 0f else it }
    return when (grip) {
        Grip.Move -> copy(
            islandX = step(start.islandX + way.x).coerceIn(ColorIslandSettings.MOVE_X),
            islandY = step(start.islandY + way.y).coerceIn(ColorIslandSettings.MOVE_Y)
        )
        // It grows to both sides
        Grip.Size -> copy(
            islandWidth = (start.islandWidth + 2f * way.x).roundToInt().coerceIn(ColorIslandSettings.WIDTH),
            islandHeight = (start.islandHeight + way.y / 2f).roundToInt().coerceIn(ColorIslandSettings.HEIGHT)
        )
        Grip.Clock -> copy(clockGap = (start.clockGap - way.x).roundToInt().coerceIn(ColorIslandSettings.GAP))
        Grip.Battery -> copy(batteryGap = (start.batteryGap + way.x).roundToInt().coerceIn(ColorIslandSettings.GAP))
    }
}

/** The notification shade, as far as it matters to the island. */
@Composable
private fun Shade(state: DemoState, deck: DemoDeck) {
    AnimatedVisibility(
        state.shade, enter = slideInVertically(tween(320)) { -it } + fadeIn(tween(160)), exit = slideOutVertically(tween(260)) { -it } + fadeOut(tween(260))
    ) {
        Column(
            Modifier.fillMaxWidth().height(SHADE_DP.dp).clip(RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)).background(Color(0xF0141A22))
                .clickable(remember { MutableInteractionSource() }, null) { state.shade = false }.padding(start = 24.dp, end = 24.dp, top = 46.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.demo_shade), style = AppType.section, color = Color.White)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Tile(Icons.Rounded.Bedtime, deck.still) { deck.still = !deck.still }
                Tile(Icons.Rounded.FlashlightOn, deck.has(DemoKind.Torch)) { deck.send(DemoKind.Torch) }
                Tile(Icons.Rounded.NotificationsOff, deck.has(DemoKind.Ringer)) { deck.send(DemoKind.Ringer) }
                Tile(Icons.Rounded.VolumeUp, deck.has(DemoKind.Volume)) { deck.send(DemoKind.Volume) }
            }
            Text(stringResource(R.string.demo_shade_note, deck.cards.size), style = AppType.note, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(58.dp).clip(CircleShape).background(if (on) Color(0xFF3E8BFF) else Color.White.copy(alpha = 0.14f)).clickable(role = Role.Switch, onClick = onClick),
    Alignment.Center
) { Icon(icon, null, Modifier.size(26.dp), Color.White) }

// ---- what can be done to it

@Composable
private fun Controls(deck: DemoDeck, state: DemoState, editor: SettingsEditor, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically
    ) {
        if (state.full) Control(R.string.demo_done, Icons.Rounded.Check, true) { state.full = false }
        Control(R.string.demo_adjust, Icons.Rounded.OpenWith, state.adjusting) { state.adjusting = !state.adjusting }
        Control(R.string.demo_side, Icons.Rounded.ScreenRotation, state.side) {
            state.adjusting = false
            state.side = !state.side
        }
        Control(R.string.demo_bar, Icons.Rounded.WebAsset, state.bar) {
            state.adjusting = false
            state.bar = !state.bar
        }
        Control(R.string.demo_dnd, Icons.Rounded.Bedtime, deck.still) { deck.still = !deck.still }
        if (!state.full) Control(R.string.demo_full, Icons.Rounded.Fullscreen, false) {
            state.side = false
            state.full = true
        }
        Control(R.string.demo_clear, Icons.Rounded.DeleteSweep, false) { deck.clear() }
    }
}

@Composable
private fun Control(label: Int, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val back by animateColorAsState(if (on) Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.26f), label = "control")
    val ink = if (on) Color(0xFF0C1622) else Color.White
    Row(
        Modifier.height(38.dp).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 13.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(17.dp), ink)
        Text(stringResource(label), style = AppType.chip, color = ink, maxLines = 1)
    }
}
