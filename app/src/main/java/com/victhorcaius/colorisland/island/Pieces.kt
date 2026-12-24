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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.victhorcaius.colorisland.model.CallEnds
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.TimerRings
import com.victhorcaius.colorisland.util.ArtworkPalette
import com.victhorcaius.colorisland.util.ArtworkTint
import com.victhorcaius.colorisland.util.Letterbox
import com.victhorcaius.colorisland.util.Textures
import com.victhorcaius.colorisland.util.quietly
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The island's own colours. The body is always pure black: those pixels are off, so nothing is left behind on the panel. */
internal object Ink {
    val Body = Color.Black
    val Text = Color(0xFFF5F6F7)
    val Soft = Color(0xFFA3A6AB)
    /** Buttons on glass take the light of what is behind them. */
    val Pane = Color(0x2EFFFFFF)
    val Press = Color(0xFF2E86FF)
    val Stop = Color(0xFFF5333F)
    val Answer = Color(0xFF22C55E)
    val Track = Color(0xFF34373B)
    val Green = Color(0xFF2ED573)
    /** The light green of an unlock. */
    val Scan = Color(0xFF96E287)
    val Red = Color(0xFFFF4B4B)
    val Orange = Color(0xFFFF9F2D)
    val Blue = Color(0xFF4D9DFF)
    val Teal = Color(0xFF27CDBB)
    val Yellow = Color(0xFFFFCF3F)
    val Violet = Color(0xFFA78BFA)
}

/** False while the screen is off: nothing ticks then. */
internal val LocalAwake = compositionLocalOf { true }

private val Trimmed = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

@Composable
internal fun Line(
    text: String,
    size: TextUnit = 12.5.sp,
    color: Color = Ink.Text,
    weight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    height: TextUnit = 1.3.em,
    figures: Boolean = false,
    /** False: runs on past its place, for a line that moves. */
    clipped: Boolean = true
) = Text(
    text, modifier, maxLines = lines, overflow = if (clipped) TextOverflow.Ellipsis else TextOverflow.Visible, softWrap = clipped,
    style = TextStyle(
        color = color, fontSize = size, fontWeight = weight, lineHeight = height, lineHeightStyle = Trimmed,
        // Digits of one width, or a running clock trembles
        fontFeatureSettings = if (figures) "tnum" else null
    )
)

@Composable
internal fun Picture(bitmap: Bitmap?, size: Dp, shape: Shape = CircleShape, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { size.toPx() }
    val image = remember(bitmap, px) { bitmap?.let { drawable(Textures.picture(it)?.of(px) ?: it) } } ?: return
    Image(image, null, modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
}

/** A cover without the black bars that a still from a video brings along. */
@Composable
internal fun CoverImage(bitmap: Bitmap, size: Dp, shape: Shape, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { size.toPx() }
    val ready = remember(bitmap, px) { Textures.cover(bitmap)?.of(px)?.let(::drawable) }
    if (ready != null) return Image(ready, null, modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    // Each cover has its own: what was cut from the one before may lie outside of a smaller one
    var area by remember(bitmap) { mutableStateOf(Letterbox.known(bitmap)) }
    LaunchedEffect(bitmap) { if (area == null) area = withContext(Dispatchers.Default) { Letterbox.area(bitmap) } }
    val image = remember(bitmap) { drawable(bitmap) } ?: return
    val painter = remember(image, area) {
        area?.let { BitmapPainter(image, IntOffset(it.left, it.top), IntSize(it.width, it.height)) } ?: BitmapPainter(image)
    }
    Image(painter, null, modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
}

private fun drawable(bitmap: Bitmap): ImageBitmap? = bitmap.takeUnless { it.isRecycled }?.let { quietly { it.asImageBitmap() } }

/** Round for people and covers in the capsule, a soft square for apps. */
internal fun iconShape(size: Dp): Shape = RoundedCornerShape(size * 0.27f)

// ---- time

/** The time a card counts, null when it counts none. */
internal fun IslandNotification.clockMs(now: Long, uptime: Long): Long? = when (mode) {
    IslandMode.Timer -> if (timerFinished) 0L else TimerRings.remainingMs(this, now)
    IslandMode.Stopwatch -> stopwatchElapsedSeconds?.times(1000L)
        ?: stopwatchChronometerBase?.let { (uptime - it).coerceAtLeast(0L) }
        ?: recordingFrozenMs ?: (now - timeMillis).coerceAtLeast(0L)
    IslandMode.ScreenRecording, IslandMode.AudioRecording -> recordingFrozenMs ?: (now - timeMillis).coerceAtLeast(0L)
    IslandMode.IncomingCall -> if (isCallRinging || isCallConnecting) null else (now - timeMillis).coerceAtLeast(0L)
    IslandMode.CallEnded -> callEnd?.durationMs
    else -> null
}

private val IslandNotification.counts: Boolean
    get() = when (mode) {
        IslandMode.Timer -> !timerFinished && !recordingPaused
        IslandMode.Stopwatch -> stopwatchElapsedSeconds == null && !recordingPaused
        IslandMode.ScreenRecording, IslandMode.AudioRecording -> !recordingPaused && recordingFrozenMs == null
        IslandMode.IncomingCall -> !isCallRinging && !isCallConnecting
        else -> false
    }

internal fun clockText(ms: Long, up: Boolean): String {
    // A countdown shows a second until it is over, a count shows it once it is full
    val s = if (up) ms / 1000L else (ms + 999L) / 1000L
    return if (s >= 3600L) "%d:%02d:%02d".format(s / 3600L, s % 3600L / 60L, s % 60L) else "%02d:%02d".format(s / 60L, s % 60L)
}

@Composable
internal fun rememberClock(card: IslandNotification): String? {
    val awake = LocalAwake.current
    var ms by remember(card.key) { mutableStateOf(card.clockMs(System.currentTimeMillis(), SystemClock.elapsedRealtime())) }
    LaunchedEffect(card, awake) {
        while (true) {
            ms = card.clockMs(System.currentTimeMillis(), SystemClock.elapsedRealtime())
            if (!awake || !card.counts) break
            delay(200L)
        }
    }
    if (card.mode == IslandMode.CallEnded) return ms?.let(CallEnds::format)
    return ms?.let { clockText(it, up = card.mode != IslandMode.Timer) }
}

/** Position in the song now, moving with it. */
@Composable
internal fun rememberSongPosition(card: IslandNotification): Long? {
    val awake = LocalAwake.current
    val start = card.mediaPositionMs ?: return null
    val met = remember(card.mediaPositionMs, card.mediaIsPlaying, card.title) { SystemClock.elapsedRealtime() }
    // The card may be built long after the song was at that place
    val since = if (card.mediaPositionAt > 0L) card.mediaPositionAt else met
    var now by remember(since, met) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(since, met, awake) {
        while (awake && card.mediaIsPlaying) {
            now = SystemClock.elapsedRealtime()
            delay(250L)
        }
    }
    val at = start + if (card.mediaIsPlaying) ((now - since).coerceAtLeast(0L) * card.mediaSpeed).toLong() else 0L
    return at.coerceIn(0L, card.mediaDurationMs ?: Long.MAX_VALUE)
}

// ---- small moving parts

/** Bars that move with the music, thirty times a second and only while it plays. */
@Composable
internal fun SoundBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val seconds = rememberSeconds(playing && LocalAwake.current)
    val level by animateFloatAsState(if (playing) 1f else 0f, tween(260), label = "level")
    Canvas(modifier) {
        val t = seconds()
        val gap = size.width / (BARS * 2 - 1)
        for (i in 0 until BARS) {
            val wave = 0.5f + 0.32f * sin(t * (5.1f + i * 1.37f) + i * 1.9f) + 0.18f * sin(t * (8.3f - i * 0.9f) + i)
            val rest = 0.22f
            val h = size.height * (rest + (wave.coerceIn(0f, 1f) * (1f - rest)) * level)
            drawRoundRect(color, Offset(i * 2 * gap, (size.height - h) / 2f), Size(gap, h), CornerRadius(gap / 2f))
        }
    }
}

private const val BARS = 5

@Composable
internal fun Ring(progress: Float, color: Color, modifier: Modifier = Modifier, width: Dp = 2.6.dp) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), tween(300), label = "ring")
    Canvas(modifier) {
        val w = width.toPx()
        val box = Size(size.width - w, size.height - w)
        drawArc(Ink.Track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
        drawArc(color, -90f, 360f * shown, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** The red light of a recording: on, off, on. */
@Composable
internal fun RecordDot(running: Boolean, size: Dp, color: Color = Ink.Red) {
    val awake = LocalAwake.current
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(running, awake) {
        on = true
        while (running && awake) {
            delay(700L)
            on = !on
        }
    }
    val alpha by animateFloatAsState(if (on) 1f else 0.35f, tween(420), label = "dot")
    Box(Modifier.size(size).graphicsLayer { this.alpha = alpha }.clip(CircleShape)) {
        Canvas(Modifier.size(size)) { drawCircle(color) }
    }
}

/** A light colour out of a song's cover, so that it reads on black. */
@Composable
internal fun coverColor(cover: Bitmap?, otherwise: Color = Ink.Teal): Color {
    // Known already as a rule, and then it is there from the first frame on
    val ready = remember(cover) { cover?.let { Textures.cover(it) ?: Textures.picture(it) } }
    var color by remember(cover) { mutableStateOf(ready?.tint?.let(::onBlack)) }
    LaunchedEffect(cover) {
        val bitmap = cover?.takeUnless { ready != null || it.isRecycled } ?: return@LaunchedEffect
        color = withContext(Dispatchers.Default) { ArtworkPalette.fromBitmap(bitmap)?.let(::onBlack) }
    }
    return color ?: otherwise
}

private fun onBlack(tint: ArtworkTint) = Color.hsv(tint.hue.mod(360f), tint.saturation.coerceIn(0.25f, 0.72f), 1f)

/** An app's own button picture as a mask, to be drawn in white like the others. */
internal fun asGlyph(bitmap: Bitmap): Painter? = bitmap.takeUnless { it.isRecycled }?.let { quietly { BitmapPainter(it.asImageBitmap()) } }
