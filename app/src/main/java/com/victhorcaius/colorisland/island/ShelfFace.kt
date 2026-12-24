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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.say
import com.victhorcaius.colorisland.shelf.LocalDrag
import com.victhorcaius.colorisland.shelf.LocalShelf
import com.victhorcaius.colorisland.shelf.Shelf
import com.victhorcaius.colorisland.shelf.ShelfItem
import com.victhorcaius.colorisland.shelf.ShelfKind
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The card of the shelf, as long as something is on it or may be put there. */
internal object ShelfCard {
    const val KEY = "shelf"

    /** [news] changes with everything that is put there, which makes it worth showing again. */
    fun of(count: Int, news: Int) = IslandNotification(
        key = KEY, packageName = "", appName = "ColorIsland", title = say("Khay tạm", "Shelf"), text = "$count", timeMillis = 0L, mode = IslandMode.Shelf,
        category = "shelf $news", progress = count, progressMax = Shelf.ROOM
    )
}

private val Tray = Icons.Rounded.MoveToInbox
private val TrayColours = listOf(Color(0xFF35DDC4), Color(0xFF1C9BE8))

/** Where things that are dragged can be let go, and where they wait until they are dragged out again. */
@Composable
internal fun ShelfBody(stage: CardStage) {
    val shelf = LocalShelf.current
    val drag = LocalDrag.current
    val items by shelf.items.collectAsState()
    val thumbs by shelf.thumbs.collectAsState()
    val coming by shelf.coming.collectAsState()
    val refused by shelf.refused.collectAsState()
    var chosen by remember { mutableStateOf<String?>(null) }
    val picked = items.firstOrNull { it.id == chosen }
    val full = items.size >= Shelf.ROOM
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val lift by animateFloatAsState(if (drag.on && drag.inside) 1f else 0f, spring(0.45f, 420f), label = "tray")
        Box(
            Modifier.size(40.dp).graphicsLayer { (1f + 0.12f * lift).let { scaleX = it; scaleY = it } }.clip(iconShape(40.dp))
                .background(Brush.linearGradient(TrayColours)), Alignment.Center
        ) { Icon(Tray, null, Modifier.size(24.dp), Color.White) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Line(
                when {
                    drag.on && drag.inside -> say("Thả ra để giữ lại", "Let go to keep it")
                    drag.on -> say("Kéo vào đây", "Drag it here")
                    else -> say("Khay tạm", "Shelf")
                }, 17.sp, weight = FontWeight.SemiBold
            )
            Line(
                when {
                    refused -> say("App này không cho lấy nội dung đó", "The app did not hand that over")
                    drag.on && full -> say("Khay đầy, mục cũ nhất sẽ nhường chỗ", "Full, the oldest one makes room")
                    drag.on -> say("Còn ${Shelf.ROOM - items.size} chỗ trống", "Room for ${Shelf.ROOM - items.size} more")
                    picked != null -> say("Đã chép, dán được rồi", "Copied, ready to paste")
                    items.isEmpty() -> say("Đang lưu…", "Saving…")
                    else -> say("Chạm để chép, giữ để kéo ra", "Tap to copy, hold to drag out")
                }, 13.5.sp, if (refused) Ink.Orange else Ink.Soft, FontWeight.Normal
            )
        }
        Spacer(Modifier.width(10.dp))
        Line("${items.size}/${Shelf.ROOM}", 15.sp, Ink.Soft, figures = true)
    }
    Spacer(Modifier.height(14.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 8.dp
        val side = (maxWidth - gap * (Shelf.ROOM - 1)) / Shelf.ROOM
        Box(Modifier.fillMaxWidth().height(side)) {
            // While it is full the place of the oldest one is the next to be taken
            Places(if (drag.on) (if (full) 0 else items.size) else -1, items.size, coming, drag.on && drag.inside, side, gap)
            items.forEachIndexed { i, item ->
                key(item.id) {
                    val x by animateFloatAsState(i.toFloat(), spring(0.78f, 380f), label = "place")
                    Tile(
                        item, thumbs[item.id], side, item.id == chosen, drag.on && full && i == 0,
                        Modifier.offset { IntOffset(((side + gap).toPx() * x).roundToInt(), 0) },
                        onTap = {
                            stage.onTouched()
                            if (chosen == item.id) chosen = null else {
                                chosen = item.id
                                shelf.copy(item)
                            }
                        },
                        onHold = { if (shelf.dragOut(view, listOf(item))) stage.onDone() }
                    )
                }
            }
        }
    }
    if (drag.on || items.isEmpty()) return
    Buttons {
        if (picked != null) {
            Pill(say("Mở", "Open")) { shelf.open(picked); stage.onDone() }
            Pill(say("Chia sẻ", "Share")) { shelf.share(listOf(picked)); stage.onDone() }
            Pill(say("Xoá", "Remove")) { stage.onTouched(); shelf.remove(listOf(picked)) }
        } else {
            if (items.size > 1) HoldPill(say("Kéo tất cả", "Drag all")) { if (shelf.dragOut(view, items)) stage.onDone() }
            Pill(say("Chia sẻ", "Share")) { shelf.share(items); stage.onDone() }
            Pill(say("Xoá hết", "Clear")) { stage.onDone(); shelf.remove(items) }
        }
    }
}

/** The empty places, and a light round the one that is taken next. */
@Composable
private fun Places(next: Int, taken: Int, coming: Int, inside: Boolean, side: Dp, gap: Dp) {
    // It breathes to be found, and is still once it has been
    val seconds = rememberSeconds((next >= 0 && !inside || coming > 0) && LocalAwake.current)
    val near by animateFloatAsState(if (inside) 1f else 0f, tween(180), label = "near")
    val there by animateFloatAsState(if (next >= 0) 1f else 0f, tween(260), label = "offered")
    Canvas(Modifier.fillMaxSize()) {
        val w = side.toPx()
        val r = CornerRadius(w * CORNER)
        for (i in 0 until Shelf.ROOM) {
            val at = Offset(i * (w + gap.toPx()), 0f)
            if (i >= taken) {
                drawRoundRect(Color.White.copy(alpha = 0.055f), at, Size(w, w), r)
                val line = 1.dp.toPx()
                drawRoundRect(
                    Color.White.copy(alpha = 0.20f), at + Offset(line / 2f, line / 2f), Size(w - line, w - line), r,
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.5.dp.toPx())))
                )
            }
            if (i in taken until taken + coming) wait(at + Offset(w / 2f, w / 2f), w * 0.17f, seconds())
            if (i == next && there > 0.01f) {
                val breath = 0.5f + 0.5f * sin(seconds() * 2f * PI.toFloat() * 0.8f)
                val strength = there * (0.35f + 0.25f * breath + 0.4f * near).coerceAtMost(1f)
                drawRoundRect(Ink.Press.copy(alpha = 0.22f * strength), at, Size(w, w), r)
                val line = (1.4f + 1f * near).dp.toPx()
                drawRoundRect(Ink.Blue.copy(alpha = strength), at + Offset(line / 2f, line / 2f), Size(w - line, w - line), r, style = Stroke(line))
                val arm = w * (0.13f + 0.03f * near)
                val c = at + Offset(w / 2f, w / 2f)
                val pen = 2.2.dp.toPx()
                if (i >= taken) {
                    drawLine(Color.White.copy(alpha = strength), c - Offset(arm, 0f), c + Offset(arm, 0f), pen, StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = strength), c - Offset(0f, arm), c + Offset(0f, arm), pen, StrokeCap.Round)
                }
            }
        }
    }
}

/** Something is still being copied. */
private fun DrawScope.wait(c: Offset, r: Float, t: Float) = drawArc(
    Ink.Blue, t * 320f % 360f, 100f, false, c - Offset(r, r), Size(2f * r, 2f * r), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
)

private const val CORNER = 0.26f

@Composable
private fun Tile(
    item: ShelfItem, thumb: Bitmap?, side: Dp, chosen: Boolean, leaves: Boolean, modifier: Modifier, onTap: () -> Unit, onHold: () -> Unit
) {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val there = remember { Animatable(0f) }
    LaunchedEffect(Unit) { there.animateTo(1f, spring(0.52f, 340f)) }
    val pressed = remember { mutableStateOf(false) }
    val give by animateFloatAsState(if (pressed.value) 0.9f else if (leaves) 0.86f else 1f, spring(0.55f, 520f), label = "give")
    val dim by animateFloatAsState(if (leaves) 0.4f else 1f, tween(200), label = "leaves")
    val mark by animateFloatAsState(if (chosen) 1f else 0f, spring(0.6f, 420f), label = "chosen")
    val shape = RoundedCornerShape(side * CORNER)
    Box(
        modifier.size(side).graphicsLayer {
            val s = give * (0.55f + 0.45f * there.value)
            scaleX = s
            scaleY = s
            alpha = (there.value * 1.6f).coerceIn(0f, 1f) * dim
        }.semantics {
            contentDescription = item.name
            role = Role.Button
            onClick { tap(); true }
        }.pointerInput(item.id) {
            awaitEachGesture {
                awaitFirstDown().consume()
                pressed.value = true
                var held = true
                // A tap copies, a finger that stays takes it along
                val up = withTimeoutOrNull(HOLD_MS) { waitForUpOrCancellation().also { held = false } }
                pressed.value = false
                if (held) hold() else if (up != null) {
                    up.consume()
                    tap()
                }
            }
        }
    ) {
        Box(Modifier.fillMaxSize().clip(shape)) { Inside(item, thumb, side) }
        Canvas(Modifier.fillMaxSize()) {
            if (mark <= 0.01f) return@Canvas
            val line = 2.2.dp.toPx() * mark
            drawRoundRect(Ink.Press, Offset(line / 2f, line / 2f), Size(size.width - line, size.height - line), CornerRadius(size.width * CORNER), Stroke(line))
        }
        if (mark > 0.01f) Box(
            Modifier.align(Alignment.BottomEnd).padding(3.dp).graphicsLayer { scaleX = mark; scaleY = mark }.size(16.dp).clip(CircleShape).background(Ink.Press),
            Alignment.Center
        ) { Icon(Icons.Rounded.Check, null, Modifier.size(12.dp), Color.White) }
    }
}

/** As long as Android waits before it lets a text be dragged. */
private const val HOLD_MS = 330L

@Composable
private fun Inside(item: ShelfItem, thumb: Bitmap?, side: Dp) {
    val image = remember(thumb) { thumb?.takeUnless { it.isRecycled }?.asImageBitmap() }
    when {
        image != null && item.kind == ShelfKind.Sticker ->
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.10f)).padding(side * 0.09f)) { Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        image != null -> {
            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (item.kind == ShelfKind.Video) OnVideo(item, side)
            else if (item.kind == ShelfKind.Audio) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)), Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(side * 0.42f), Color.White)
            }
        }
        item.kind == ShelfKind.Text -> Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.15f)).padding(horizontal = side * 0.13f, vertical = side * 0.11f)) {
            Line(item.text.trim(), 9.sp, Ink.Text, FontWeight.Normal, lines = 4, height = 1.26.em)
        }
        item.kind == ShelfKind.Link -> Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3F8CFF), Color(0xFF2467DB)))).padding(horizontal = 4.dp),
            Arrangement.Center, Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.Link, null, Modifier.size(side * 0.44f), Color.White)
            Line(item.host, 8.5.sp, Color.White)
        }
        item.kind == ShelfKind.Audio -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFF7A9A), Color(0xFFE8395F)))), Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, Modifier.size(side * 0.5f), Color.White)
        }
        item.kind == ShelfKind.Video -> Box(Modifier.fillMaxSize().background(Color(0xFF2A2F38))) { OnVideo(item, side) }
        else -> Sheet(item, side)
    }
}

@Composable
private fun OnVideo(item: ShelfItem, side: Dp) = Box(
    Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))) }
) {
    Box(Modifier.align(Alignment.Center).size(side * 0.4f).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f)), Alignment.Center) {
        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(side * 0.30f), Color.White)
    }
    if (item.lengthMs > 0L) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)) { Line(clockText(item.lengthMs, up = true), 8.5.sp, Color.White, figures = true) }
}

/** A sheet of paper with a corner turned down, in the colour ColorOS gives this kind of file. */
@Composable
private fun Sheet(item: ShelfItem, side: Dp) {
    val colour = sheetColour(item.ending)
    Column(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 3.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(side * 0.42f, side * 0.52f), Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val fold = size.width * 0.32f
                val r = size.width * 0.14f
                drawPath(Path().apply {
                    moveTo(r, 0f)
                    lineTo(size.width - fold, 0f)
                    lineTo(size.width, fold)
                    lineTo(size.width, size.height - r)
                    quadraticTo(size.width, size.height, size.width - r, size.height)
                    lineTo(r, size.height)
                    quadraticTo(0f, size.height, 0f, size.height - r)
                    lineTo(0f, r)
                    quadraticTo(0f, 0f, r, 0f)
                }, colour)
                drawPath(Path().apply {
                    moveTo(size.width - fold, 0f)
                    lineTo(size.width - fold, fold)
                    lineTo(size.width, fold)
                    close()
                }, Color.White.copy(alpha = 0.45f))
            }
            Box(Modifier.padding(bottom = 3.dp)) { Line(item.ending.ifEmpty { "•••" }, if (item.ending.length > 3) 6.5.sp else 7.5.sp, Color.White, FontWeight.Bold) }
        }
        Spacer(Modifier.height(2.dp))
        Line(item.name.substringBeforeLast('.'), 8.sp, Ink.Text)
    }
}

private fun sheetColour(ending: String): Color = when (ending) {
    "PDF" -> Color(0xFFF2453D)
    "DOC", "DOCX", "RTF", "ODT" -> Color(0xFF3B82F6)
    "XLS", "XLSX", "CSV", "ODS" -> Color(0xFF22A65B)
    "PPT", "PPTX", "ODP" -> Color(0xFFF47B20)
    "ZIP", "RAR", "7Z", "TAR", "GZ" -> Color(0xFFEFB01D)
    "APK", "APKS", "XAPK" -> Color(0xFF35C27B)
    "TXT", "MD", "LOG", "JSON", "XML" -> Color(0xFF8A94A6)
    else -> Color(0xFF6C7BFF)
}

/** The last thing that came, with the ones before peeping out behind it. */
@Composable
internal fun ShelfSign(size: Dp) {
    val shelf = LocalShelf.current
    val items by shelf.items.collectAsState()
    val thumbs by shelf.thumbs.collectAsState()
    val last = items.lastOrNull() ?: return Box(Modifier.size(size), Alignment.Center) { Icon(Tray, null, Modifier.size(size * 0.9f), Ink.Teal) }
    Box(Modifier.size(size), Alignment.Center) {
        val own = size * 0.84f
        for (n in min(items.size, 3) - 1 downTo 1) Box(
            Modifier.size(own).graphicsLayer {
                rotationZ = if (n == 1) 13f else -11f
                translationX = (if (n == 1) 1.6f else -1.6f) * density
            }.clip(iconShape(own)).background(if (n == 1) Color(0xFF6E7682) else Color(0xFF4C535D))
        )
        Box(Modifier.size(own).clip(iconShape(own)).background(Color(0xFF2B313A))) {
            val image = remember(thumbs[last.id]) { thumbs[last.id]?.asImageBitmap() }
            if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(Brush.linearGradient(TrayColours)), Alignment.Center) {
                Icon(if (last.kind == ShelfKind.Link) Icons.Rounded.Link else if (last.kind == ShelfKind.Audio) Icons.Rounded.MusicNote else Tray, null, Modifier.size(own * 0.66f), Color.White)
            }
        }
    }
}
