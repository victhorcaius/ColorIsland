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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.victhorcaius.colorisland.model.CallActionRole
import com.victhorcaius.colorisland.model.CallButtonPick
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandNotificationAction
import com.victhorcaius.colorisland.model.Karaoke
import com.victhorcaius.colorisland.model.LyricLine
import com.victhorcaius.colorisland.model.OtpCodes
import com.victhorcaius.colorisland.model.TransferState
import com.victhorcaius.colorisland.model.Trust
import com.victhorcaius.colorisland.model.VoipCallDetector
import com.victhorcaius.colorisland.model.say
import com.victhorcaius.colorisland.util.LyricOffsets
import kotlinx.coroutines.delay

/** What a card needs besides the event itself. */
internal class CardStage(
    val frame: IslandFrame,
    val actions: CardActions,
    /** Locked, and the user wants to see no more than which app it is. */
    val private: Boolean,
    val lyrics: Boolean,
    val typing: Boolean,
    val onTyping: (Boolean) -> Unit,
    /** The card has done its part. */
    val onDone: () -> Unit,
    val onTouched: () -> Unit,
    /** The user is not done with it yet. */
    val onKeep: () -> Unit = {},
    /** The list of speakers and headphones was asked for. */
    val onOutput: (IslandNotification) -> Unit = {},
    /** Of a message; those below the first card are shorter, so that all of them find room. */
    val lines: Int = 5,
    /** One more message of an app that has just sent one: no more than it takes to read it. */
    val brief: Boolean = false,
    /** Lyrics from elsewhere than the net, for trying things out. */
    val words: ((IslandNotification) -> List<LyricLine>)? = null
)

/** An open event, laid out as on a card of ColorOS. The glass under it is drawn by whoever shows it. */
@Composable
internal fun CardFace(card: IslandNotification, stage: CardStage, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density * stage.frame.cardScale, density.fontScale)) {
        CardBody(card, stage, modifier)
    }
}

@Composable
private fun CardBody(card: IslandNotification, stage: CardStage, modifier: Modifier) {
    val width = with(LocalDensity.current) { stage.frame.cardWidth.toDp() }
    val music = card.mode == IslandMode.Music
    if (stage.brief && !stage.typing && !stage.private && card.mode == IslandMode.Notification) {
        return BriefBody(card, stage, modifier.width(width).padding(horizontal = 14.dp, vertical = 11.dp))
    }
    Column(
        modifier.width(width).padding(
            start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (music) 8.dp else 16.dp
        )
    ) {
        when {
            stage.private && card.mode == IslandMode.Notification -> PrivateBody(card)
            music -> MusicBody(card, stage)
            card.mode == IslandMode.Shelf -> ShelfBody(stage)
            card.mode == IslandMode.IncomingCall || card.mode == IslandMode.CallEnded -> CallBody(card, stage)
            card.mode == IslandMode.Notification -> MessageBody(card, stage)
            card.mode in ClockModes -> ClockBody(card, stage)
            else -> StateBody(card, stage)
        }
    }
}

/** The colour that rises in the glass of a card. */
@Composable
internal fun cardTint(card: IslandNotification?): Color = when (card?.mode) {
    null -> Color.White
    IslandMode.Music -> coverColor(card.largeIcon, Ink.Blue)
    IslandMode.Notification -> coverColor(card.icon, Ink.Blue)
    in ClockModes -> if (card.mode == IslandMode.Timer || card.mode == IslandMode.Stopwatch) Ink.Press else Ink.Red
    else -> signOf(card).color
}

private val ClockModes =
    setOf(IslandMode.Timer, IslandMode.Stopwatch, IslandMode.ScreenRecording, IslandMode.AudioRecording)

@Composable
private fun RowScope.Texts(content: @Composable () -> Unit) = Column(Modifier.weight(1f)) { content() }

@Composable
private fun Body(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically, content = content)

private fun ago(at: Long): String {
    val minutes = ((System.currentTimeMillis() - at) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1L -> say("Vừa xong", "Now")
        minutes < 60L -> say("$minutes phút", "$minutes min")
        else -> say("${minutes / 60L} giờ", "${minutes / 60L} h")
    }
}

// ---- a message

@Composable
private fun PrivateBody(card: IslandNotification) = Body {
    AppPicture(card, 44.dp)
    Texts {
        Line(say("Có thông báo mới", "New notification"), 17.sp, weight = FontWeight.SemiBold)
        Line(say("Mở khoá để xem", "Unlock to read"), 14.sp, Ink.Soft)
    }
}

@Composable
private fun AppPicture(card: IslandNotification, size: Dp) {
    val icon = card.icon ?: card.smallIcon
    if (icon != null) Picture(icon, size, iconShape(size))
    else Box(Modifier.size(size).clip(iconShape(size)).background(Ink.Pane), Alignment.Center) {
        Icon(signOf(card).icon, null, Modifier.size(size * 0.55f), signOf(card).color)
    }
    Spacer(Modifier.width(13.dp))
}

/** Who wrote, with the app at the lower corner. */
@Composable
private fun Person(card: IslandNotification, size: Dp = 46.dp) {
    val person = card.largeIcon ?: return AppPicture(card, size)
    Box {
        Picture(person, size)
        card.icon?.let {
            Picture(it, size * 0.41f, iconShape(size * 0.41f), Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp))
        }
    }
    Spacer(Modifier.width(size * 0.33f))
}

@Composable
private fun BriefBody(card: IslandNotification, stage: CardStage, modifier: Modifier) {
    val code = remember(card.key, card.title, card.text) { OtpCodes.find(card.title, card.text, card.bigText) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Person(card, 36.dp)
        Texts {
            Line(card.title.ifBlank { card.appName }, 15.sp, weight = FontWeight.SemiBold)
            val text = card.text.ifBlank { card.bigText }.replace('\n', ' ')
            if (text.isNotBlank()) Line(text, 13.5.sp, Color(0xFFD5D8DD), FontWeight.Normal)
        }
        Spacer(Modifier.width(10.dp))
        if (code == null) Line(ago(card.timeMillis), 12.sp, Ink.Soft)
        else Pressable({ stage.actions.copy(code); stage.onDone() }, Modifier.height(34.dp).clip(CircleShape).background(Ink.Press).padding(horizontal = 14.dp)) {
            Line(say("Sao chép", "Copy"), 13.5.sp)
        }
    }
}

@Composable
private fun MessageBody(card: IslandNotification, stage: CardStage) {
    Row(Modifier.fillMaxWidth()) {
        Person(card)
        Texts {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Line(
                    card.title.ifBlank { card.appName }, 17.sp, weight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(10.dp))
                Line(ago(card.timeMillis), 12.5.sp, Ink.Soft)
            }
            val text = card.bigText.ifBlank { card.text }
            if (text.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Line(text, 14.5.sp, Color(0xFFD5D8DD), FontWeight.Normal, lines = stage.lines, height = 1.36.em)
            }
        }
        card.media.lastOrNull { it.inLatestMessage }?.still?.let {
            Spacer(Modifier.width(12.dp))
            Picture(it, 54.dp, RoundedCornerShape(11.dp))
        }
    }
    val code = remember(card.key, card.title, card.text) { OtpCodes.find(card.title, card.text, card.bigText) }
    val reply = card.actionIntents.firstOrNull { it.hasRemoteInput && it.remoteInputKey != null && it.pendingIntent != null }
    val others = card.actionIntents.filter { it !== reply && !it.hasRemoteInput && it.title.isNotBlank() }
    if (stage.typing && reply != null) {
        ReplyField(card, reply, stage)
    } else if (code != null || reply != null || others.isNotEmpty()) {
        Buttons {
            if (code != null) {
                Pill(say("Sao chép $code", "Copy $code"), Ink.Press) { stage.actions.copy(code); stage.onDone() }
            }
            if (reply != null) Pill(say("Trả lời", "Reply")) { stage.onTyping(true) }
            others.take(if (code != null || reply != null) 2 else 3).forEach { ActionPill(card, it, stage) }
        }
    }
}

@Composable
private fun ReplyField(card: IslandNotification, action: IslandNotificationAction, stage: CardStage) {
    var text by remember(card.key) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    fun send() {
        if (text.isBlank()) return
        if (stage.actions.reply(card, action, text.trim())) {
            stage.onTyping(false)
            stage.onDone()
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.weight(1f).heightIn(min = 42.dp).clip(CircleShape).background(Ink.Pane)
                .padding(horizontal = 16.dp, vertical = 10.dp), Alignment.CenterStart
        ) {
            if (text.isEmpty()) Line(say("Nhập trả lời", "Reply"), 14.5.sp, Ink.Soft)
            BasicTextField(
                text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = TextStyle(color = Ink.Text, fontSize = 14.5.sp), cursorBrush = SolidColor(Ink.Blue), maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() })
            )
        }
        Spacer(Modifier.width(8.dp))
        RoundButton(Icons.AutoMirrored.Rounded.Send, say("Gửi", "Send"), 42.dp, if (text.isBlank()) Ink.Pane else Ink.Press) { send() }
    }
}

// ---- music

@Composable
private fun MusicBody(card: IslandNotification, stage: CardStage) {
    val color = coverColor(card.largeIcon, Ink.Blue)
    val position = rememberSongPosition(card)
    val fitting = remember(card.title) { Fitting() }
    // A light passes over the card when the song changes
    val sweep = remember { Animatable(1f) }
    var heard by remember { mutableStateOf(card.title) }
    LaunchedEffect(card.title) {
        if (heard == card.title) return@LaunchedEffect
        heard = card.title
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(1_250, easing = LinearOutSlowInEasing))
    }
    Row(Modifier.fillMaxWidth().passingLight { sweep.value }) {
        Cover(card, 56.dp, color)
        Spacer(Modifier.width(11.dp))
        Texts {
            Spacer(Modifier.height(4.dp))
            if (fitting.line == null) Running(card.title.ifBlank { card.appName })
            else Box(Modifier.height(24.dp), Alignment.CenterStart) { Line(say("Chạm khi câu này bắt đầu hát", "Tap when this line begins"), 15.sp) }
            Spacer(Modifier.height(2.dp))
            UnderTitle(card, stage, fitting)
        }
        Spacer(Modifier.width(12.dp))
        card.icon?.let { Picture(it, 28.dp, RoundedCornerShape(7.5.dp)) }
    }
    val length = card.mediaDurationMs
    if (position != null && length != null && length > 0L) {
        Spacer(Modifier.height(2.dp))
        Seek(position, length, color, card.mediaIsPlaying, stage) { stage.actions.seek(card, it) }
        Spacer(Modifier.height(2.dp))
    } else Spacer(Modifier.height(10.dp))
    val own = remember(card.actionIntents) { extraButtons(card) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Slot { own.firstOrNull()?.let { a -> PictureButton(a) { stage.onTouched(); stage.actions.press(card, a) } } }
        Slot { GlyphButton(Icons.Rounded.SkipPrevious, say("Bài trước", "Previous"), 33.dp) { stage.onTouched(); stage.actions.previous(card) } }
        Pressable(
            { stage.onTouched(); stage.actions.playPause(card) },
            Modifier.semantics { contentDescription = if (card.mediaIsPlaying) say("Tạm dừng", "Pause") else say("Phát", "Play") }
                .size(50.dp).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.10f))))
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
        ) {
            Icon(if (card.mediaIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(33.dp), Color.White)
        }
        Slot { GlyphButton(Icons.Rounded.SkipNext, say("Bài sau", "Next"), 33.dp) { stage.onTouched(); stage.actions.next(card) } }
        Slot { GlyphButton(OutputGlyph, say("Thiết bị phát", "Output"), 25.dp) { stage.onOutput(card) } }
    }
}

@Composable
private fun Slot(content: @Composable () -> Unit) = Box(Modifier.size(48.dp), Alignment.Center) { content() }

/** Buttons a player adds to the usual three, such as a heart. */
private fun extraButtons(card: IslandNotification): List<IslandNotificationAction> = card.actionIntents.filter {
    it.icon != null && it.pendingIntent != null && Regex(
        "prev|next|pause|play|stop|上一|下一|暂停|播放|停止|trước|sau|tiếp|dừng|phát|close|关闭|đóng", RegexOption.IGNORE_CASE
    ).find(it.title) == null
}

/** A cover turns over when another one comes. */
@Composable
private fun Cover(card: IslandNotification, size: Dp, color: Color) {
    val next = card.largeIcon ?: card.icon
    var shown by remember { mutableStateOf(next) }
    var song by remember { mutableStateOf(card.title) }
    val turn = remember { Animatable(0f) }
    LaunchedEffect(next, card.title) {
        if (song != card.title || turn.value != 0f) {
            song = card.title
            turn.animateTo(90f, tween(190, easing = FastOutLinearInEasing))
            shown = next
            turn.snapTo(-90f)
            turn.animateTo(0f, spring(0.72f, 260f))
        } else shown = next
    }
    Box(Modifier.size(size).graphicsLayer { rotationY = turn.value; cameraDistance = 9f * density }) {
        CoverPicture(shown, size, card, color)
    }
}

@Composable
private fun CoverPicture(cover: Bitmap?, size: Dp, card: IslandNotification, color: Color) {
    val shape = RoundedCornerShape(size * 0.18f)
    if (cover != null) CoverImage(cover, size, shape)
    else Box(Modifier.size(size).clip(shape).background(Ink.Pane), Alignment.Center) {
        Icon(signOf(card).icon, null, Modifier.size(size * 0.5f), color)
    }
}

private fun Modifier.passingLight(at: () -> Float) = drawBehind {
    val p = at()
    if (p >= 1f) return@drawBehind
    val half = 70.dp.toPx()
    val x = -half + (size.width + 2f * half) * p
    val alpha = 0.26f * kotlin.math.sin(Math.PI.toFloat() * p)
    // Over the whole height of the card, which this row is only the upper part of
    drawRect(
        Brush.horizontalGradient(
            0f to Color.Transparent, 0.5f to Color.White.copy(alpha = alpha), 1f to Color.Transparent, startX = x - half, endX = x + half
        ),
        androidx.compose.ui.geometry.Offset(-20.dp.toPx(), -20.dp.toPx()),
        androidx.compose.ui.geometry.Size(size.width + 40.dp.toPx(), 260.dp.toPx()), blendMode = BlendMode.Plus
    )
}

/** A title too long for its place runs by, soft at both ends. */
@Composable
private fun Running(text: String) {
    Box(
        Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            val soft = 12.dp.toPx() / size.width
            drawRect(Brush.horizontalGradient(1f - soft to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }
    ) {
        Line(
            text, 18.5.sp, weight = FontWeight.SemiBold,
            modifier = Modifier.basicMarquee(
                iterations = if (LocalAwake.current) Int.MAX_VALUE else 0, initialDelayMillis = 1_800, repeatDelayMillis = 1_800,
                spacing = MarqueeSpacing(44.dp), velocity = 34.dp
            ), clipped = false
        )
    }
}

/** Which line the user is waiting for, to show the island when it is sung. */
@Stable
private class Fitting {
    var line by mutableStateOf<Int?>(null)
}

/**
 * Who sings; and the line that is sung, when the song's words are known. Where they come at the wrong time the user can put
 * that right: a tap holds a line, another one says that it begins now.
 */
@Composable
private fun UnderTitle(card: IslandNotification, stage: CardStage, fitting: Fitting) {
    val song = if (stage.lyrics) rememberSong(card, stage.words) else null
    val clock = rememberSongClock(card)
    if (song == null || clock == null) return Line(card.text, 14.5.sp, Ink.Soft, FontWeight.Normal)
    val told = song.later()
    val words = song.karaoke
    val now = rememberMoment(clock, words, stage.lyrics, told ?: 0L)
    val held = fitting.line
    if (held != null) {
        // The card waits for as long as that may take
        LaunchedEffect(Unit) {
            repeat(12) {
                stage.onKeep()
                delay(5_000L)
            }
            fitting.line = null
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SmallGlyph(Icons.Rounded.ChevronLeft, say("Câu trước", "Line before")) {
                (held - 1 downTo 0).firstOrNull { words.parts[it] is Karaoke.Sung }?.let { fitting.line = it }
            }
            val line = words.parts.getOrNull(held) as? Karaoke.Sung
            Pressable({
                if (line != null) LyricOffsets.set(song.key, clock.now() - line.start - REACTION_MS)
                fitting.line = null
            }, Modifier.weight(1f).height(30.dp).clip(CircleShape).background(Ink.Pane).padding(horizontal = 12.dp)) {
                Line(line?.text.orEmpty(), 14.sp)
            }
            SmallGlyph(Icons.Rounded.ChevronRight, say("Câu sau", "Next line")) { words.nextLine(held).takeIf { it >= 0 }?.let { fitting.line = it } }
        }
        return
    }
    val at by remember(words, now) { derivedStateOf { words.at(now.value) } }
    val sung = (words.parts.getOrNull(at) as? Karaoke.Sung).takeIf { told != null }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val place = Modifier.weight(1f)
        when {
            told == null -> Line(say("Lời chưa khớp với video này", "These lyrics need timing"), 14.sp, Ink.Soft, FontWeight.Normal, place)
            sung == null -> Line(card.text, 14.5.sp, Ink.Soft, FontWeight.Normal, place)
            else -> SungLine(sung, now, 14.5.sp, Ink.Text, place.height(19.dp))
        }
        SmallGlyph(Icons.Rounded.Tune, say("Khớp lời với nhạc", "Fit the lyrics to the music"), if (song.trust == Trust.Sure || told == null) Ink.Soft else Ink.Orange) {
            stage.onTouched()
            // What is on now is where the singer may be, or a little ahead of it
            fitting.line = if (words.parts.getOrNull(at) is Karaoke.Sung && told != null) at else words.nextLine(at).takeIf { it >= 0 } ?: words.nextLine(-1)
        }
    }
}

/** From hearing the first word to the finger on the screen. */
private const val REACTION_MS = 180L

@Composable
private fun SmallGlyph(icon: ImageVector, label: String, color: Color = Ink.Text, onClick: () -> Unit) {
    Pressable(onClick, Modifier.semantics { contentDescription = label }.size(34.dp, 30.dp)) { Icon(icon, null, Modifier.size(20.dp), color) }
}

@Composable
private fun Seek(position: Long, length: Long, color: Color, playing: Boolean, stage: CardStage, onSeek: (Long) -> Unit) {
    var drag by remember { mutableFloatStateOf(-1f) }
    val now = if (drag >= 0f) drag else (position.toFloat() / length).coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(clockText((now * length).toLong(), up = true), 12.5.sp, Ink.Soft, figures = true)
        Spacer(Modifier.width(8.dp))
        GlowLine(
            now, color, playing, drag >= 0f,
            Modifier.weight(1f).pointerInput(length) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    stage.onTouched()
                    drag = (down.position.x / size.width).coerceIn(0f, 1f)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        drag = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                    onSeek((drag * length).toLong())
                    drag = -1f
                }
            }
        )
        Spacer(Modifier.width(8.dp))
        Line(clockText(length, up = true), 12.5.sp, Ink.Soft, figures = true)
    }
}

// ---- a call

@Composable
private fun CallBody(card: IslandNotification, stage: CardStage) = Body {
    val clock = rememberClock(card)
    if (card.largeIcon != null) {
        Picture(card.largeIcon, 50.dp)
        Spacer(Modifier.width(13.dp))
    } else AppPicture(card, 46.dp)
    Texts {
        Line(card.title.ifBlank { card.appName }, 18.sp, weight = FontWeight.SemiBold)
        when {
            card.mode == IslandMode.CallEnded -> Line(say("Đã kết thúc · ", "Ended · ") + clock.orEmpty(), 14.sp, Ink.Soft, figures = true)
            clock != null -> Line(clock, 14.sp, Ink.Green, figures = true)
            else -> Line(
                card.callStatusText.ifBlank { say("Cuộc gọi đến", "Incoming call") }, 14.sp,
                if (card.isCallRinging) Ink.Soft else Ink.Green, FontWeight.Normal
            )
        }
    }
    for (button in callButtons(card)) {
        val (icon, color) = when (button.role) {
            CallActionRole.HangUp -> Icons.Rounded.CallEnd to Ink.Stop
            CallActionRole.Answer -> Icons.Rounded.Call to Ink.Answer
            CallActionRole.Unmute -> Icons.Rounded.MicOff to Ink.Pane
            CallActionRole.Mute -> Icons.Rounded.Mic to Ink.Pane
            else -> Icons.Rounded.VolumeUp to Ink.Pane
        }
        Spacer(Modifier.width(10.dp))
        RoundButton(icon, button.action.title, 46.dp, color) {
            stage.onTouched()
            if (stage.actions.press(card, button.action) && button.role in listOf(CallActionRole.HangUp, CallActionRole.Answer)) {
                stage.onDone()
            }
        }
    }
}

private class CallButton(val action: IslandNotificationAction, val role: CallActionRole)

/** Only what the call app itself offers. */
private fun callButtons(card: IslandNotification): List<CallButton> {
    val real = card.actionIntents.filter { it.pendingIntent != null }
    fun first(role: CallActionRole) = real.firstOrNull { VoipCallDetector.classifyCallAction(it.title) == role }?.let { CallButton(it, role) }
    val titles = real.map { it.title }
    fun best(role: CallActionRole) = CallButtonPick.pick(titles, role)?.let { CallButton(real[it], role) }
    return listOfNotNull(
        first(CallActionRole.Unmute) ?: first(CallActionRole.Mute), first(CallActionRole.Speaker),
        best(CallActionRole.HangUp), best(CallActionRole.Answer)
    )
}

// ---- clocks and recordings

/** What a button of a clock or a recorder is for, told by its words. */
internal enum class ClockButton { Pause, Resume, Stop, Cancel, Lap, Other }

internal fun clockButton(title: String): ClockButton {
    val t = title.trim().lowercase()
    fun any(vararg words: String) = words.any { if (it.first().code > 0x2E80) it in t else Regex("(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})").containsMatchIn(t) }
    return when {
        any("resume", "start", "continue", "继续", "开始", "启动", "tiếp tục", "bắt đầu", "tiếp") -> ClockButton.Resume
        any("pause", "暂停", "tạm dừng", "tạm ngừng") -> ClockButton.Pause
        any("lap", "计次", "计圈", "圈", "vòng") -> ClockButton.Lap
        any("cancel", "delete", "reset", "discard", "close", "取消", "删除", "重置", "复位", "关闭", "huỷ", "hủy", "xoá", "xóa", "đặt lại", "bỏ") ->
            ClockButton.Cancel
        any("stop", "finish", "end", "save", "done", "停止", "结束", "完成", "保存", "dừng", "kết thúc", "lưu", "xong") -> ClockButton.Stop
        else -> ClockButton.Other
    }
}

@Composable
private fun ClockBody(card: IslandNotification, stage: CardStage) {
    val clock = rememberClock(card) ?: card.text
    val records = card.mode == IslandMode.ScreenRecording || card.mode == IslandMode.AudioRecording
    val running = !card.recordingPaused && card.recordingFrozenMs == null && !card.timerFinished
    val buttons = card.actionIntents.filter { it.title.isNotBlank() && it.pendingIntent != null }.map { it to clockButton(it.title) }
    val round = buttons.filter { it.second != ClockButton.Other }.distinctBy { it.second }.take(3)
    Body {
        when (card.mode) {
            IslandMode.Timer -> {
                val ms = card.clockMs(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()) ?: 0L
                Hourglass(card.timerTotalMs?.takeIf { it > 0 }?.let { ms.toFloat() / it } ?: if (card.timerFinished) 0f else 0.55f, running, 42.dp)
            }
            IslandMode.Stopwatch ->
                StopwatchDial(card.clockMs(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()) ?: 0L, 42.dp)
            IslandMode.ScreenRecording -> Box(Modifier.size(34.dp), Alignment.Center) { RecordDot(running, 19.dp) }
            else -> VoiceWave(running, DpSize(58.dp, 26.dp))
        }
        Spacer(Modifier.width(13.dp))
        Texts {
            Line(clock, 25.sp, weight = FontWeight.SemiBold, figures = true, height = 1.16.em)
            when (card.mode) {
                IslandMode.Timer -> if (card.timerFinished) say("Hết giờ", "Time's up") else say("Hẹn giờ", "Timer")
                IslandMode.Stopwatch -> say("Bấm giờ", "Stopwatch")
                IslandMode.ScreenRecording -> say("Quay màn hình", "Screen recorder")
                else -> null
            }?.let { Line(it, 13.5.sp, Ink.Soft, FontWeight.Normal) }
        }
        for ((action, role) in round) {
            Spacer(Modifier.width(if (action === round.first().first) 10.dp else 14.dp))
            val press = { stage.onTouched(); stage.actions.press(card, action); Unit }
            when {
                role == ClockButton.Stop && card.mode == IslandMode.ScreenRecording -> Pressable(
                    press, Modifier.height(42.dp).widthIn(min = 68.dp).clip(CircleShape).background(Ink.Stop).padding(horizontal = 16.dp)
                ) { Line(say("Dừng", "Stop"), 15.sp) }
                role == ClockButton.Stop -> RoundButton(Icons.Rounded.Stop, action.title, 42.dp, if (records) Ink.Stop else Ink.Pane, press)
                role == ClockButton.Cancel -> RoundButton(
                    if (card.mode == IslandMode.Stopwatch) Icons.Rounded.Replay else Icons.Rounded.Close, action.title, 42.dp, Ink.Pane, press
                )
                role == ClockButton.Lap -> RoundButton(Icons.Rounded.Flag, action.title, 42.dp, Ink.Pane, press)
                else -> RoundButton(
                    if (role == ClockButton.Pause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, action.title, 42.dp,
                    if (records) Ink.Pane else Ink.Press, press
                )
            }
        }
    }
    val rest = buttons.filter { it.second == ClockButton.Other }.take(3)
    if (rest.isNotEmpty()) Buttons { rest.forEach { ActionPill(card, it.first, stage, ends = false) } }
}

// ---- everything with a state: transfers, routes, deliveries, battery, devices

@Composable
private fun StateBody(card: IslandNotification, stage: CardStage) {
    val sign = signOf(card)
    val percent = percentOf(card)
    Body {
        val picture = pictureOf(card)
        if (picture != null) Picture(picture, 46.dp, iconShape(46.dp))
        else Box(
            Modifier.size(44.dp).clip(CircleShape).background(
                Brush.verticalGradient(listOf(sign.color.copy(alpha = 0.34f), sign.color.copy(alpha = 0.18f)))
            ), Alignment.Center
        ) { Icon(sign.icon, null, Modifier.size(25.dp), sign.color) }
        Spacer(Modifier.width(13.dp))
        Texts {
            Line(card.title.ifBlank { card.appName }, 17.5.sp, weight = FontWeight.SemiBold, lines = 2)
            val note = when {
                card.mode == IslandMode.DownloadUpload && card.transferState == TransferState.FAILED -> say("Không hoàn tất", "Failed")
                card.mode == IslandMode.DownloadUpload && card.transferDetail.isNotBlank() -> card.transferDetail
                card.mode == IslandMode.Battery -> ""
                else -> card.text
            }
            if (note.isNotBlank()) Line(note, 14.sp, Ink.Soft, FontWeight.Normal, lines = 2)
        }
        val figure = percent?.let { "$it%" } ?: card.text.takeIf { card.mode == IslandMode.Battery }
        if (figure != null) {
            Spacer(Modifier.width(10.dp))
            Line(figure, 24.sp, weight = FontWeight.SemiBold, figures = true)
        }
    }
    if (percent != null) {
        val shown by animateFloatAsState(percent / 100f, tween(450), label = "progress")
        Spacer(Modifier.height(6.dp))
        GlowLine(shown, sign.color, card.transferState == TransferState.ACTIVE && percent < 100, false, Modifier.fillMaxWidth())
    }
    val buttons = card.actionIntents.filter {
        it.title.isNotBlank() && !it.hasRemoteInput &&
            (it.pendingIntent != null || card.mode == IslandMode.Flashlight || card.mode == IslandMode.Hotspot)
    }
    if (buttons.isNotEmpty()) Buttons(if (percent != null) 6.dp else 14.dp) { buttons.take(3).forEach { ActionPill(card, it, stage) } }
}

// ---- buttons

@Composable
internal fun Buttons(above: Dp = 14.dp, content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = above), Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun RowScope.ActionPill(card: IslandNotification, action: IslandNotificationAction, stage: CardStage, ends: Boolean = true) =
    Pill(action.title) {
        stage.onTouched()
        if (stage.actions.press(card, action) && ends) stage.onDone()
    }

@Composable
internal fun RowScope.Pill(label: String, color: Color = Ink.Pane, onClick: () -> Unit) {
    Pressable(
        onClick, Modifier.weight(1f, fill = true).height(42.dp).clip(CircleShape).background(color).padding(horizontal = 12.dp)
    ) { Line(label, 14.5.sp) }
}

/** Pressed for a moment it does what it says, for whatever then goes along with the finger. */
@Composable
internal fun RowScope.HoldPill(label: String, onHold: () -> Unit) {
    val act by rememberUpdatedState(onHold)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(0.5f, 620f), label = "hold")
    Box(
        Modifier.weight(1f, fill = true).graphicsLayer { scaleX = scale; scaleY = scale }.height(42.dp).clip(CircleShape).background(Ink.Press)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    pressed = true
                    var held = true
                    val up = withTimeoutOrNull(180L) { waitForUpOrCancellation().also { held = false } }
                    pressed = false
                    if (held) act() else up?.consume()
                }
            }.padding(horizontal = 12.dp), Alignment.Center
    ) { Line(label, 14.5.sp) }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Dp, color: Color, onClick: () -> Unit) {
    Pressable(onClick, Modifier.semantics { contentDescription = label }.size(size).clip(CircleShape).background(color)) {
        Icon(icon, null, Modifier.size(size * 0.54f), Color.White)
    }
}

@Composable
private fun GlyphButton(icon: ImageVector, label: String, size: Dp, onClick: () -> Unit) {
    Pressable(onClick, Modifier.semantics { contentDescription = label }.size(maxOf(size, 48.dp))) {
        Icon(icon, null, Modifier.size(size), Ink.Text)
    }
}

@Composable
private fun PictureButton(action: IslandNotificationAction, onClick: () -> Unit) {
    val picture = remember(action.icon) { action.icon?.let(::asGlyph) } ?: return
    Pressable(onClick, Modifier.semantics { contentDescription = action.title }.size(48.dp)) {
        Icon(picture, null, Modifier.size(25.dp), Ink.Text)
    }
}

/** Gives a little under the finger and lights up. */
@Composable
private fun Pressable(onClick: () -> Unit, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(0.5f, 620f), label = "press")
    val lit by animateFloatAsState(if (pressed) 1f else 0f, if (pressed) tween(60) else tween(320), label = "lit")
    Box(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                if (lit <= 0.01f) return@drawBehind
                val r = size.minDimension * 0.75f
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.34f * lit), Color.Transparent), radius = r), r, blendMode = BlendMode.Plus)
            }
            .clickable(touch, null, role = Role.Button, onClick = onClick).then(modifier),
        Alignment.Center, content = content
    )
}
