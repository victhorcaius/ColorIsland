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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.EnergySavingsLeaf
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.TransferState
import com.victhorcaius.colorisland.model.say
import kotlin.math.roundToInt

/** The sign and colour an event is known by. */
internal class Sign(val icon: ImageVector, val color: Color)

internal fun signOf(card: IslandNotification): Sign = if (card.mode == IslandMode.Shelf) ShelfTray else when (IslandEvent.forNotification(card)) {
    IslandEvent.PLUGGED_IN, IslandEvent.FULLY_CHARGED -> Sign(Icons.Rounded.Bolt, Ink.Green)
    IslandEvent.PLUGGED_OUT -> Sign(Icons.Rounded.BatteryStd, Ink.Text)
    IslandEvent.LOW_BATTERY -> Sign(Icons.Rounded.BatteryAlert, Ink.Red)
    IslandEvent.BATTERY_SAVER -> Sign(Icons.Rounded.EnergySavingsLeaf, Ink.Yellow)
    IslandEvent.WIFI -> Sign(Icons.Rounded.Wifi, Ink.Blue)
    IslandEvent.WIFI_DISCONNECTED -> Sign(Icons.Rounded.WifiOff, Ink.Soft)
    IslandEvent.VPN -> Sign(Icons.Rounded.VpnKey, Ink.Green)
    IslandEvent.VPN_DISCONNECTED -> Sign(Icons.Rounded.VpnKey, Ink.Red)
    IslandEvent.BLUETOOTH -> Sign(Icons.Rounded.Bluetooth, Ink.Blue)
    IslandEvent.USB_CONNECTED -> Sign(Icons.Rounded.Usb, Ink.Blue)
    IslandEvent.USB_DISCONNECTED -> Sign(Icons.Rounded.Usb, Ink.Soft)
    IslandEvent.HEADPHONES_CONNECTED -> Sign(Icons.Rounded.Headphones, Ink.Blue)
    IslandEvent.HEADPHONES_DISCONNECTED -> Sign(Icons.Rounded.Headphones, Ink.Soft)
    IslandEvent.HOTSPOT -> Sign(Icons.Rounded.WifiTethering, Ink.Teal)
    IslandEvent.AIRPLANE_MODE -> Sign(Icons.Rounded.AirplanemodeActive, Ink.Orange)
    IslandEvent.RING -> Sign(Icons.Rounded.Notifications, Ink.Text)
    IslandEvent.VIBRATE -> Sign(Icons.Rounded.Vibration, Ink.Text)
    IslandEvent.SILENT -> Sign(Icons.Rounded.NotificationsOff, Ink.Red)
    IslandEvent.DND, IslandEvent.MODE -> Sign(Icons.Rounded.Bedtime, Ink.Violet)
    IslandEvent.VOLUME -> Sign(Icons.Rounded.VolumeUp, Ink.Text)
    IslandEvent.CALL -> Sign(Icons.Rounded.Call, Ink.Green)
    IslandEvent.CALL_ENDED -> Sign(Icons.Rounded.CallEnd, Ink.Red)
    IslandEvent.MUSIC -> Sign(Icons.Rounded.MusicNote, Ink.Teal)
    IslandEvent.NAVIGATION -> Sign(Icons.Rounded.Navigation, Ink.Teal)
    IslandEvent.LIVE_ACTIVITY -> Sign(Icons.Rounded.LocalShipping, Ink.Orange)
    IslandEvent.UPLOAD, IslandEvent.BACKUP -> Sign(Icons.Rounded.ArrowUpward, Ink.Blue)
    IslandEvent.DOWNLOAD, IslandEvent.FILE_COPY_MOVE, IslandEvent.FILE_DELETE, IslandEvent.APP_INSTALL ->
        Sign(Icons.Rounded.ArrowDownward, Ink.Blue)
    IslandEvent.FLASHLIGHT -> Sign(Icons.Rounded.FlashlightOn, Ink.Yellow)
    IslandEvent.SCREEN_RECORDING -> Sign(Icons.Rounded.Mic, Ink.Red)
    IslandEvent.AUDIO_RECORDING -> Sign(Icons.Rounded.Mic, Ink.Red)
    IslandEvent.TIMER, IslandEvent.TIMER_FINISHED -> Sign(Icons.Rounded.Timer, Ink.Orange)
    IslandEvent.STOPWATCH -> Sign(Icons.Rounded.Alarm, Ink.Orange)
    IslandEvent.NOTIFICATION, IslandEvent.FACE_UNLOCK, null -> Sign(Icons.Rounded.Notifications, Ink.Blue)
}

private val ShelfTray = Sign(Icons.Rounded.MoveToInbox, Ink.Teal)

/** Picture of a card in the capsule and the ring: a cover, a person, else the app. */
internal fun pictureOf(card: IslandNotification): Bitmap? = when (card.mode) {
    IslandMode.Music, IslandMode.IncomingCall -> card.largeIcon ?: card.icon
    IslandMode.Notification, IslandMode.LiveActivity -> card.icon ?: card.largeIcon
    IslandMode.Navigation -> card.largeIcon ?: card.icon
    else -> null
}

/** "250 m • 12 min" tells the distance first, and that is what fits. */
internal fun shortRoute(card: IslandNotification): String {
    val parts = (card.text + " • " + card.title).split('•', '·', '-', '|').map { it.trim() }.filter { it.isNotEmpty() }
    return parts.firstOrNull { it.first().isDigit() && it.length <= 9 } ?: parts.firstOrNull().orEmpty()
}

internal fun percentOf(card: IslandNotification): Int? =
    if (card.progressMax > 0) (card.progress * 100f / card.progressMax).roundToInt().coerceIn(0, 100) else null

/**
 * The capsule as ColorOS builds it: a sign on the left of the lens, a word or a figure on the right.
 */
@Composable
internal fun CapsuleFace(card: IslandNotification, frame: IslandFrame, private: Boolean, modifier: Modifier = Modifier) {
    val sign = signOf(card)
    val height = with(LocalDensity.current) { frame.capsuleHeight.toDp() }
    // A capsule that is high but not wide has less room beside the lens than between its edges
    val side = with(LocalDensity.current) { frame.sideLimit.toDp() }
    val icon = min(height * 0.69f, side * 0.8f)
    val inset = min((height - icon) / 2f, max(side - icon - 3.dp, 2.dp))
    val ring = card.mode == IslandMode.DownloadUpload && percentOf(card) != null &&
        card.transferState != TransferState.COMPLETE && card.transferState != TransferState.FAILED
    AroundLens(
        frame, modifier,
        left = { Box(Modifier.padding(start = inset, end = 3.dp)) { LeftSign(card, sign, icon) } },
        right = {
            Box(Modifier.padding(start = 2.dp, end = if (ring) inset else inset + 4.dp)) { RightValue(card, sign, icon, private) }
        }
    )
}

/** Whether covers turn like a record while they are heard. */
internal val LocalSpin = compositionLocalOf { true }

/** A cover is a soft square as in ColorOS, or a disc that turns while the music plays; everything else is round. */
@Composable
internal fun CapsulePicture(card: IslandNotification, picture: Bitmap, size: Dp, round: Boolean = false) {
    if (card.mode != IslandMode.Music) return Picture(picture, size, CircleShape)
    if (!LocalSpin.current) return CoverImage(picture, size, if (round) CircleShape else iconShape(size))
    val seconds = rememberSeconds(card.mediaIsPlaying && LocalAwake.current)
    CoverImage(picture, size, CircleShape, Modifier.graphicsLayer { rotationZ = seconds() * SPIN_DEGREES % 360f })
}

private const val SPIN_DEGREES = 45f

/** What is put away on a screen without a lens: a dot like the camera with the cover, the person or the app in it. */
@Composable
internal fun DotFace(card: IslandNotification, size: Dp, modifier: Modifier = Modifier) {
    val inside = size - 4.dp
    val picture = pictureOf(card) ?: card.icon
    Box(modifier.size(size), Alignment.Center) {
        if (picture != null) CapsulePicture(card, picture, inside, round = true) else signOf(card).let { Icon(it.icon, null, Modifier.size(inside * 0.72f), it.color) }
    }
}

@Composable
internal fun LeftSign(card: IslandNotification, sign: Sign, size: Dp) {
    val picture = pictureOf(card)
    when {
        card.mode == IslandMode.ScreenRecording || card.mode == IslandMode.AudioRecording ->
            Box(Modifier.size(size), Alignment.Center) { RecordDot(!card.recordingPaused, size * 0.52f) }
        card.mode == IslandMode.Shelf -> ShelfSign(size)
        card.mode == IslandMode.Timer -> {
            val left = card.clockMs(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()) ?: 0L
            val total = card.timerTotalMs ?: 0L
            Hourglass(if (total > 0L) left.toFloat() / total else 0.55f, false, size)
        }
        card.mode == IslandMode.Stopwatch ->
            StopwatchDial(card.clockMs(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()) ?: 0L, size)
        card.mode == IslandMode.IncomingCall && picture == null || card.mode == IslandMode.CallEnded ->
            Box(Modifier.size(size).clip(CircleShape).background(sign.color), Alignment.Center) {
                Icon(sign.icon, null, Modifier.size(size * 0.62f), Color.White)
            }
        picture != null && card.mode == IslandMode.Navigation -> Picture(picture, size, iconShape(size))
        picture != null -> CapsulePicture(card, picture, size)
        else -> Icon(sign.icon, null, Modifier.size(size * 0.94f), sign.color)
    }
}

@Composable
private fun RightValue(card: IslandNotification, sign: Sign, icon: Dp, private: Boolean) {
    val clock = rememberClock(card)
    when (card.mode) {
        IslandMode.Music -> SoundBars(card.mediaIsPlaying, coverColor(card.largeIcon), Modifier.size(icon * 0.86f, icon * 0.78f))
        IslandMode.Notification ->
            if (private) Box(Modifier.size(7.dp).clip(CircleShape).background(Ink.Blue))
            else Line(card.title.ifBlank { card.appName }.replace('\n', ' '), weight = FontWeight.SemiBold)
        IslandMode.DownloadUpload -> when {
            card.transferState == TransferState.COMPLETE -> Line(say("Xong", "Done"), color = Ink.Green)
            card.transferState == TransferState.FAILED -> Line(say("Lỗi", "Failed"), color = Ink.Red)
            else -> percentOf(card)?.let { Ring(it / 100f, sign.color, Modifier.size(icon * 0.92f)) }
                ?: Line("…", color = Ink.Soft)
        }
        IslandMode.LiveActivity ->
            Line(percentOf(card)?.let { "$it%" } ?: card.title, color = sign.color, figures = true)
        IslandMode.Navigation -> Line(shortRoute(card), color = sign.color, weight = FontWeight.SemiBold)
        IslandMode.IncomingCall -> if (card.isCallRinging && !private && card.title.isNotBlank()) {
            Line(card.title, color = Ink.Green, weight = FontWeight.SemiBold)
        } else Line(
            clock ?: card.callStatusText.ifBlank { say("Gọi đến", "Calling") }, color = Ink.Green, figures = clock != null
        )
        IslandMode.CallEnded -> Line(clock.orEmpty(), color = Ink.Red, figures = true)
        IslandMode.Timer ->
            Line(if (card.timerFinished) say("Hết giờ", "Time's up") else clock ?: card.text, figures = true)
        IslandMode.Stopwatch, IslandMode.ScreenRecording, IslandMode.AudioRecording ->
            Line(clock.orEmpty(), figures = true)
        IslandMode.Hotspot, IslandMode.Flashlight -> Line(say("Bật", "On"), color = sign.color)
        IslandMode.Volume -> Line(card.text, figures = true)
        IslandMode.Shelf -> Line(say("${card.progress} mục", if (card.progress == 1) "1 item" else "${card.progress} items"))
        IslandMode.Battery -> Line(Regex("\\d+\\s*%").find(card.text)?.value ?: card.text, color = sign.color, figures = true)
        IslandMode.Bluetooth ->
            Line(percentOf(card)?.takeIf { it > 0 }?.let { "$it%" } ?: card.title.ifBlank { card.text }, color = sign.color)
        IslandMode.Empty -> Line(card.text, color = sign.color)
    }
}

/** [left] and [right] of the lens, at the two ends of a capsule that is always equally wide. */
@Composable
private fun AroundLens(
    frame: IslandFrame,
    modifier: Modifier,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit
) = Layout({ Box { left() }; Box { right() } }, modifier) { parts, _ ->
    val height = frame.capsuleHeight.roundToInt()
    val limit = Constraints(maxWidth = frame.sideLimit.roundToInt(), maxHeight = height)
    val a = parts[0].measure(limit)
    val b = parts[1].measure(limit)
    val width = frame.capsuleWidth.roundToInt()
    layout(width, height) {
        a.place(0, (height - a.height) / 2)
        b.place(width - b.width, (height - b.height) / 2)
    }
}
