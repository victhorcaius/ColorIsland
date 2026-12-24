/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.Karaoke
import com.victhorcaius.colorisland.model.LyricLine
import com.victhorcaius.colorisland.model.MusicLyricsMatcher
import com.victhorcaius.colorisland.model.SongWords
import com.victhorcaius.colorisland.model.Trust
import com.victhorcaius.colorisland.util.LyricOffsets
import com.victhorcaius.colorisland.util.MusicLyricsRepository
import com.victhorcaius.colorisland.util.quietly
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Where a song is, without anybody asking its player again. */
@Stable
internal class SongClock(private val start: Long, private val since: Long, private val speed: Float, val runs: Boolean, private val length: Long?) {
    fun now(): Long = (start + if (runs) ((SystemClock.elapsedRealtime() - since).coerceAtLeast(0L) * speed).toLong() else 0L)
        .coerceIn(0L, length ?: Long.MAX_VALUE)
}

@Composable
internal fun rememberSongClock(card: IslandNotification?): SongClock? {
    val start = card?.mediaPositionMs ?: return null
    return remember(start, card.mediaPositionAt, card.mediaSpeed, card.mediaIsPlaying, card.title, card.mediaDurationMs) {
        // The card may be built long after the song was at that place
        val since = if (card.mediaPositionAt > 0L) card.mediaPositionAt else SystemClock.elapsedRealtime()
        SongClock(start, since, card.mediaSpeed, card.mediaIsPlaying, card.mediaDurationMs)
    }
}

/** The words of a song, ready to be sung. */
@Stable
internal class Song(val karaoke: Karaoke, val trust: Trust, val key: String) {
    /** Milliseconds it is sung later than its lyrics say; null when nobody knows. */
    @Composable
    fun later(): Long? {
        val told by LyricOffsets.all.collectAsState()
        return told[key] ?: if (trust == Trust.Open) null else 0L
    }
}

/** The words of the song on [card] once they are found, null as long as there are none. */
@Composable
internal fun rememberSong(card: IslandNotification?, own: ((IslandNotification) -> List<LyricLine>)? = null): Song? {
    val words by produceState<SongWords?>(null, card?.title, card?.text, card?.mediaDurationMs, own) {
        // Not the words of the song before
        value = null
        if (card == null) return@produceState
        if (own != null) {
            value = SongWords(own(card), Trust.Sure)
            return@produceState
        }
        val query = MusicLyricsMatcher.resolveTrackQuery(card.title, card.text, durationMs = card.mediaDurationMs)
        // A player tells title, singer and length one after the other
        if (!MusicLyricsRepository.settled(query)) delay(SETTLE_MS)
        for (pause in longArrayOf(4_000L, 15_000L, 0L)) {
            value = MusicLyricsRepository.getSyncedLyrics(query, networkAllowed = true)
            if (value != null || pause == 0L || MusicLyricsRepository.settled(query)) break
            delay(pause)
        }
    }
    return remember(words) {
        val found = words ?: return@remember null
        Karaoke.of(found.lines)?.let { Song(it, found.trust, card?.let(LyricOffsets::key).orEmpty()) }
    }
}

private const val SETTLE_MS = 500L

/**
 * Moves on with the song: evenly while something is sung, else only now and then. [later]: see [Song.later]. [glides]: the
 * whole line moves along, which takes more pictures a second than light that goes over it.
 */
@Composable
internal fun rememberMoment(clock: SongClock?, karaoke: Karaoke?, on: Boolean, later: Long, glides: () -> Boolean = { true }): State<Long> {
    val now = remember(clock) { mutableLongStateOf((clock?.now() ?: 0L) - later) }
    LaunchedEffect(clock, karaoke, on, later) { if (clock != null && karaoke != null) now.longValue = clock.now() - later }
    OnBeats(on && LocalAwake.current && clock?.runs == true && karaoke != null, clock, karaoke, later) {
        val ms = (clock?.now() ?: 0L) - later
        now.longValue = ms
        val part = karaoke?.parts?.getOrNull(karaoke.at(ms + EARLY_MS))
        when {
            part == null || ms >= part.end + AFTERGLOW_MS -> IDLE_BEATS
            part is Karaoke.Pause || !glides() -> SLOW_BEATS
            else -> BEATS
        }
    }
    return now
}

/** A line is there a little before it is sung. */
private const val EARLY_MS = 220L
private const val AFTERGLOW_MS = 400L
private const val IDLE_BEATS = 10

/** One line measured once: where each word stands in it. */
private class LineLook(val text: TextLayoutResult, val line: Karaoke.Sung) {
    val width = text.size.width.toFloat()
    val height = text.size.height.toFloat()
    val rtl = text.getParagraphDirection(0) == ResolvedTextDirection.Rtl
    private val edges = FloatArray(line.words.size + 1) { i ->
        if (i == line.words.size) width else text.getHorizontalPosition(line.words[i].from.coerceAtMost(line.text.length), true)
    }

    fun left(word: Int) = edges[word]
    fun right(word: Int) = edges[word + 1]

    /** How far the light has come. */
    fun head(ms: Long): Float {
        val at = line.wordAt(ms)
        if (at < 0) return 0f
        return edges[at] + (edges[at + 1] - edges[at]) * share(at, ms)
    }

    fun share(word: Int, ms: Long): Float {
        val w = line.words[word]
        return if (ms >= w.endMs) 1f else ((ms - w.timeMs) / (w.endMs - w.timeMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    }
}

private fun measure(measurer: TextMeasurer, line: Karaoke.Sung, size: TextUnit) = LineLook(
    measurer.measure(line.text, TextStyle(fontSize = size, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp), maxLines = 1, softWrap = false), line
)

private const val UNSUNG = 0.5f

/** The word is put down on the line while it is sung. */
private const val LAND_MS = 170f

/** A tone held this long begins to glow. */
private const val HELD_MS = 900L

private fun soft(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

/** What has been sung is bright, what comes is dim and a little lower, and between them the light moves over the letters. */
private fun DrawScope.sing(look: LineLook, ms: Long, ink: Color, at: Offset, d: Float) {
    val words = look.line.words
    val now = look.line.wordAt(ms)
    val drop = 1f * d
    val dim = ink.copy(alpha = UNSUNG)
    if (look.rtl) return drawText(look.text, if (now < 0) dim else ink, at)
    if (now < 0) return drawText(look.text, dim, at + Offset(0f, drop))
    val w = words[now]
    val share = look.share(now, ms)
    if (now == words.lastIndex && share >= 1f && ms - w.timeMs >= LAND_MS) return drawText(look.text, ink, at)
    val left = at.x + look.left(now)
    val right = at.x + look.right(now)
    val top = at.y - 4f * d
    val bottom = at.y + look.height + 4f * d
    if (now > 0) clipRect(at.x - 4f * d, top, left, bottom) { drawText(look.text, ink, at) }
    if (now < words.lastIndex) clipRect(right, top, at.x + look.width + 4f * d, bottom) { drawText(look.text, dim, at + Offset(0f, drop)) }
    val landed = soft((ms - w.timeMs) / LAND_MS)
    val feather = min(7f * d, (right - left) / 2f)
    val head = look.left(now) - feather + (look.right(now) - look.left(now) + feather) * share
    clipRect(if (now == 0) left - 4f * d else left, top, if (now == words.lastIndex) right + 4f * d else right, bottom) {
        drawText(
            look.text, Brush.horizontalGradient(0f to ink, 0.5f to ink.copy(alpha = (1f + UNSUNG) / 2f), 1f to dim, startX = head, endX = head + feather),
            at + Offset(0f, drop * (1f - landed))
        )
    }
}

/** How brightly the light shines at [ms]: a held tone lets it grow. */
private fun glow(look: LineLook, ms: Long): Float {
    val at = look.line.wordAt(ms)
    if (at < 0) return 0f
    val w = look.line.words[at]
    val end = look.line.end
    val seen = soft((ms - look.line.start) / 240f) * (1f - soft((ms - end) / AFTERGLOW_MS.toFloat()))
    val length = w.endMs - w.timeMs
    val held = if (length < HELD_MS) 0f else soft(min((ms - w.timeMs - LAND_MS) / 320f, (w.endMs - ms) / 320f))
    return seen * (0.55f + 0.45f * held)
}

/** A line inside an open card. */
@Composable
internal fun SungLine(line: Karaoke.Sung, now: State<Long>, size: TextUnit, ink: Color, modifier: Modifier) {
    val measurer = rememberTextMeasurer(2)
    val look = remember(measurer, line, size) { measure(measurer, line, size) }
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val ms = now.value
        val x = -scroll(look, ms, this.size.width)
        sing(look, ms, ink, Offset(x, (this.size.height - look.height) / 2f), density)
        fade(x, look.width, this.size.width, 12f * density)
    }
}

/** Too long a line waits until the light is in the middle, and then goes along with it. */
private fun scroll(look: LineLook, ms: Long, room: Float): Float =
    if (look.width <= room || look.rtl) 0f else (look.head(ms) - room * 0.5f).coerceIn(0f, look.width - room)

private fun DrawScope.fade(x: Float, width: Float, room: Float, soft: Float) {
    if (x < -0.5f) drawRect(
        Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = 0f, endX = min(soft, -x)), size = Size(soft, size.height), blendMode = BlendMode.DstIn
    )
    val over = x + width - room
    if (over > 0.5f) drawRect(
        Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = room - min(soft, over), endX = room),
        Offset(room - soft, 0f), Size(soft, size.height), blendMode = BlendMode.DstIn
    )
}

/**
 * The words of the song in a drop of glass below the capsule, for as long as it plays. The light goes over them as they are
 * sung; when nobody sings it draws together to three dots that fill up until the next line.
 */
@Composable
internal fun LyricStrip(card: IslandNotification?, on: Boolean, two: Boolean, blob: Blob, frame: IslandFrame, slow: Float, own: ((IslandNotification) -> List<LyricLine>)?) {
    val found = rememberSong(card, own)
    val karaoke = found?.karaoke
    val told = found?.later()
    var later by remember { mutableLongStateOf(0L) }
    if (told != null) later = told
    val present = rememberSongClock(card)
    // It goes on running while the words leave
    var past by remember { mutableStateOf(present) }
    if (present != null && past !== present) past = present
    val clock = present ?: past
    // A short stop, such as between two songs or while the player loads, is none
    var lingers by remember { mutableStateOf(false) }
    val plays = card?.mediaIsPlaying == true
    LaunchedEffect(plays) {
        if (plays) lingers = true else {
            delay(PAUSED_MS)
            lingers = false
        }
    }
    val wanted = on && lingers && told != null && present != null
    var last by remember { mutableStateOf<Karaoke?>(null) }
    if (karaoke != null) last = karaoke
    val song = karaoke ?: last
    val glides = remember { booleanArrayOf(false) }
    val now = rememberMoment(clock, song, wanted, later) { glides[0] }
    val current by remember(song, now) { derivedStateOf { song?.at(now.value + EARLY_MS) ?: -1 } }
    val here = wanted && current >= 0
    val out = remember { Animatable(0f) }
    LaunchedEffect(here) {
        if (here) {
            // The capsule finds its place first
            if (blob.clear.value > 0f) delay((320 * slow).toLong())
            out.animateTo(1f, spring(0.74f, 230f / (slow * slow)))
        } else out.animateTo(0f, tween((230 * slow).roundToInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    if (song == null || (!here && out.value <= 0.01f && !out.isRunning)) return
    Strip(song, current, now, card, two, out, blob, frame, slow) { glides[0] = it }
}

private const val PAUSED_MS = 1_600L

/** Window px: how far below the capsule the drop reaches. */
internal fun IslandFrame.stripReach(two: Boolean): Float = stripGap + stripHeight(two) + 10f * density
private val IslandFrame.stripGap: Float get() = 6f * density
private fun IslandFrame.stripHeight(two: Boolean): Float = (if (two) 55f else 35f) * density

@Composable
private fun Strip(
    song: Karaoke, current: Int, now: State<Long>, card: IslandNotification?, two: Boolean, out: Animatable<Float, *>, blob: Blob, frame: IslandFrame, slow: Float,
    onGlides: (Boolean) -> Unit
) {
    val d = frame.density
    val measurer = rememberTextMeasurer(8)
    val tint by animateColorAsState(coverColor(card?.largeIcon, Color(0xFFB9C6D8)), tween(500), label = "words")
    val art = rememberArt(card?.largeIcon)
    val ink = lerp(tint, Color.White, 0.74f)
    val size = if (two) 16.sp else 15.5.sp
    val looks = remember(song, size) { HashMap<Int, LineLook>() }
    fun look(i: Int): LineLook? = (song.parts.getOrNull(i) as? Karaoke.Sung)?.let { line -> looks.getOrPut(i) { measure(measurer, line, size) } }
    // It keeps its last line while it leaves
    var kept by remember(song) { mutableStateOf(current) }
    if (current >= 0) kept = current
    val at = kept
    val next = if (two) song.nextLine(at) else -1
    val most = min(frame.screenWidth - 28f * d, 420f * d)
    val pad = 16f * d
    val inner = max(look(at)?.width ?: (DOTS_WIDTH * d), (look(next)?.width ?: 0f) * SECOND)
    val glides = (look(at)?.width ?: 0f) > most - 2f * pad
    SideEffect { onGlides(glides) }
    val width by animateFloatAsState(
        min(inner + 2f * pad, most).coerceAtLeast(frame.stripHeight(two)), spring(0.82f, 240f / (slow * slow)), label = "strip"
    )
    val height = frame.stripHeight(two)
    val radius = if (two) 21f * d else height / 2f
    val rows = remember(song, two) { mutableStateListOf<Int>() }
    LaunchedEffect(song, at, next) {
        for (i in listOf(at, next)) if (i >= 0 && i !in rows) rows.add(i)
    }
    val effects = LocalEffects.current
    // It comes out from behind the capsule and grows to its size on the way
    fun extent(): Extent {
        val p = out.value
        val from = frame.capsuleY - height / 2f
        val to = frame.capsuleY + frame.capsuleHeight / 2f + frame.stripGap
        val w = min(frame.capsuleHeight, width) + (width - min(frame.capsuleHeight, width)) * p
        val h = height * (0.7f + 0.3f * p.coerceAtMost(1f))
        val top = from + (to - from) * p + (height - h) / 2f
        val x = frame.centreX.coerceIn(w / 2f + 10f * d, max(frame.screenWidth - w / 2f - 10f * d, w / 2f + 10f * d))
        return Extent(x - w / 2f, top, x + w / 2f, top + h, min(radius, h / 2f))
    }
    // No larger than it has to be: the window is as high as the screen while a card is open, and every line is a layer of this size
    val reach = with(LocalDensity.current) { (frame.capsuleY + frame.capsuleHeight / 2f + frame.stripReach(two) + 24f * d).toDp() }
    Box(
        Modifier.fillMaxWidth().height(reach).graphicsLayer {
            alpha = soft(out.value * 1.35f)
            shape = BlobShape(extent())
            clip = true
        }.drawBehind {
            val e = extent()
            if (!effects) return@drawBehind blackBody(e, 1f)
            val ms = now.value
            val look = look(at)
            val shine = look?.let { glow(it, ms) } ?: 0f
            val x = if (look == null) e.left + e.width / 2f else {
                val room = e.width - 2f * pad
                val start = if (look.width <= room) (room - look.width) / 2f else -scroll(look, ms, room)
                e.left + pad + start + look.head(ms)
            }
            water(e, art, tint, x, shine, soft(out.value), if (two) 0.36f else 0.5f)
        }
    ) {
        for (i in rows.toList()) key(song, i) {
            Row(
                i, slot = when { i == at -> 0; i == next -> 1; else -> -1 }, two, slow, look(i), song.parts[i], now, ink, pad, ::extent
            ) { rows.remove(i) }
        }
    }
}

private const val DOTS_WIDTH = 34f

/** The line to come is smaller. */
private const val SECOND = 0.8f

/** One line on its way: [slot] 1 is the next one, 0 the one that is sung and -1 has been. */
@Composable
private fun Row(
    index: Int, slot: Int, two: Boolean, slow: Float, look: LineLook?, part: Karaoke.Part, now: State<Long>, ink: Color, pad: Float,
    extent: () -> Extent, onGone: () -> Unit
) {
    val place = remember(index) { Animatable(1.6f) }
    val effects = LocalEffects.current
    LaunchedEffect(slot) {
        place.animateTo(slot.toFloat(), tween((if (slot < 0) 300 else 420).times(slow).roundToInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
        if (slot < 0) onGone()
    }
    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            val s = place.value
            compositingStrategy = CompositingStrategy.Offscreen
            alpha = when {
                s < 0f -> (1f + s * 1.25f).coerceIn(0f, 1f)
                two -> if (s <= 1f) 1f else (1f - (s - 1f) / 0.6f).coerceIn(0f, 1f)
                else -> (1f - s * 1.2f).coerceIn(0f, 1f)
            }
            // Out of a blur and back into one, as everything on the island
            val r = (if (s < 0f) -s else if (two) (s - 1f).coerceAtLeast(0f) else s).coerceAtMost(1f) * 7f * density
            renderEffect = if (effects && r > 0.6f) BlurEffect(r, r, TileMode.Decal) else null
        }
    ) {
        val e = extent()
        val s = place.value
        val d = density
        val ms = now.value
        val row = if (two) 21f * d else 19f * d
        val middle = (e.top + e.bottom) / 2f - (if (two) 10f * d else 0f) + row * s
        if (part is Karaoke.Pause) return@Canvas dots(part, ms, ink, Offset((e.left + e.right) / 2f, middle), d)
        if (look == null) return@Canvas
        val scale = if (two) 1f - (1f - SECOND) * s.coerceIn(0f, 1f) else 1f
        val room = (e.width - 2f * pad) / scale
        val start = if (look.width <= room) (room - look.width) / 2f else -scroll(look, ms, room)
        val centre = (e.left + e.right) / 2f
        with(drawContext.transform) { scale(scale, scale, Offset(centre, middle)) }
        val left = centre - room / 2f
        clipRect(left - pad * 0.6f, 0f, left + room + pad * 0.6f, size.height) {
            sing(look, ms, ink, Offset(left + start, middle - look.height / 2f), d)
        }
        // Soft where a long line goes on
        val soft = 18f * d
        val out = left - pad * 0.6f
        if (start < -0.5f) drawRect(
            Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = out, endX = out + soft),
            Offset(out, 0f), Size(soft, size.height), blendMode = BlendMode.DstIn
        )
        val end = left + room + pad * 0.6f
        if (start + look.width > room + 0.5f) drawRect(
            Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = end - soft, endX = end),
            Offset(end - soft, 0f), Size(soft, size.height), blendMode = BlendMode.DstIn
        )
    }
}

/** Three dots that fill one after the other and breathe meanwhile. */
private fun DrawScope.dots(pause: Karaoke.Pause, ms: Long, ink: Color, at: Offset, d: Float) {
    val length = (pause.end - pause.start).coerceAtLeast(1L).toFloat()
    val gone = (ms - pause.start).coerceAtLeast(0L)
    val rounds = max(1f, (length / 3_600f).roundToInt().toFloat())
    val breath = (1f - cos(2f * PI.toFloat() * rounds * gone / length)) / 2f
    // Together once more just before it goes on
    val r = 3f * d * (1f + 0.24f * breath) * (1f - 0.35f * soft(1f - (pause.end - ms) / 380f))
    for (i in 0..2) {
        val full = soft(gone / length * 3f - i)
        if (full > 0f) drawCircle(
            Brush.radialGradient(0f to ink.copy(alpha = 0.34f * full), 1f to Color.Transparent, center = at + Offset((i - 1) * 3.5f * r, 0f), radius = 3f * r),
            3f * r, at + Offset((i - 1) * 3.5f * r, 0f)
        )
        drawCircle(ink.copy(alpha = 0.26f + 0.74f * full), r, at + Offset((i - 1) * 3.5f * r, 0f))
    }
}

/**
 * It is there for as long as the music plays, so it only looks like glass: what blurs what lies behind it has the phone blur
 * that part of the screen again for every frame of every app, all day long.
 *
 * Glass in the colours of the cover, dark enough for any letter on any screen. The rim is lit from below and catches the light
 * of the word that is sung just above it.
 */
private fun DrawScope.water(e: Extent, art: ImageBitmap?, tint: Color, x: Float, shine: Float, seen: Float, line: Float) {
    val at = Offset(e.left, e.top)
    val size = Size(e.width, e.height)
    val corner = CornerRadius(e.radius)
    drawRoundRect(Color.Black.copy(alpha = 0.84f), at, size, corner)
    if (art != null) drawImage(
        art, dstOffset = IntOffset(e.left.roundToInt(), e.top.roundToInt()), dstSize = IntSize(e.width.roundToInt().coerceAtLeast(1), e.height.roundToInt().coerceAtLeast(1)),
        alpha = 0.42f, filterQuality = FilterQuality.Low
    ) else drawRoundRect(tint.copy(alpha = 0.10f), at, size, corner)
    if (shine > 0.01f) {
        val centre = Offset(x, e.top + e.height * line)
        drawRoundRect(
            Brush.radialGradient(
                0f to tint.copy(alpha = 0.38f * shine), 0.45f to tint.copy(alpha = 0.13f * shine), 1f to Color.Transparent, center = centre, radius = 46.dp.toPx()
            ), at, size, corner, blendMode = BlendMode.Plus
        )
    }
    val edge = lerp(tint, Color.White, 0.72f)
    rim(
        e, Brush.verticalGradient(0f to edge.copy(alpha = 0.16f), 0.5f to edge.copy(alpha = 0.08f), 1f to edge.copy(alpha = 0.42f), startY = e.top, endY = e.bottom),
        if (shine > 0.01f) Light(Offset(x, e.bottom), shine * 0.8f) else null, 64.dp.toPx()
    )
}

/** The cover so small that it becomes a play of colours when it is drawn large. Bright ones are taken back. */
@Composable
private fun rememberArt(cover: Bitmap?): ImageBitmap? {
    var art by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(cover) {
        val bitmap = cover?.takeUnless { it.isRecycled }
        art = if (bitmap == null) null else withContext(Dispatchers.Default) {
            quietly {
                val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
                val tiny = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(soft, 24, 24, true), 5, 3, true)
                val pixels = IntArray(15)
                tiny.getPixels(pixels, 0, 5, 0, 0, 5, 3)
                for (i in pixels.indices) {
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(pixels[i], hsv)
                    hsv[1] = (hsv[1] * 1.15f).coerceAtMost(0.85f)
                    hsv[2] = 0.18f + hsv[2] * 0.42f
                    pixels[i] = android.graphics.Color.HSVToColor(hsv)
                }
                val dark = Bitmap.createBitmap(pixels, 5, 3, Bitmap.Config.ARGB_8888)
                Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(dark, 20, 12, true), 80, 24, true).asImageBitmap()
            }
        }
    }
    return art
}
