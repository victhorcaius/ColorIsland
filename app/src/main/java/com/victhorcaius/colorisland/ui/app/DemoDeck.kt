/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.SystemClock
import android.view.View
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.island.CardActions
import com.victhorcaius.colorisland.island.IslandBrain
import com.victhorcaius.colorisland.island.IslandFilter
import com.victhorcaius.colorisland.island.ShelfCard
import com.victhorcaius.colorisland.model.CallActionRole
import com.victhorcaius.colorisland.model.CallEnd
import com.victhorcaius.colorisland.model.CallEndReason
import com.victhorcaius.colorisland.model.DeviceStates
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandNotificationAction
import com.victhorcaius.colorisland.model.TransferKind
import com.victhorcaius.colorisland.model.TransferState
import com.victhorcaius.colorisland.model.VoipCallDetector
import com.victhorcaius.colorisland.model.VolumeDirection
import com.victhorcaius.colorisland.model.VolumeStates
import com.victhorcaius.colorisland.model.VolumeStream
import com.victhorcaius.colorisland.model.say
import com.victhorcaius.colorisland.shelf.ShelfHost
import com.victhorcaius.colorisland.shelf.ShelfItem
import com.victhorcaius.colorisland.shelf.ShelfKind
import com.victhorcaius.colorisland.util.UnlockScan
import com.victhorcaius.colorisland.util.demoNoopIntent
import com.victhorcaius.colorisland.util.quietly
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What can be sent to the little phone. */
internal enum class DemoKind(val label: Int, val icon: ImageVector) {
    Message(R.string.try_message, Icons.Rounded.ChatBubble),
    Apps(R.string.demo_apps, Icons.Rounded.Apps),
    Music(R.string.event_music, Icons.Rounded.MusicNote),
    Call(R.string.demo_call, Icons.Rounded.Call),
    Timer(R.string.event_timer, Icons.Rounded.Timer),
    Stopwatch(R.string.demo_stopwatch, Icons.Rounded.AvTimer),
    Voice(R.string.demo_voice, Icons.Rounded.Mic),
    Screen(R.string.demo_screen, Icons.Rounded.Videocam),
    Route(R.string.event_route, Icons.Rounded.Navigation),
    Delivery(R.string.demo_delivery, Icons.Rounded.LocalShipping),
    Download(R.string.demo_download, Icons.Rounded.Download),
    Charging(R.string.try_charging, Icons.Rounded.BatteryChargingFull),
    Ringer(R.string.event_ringer, Icons.Rounded.NotificationsOff),
    Volume(R.string.event_volume, Icons.Rounded.VolumeUp),
    Buds(R.string.demo_buds, Icons.Rounded.Headphones),
    Torch(R.string.event_torch, Icons.Rounded.FlashlightOn),
    Shelf(R.string.demo_shelf, Icons.Rounded.MoveToInbox)
}

/**
 * The events on the little phone in the app and the brain that shows them, the same one the real island has. Their buttons
 * work, and nothing of it leaves the app.
 */
@Stable
internal class DemoDeck(context: Context, repository: INotificationRepository, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val intent = demoNoopIntent(app)
    val brain = IslandBrain(scope)

    var cards by mutableStateOf<List<IslandNotification>>(emptyList())
        private set

    /** The settings as they are being tried. */
    var settings = ColorIslandSettings.Default

    /** The island is being dragged about: nothing may open under the finger. */
    var calm = false
        set(on) {
            field = on
            touched = touched || on
        }

    /** Do Not Disturb on the little phone. */
    var still by mutableStateOf(false)

    /** Some app uses its front camera. */
    var camera by mutableStateOf(false)
        private set
    private var cameraJob: Job? = null

    /** The user has begun to play with it: nothing more comes by itself. */
    var touched = false
        private set
    private var letters = 0
    private var track = 0
    private val moving = HashMap<String, Job>()

    fun has(kind: DemoKind): Boolean = cards.any { it.key.startsWith(kind.name) }

    /** Sends one of [kind], or takes it away again. Messages come one after the other. */
    fun send(kind: DemoKind, byUser: Boolean = true) {
        touched = touched || byUser
        when (kind) {
            DemoKind.Message -> add(message(letters++))
            DemoKind.Apps -> Senders.indices.drop(1).firstOrNull { n -> cards.none { it.key == "Apps$n" } }?.let { add(other(it)) } ?: remove("Apps")
            else -> if (has(kind)) remove(kind.name) else {
                add(make(kind))
                when (kind) {
                    DemoKind.Download -> run(kind.name) { load() }
                    // It says its one thing and goes, unless nothing is to go by itself
                    DemoKind.Ringer, DemoKind.Volume, DemoKind.Buds, DemoKind.Charging -> run(kind.name) {
                        delay(FLASH_MS)
                        remove(kind.name)
                    }
                    else -> Unit
                }
            }
        }
    }

    fun clear() {
        touched = true
        moving.values.forEach { it.cancel() }
        moving.clear()
        cards = emptyList()
        tell()
    }

    /** Another choice of what is shown, or Do Not Disturb. */
    fun tell() = brain.show(IslandFilter.visible(cards, settings, null, false))

    private fun add(card: IslandNotification) {
        cards = cards.filterNot { it.key == card.key } + card
        tell()
        if (!calm && IslandFilter.opens(card, settings, still)) brain.open(card.key)
    }

    private fun remove(prefix: String) {
        for (key in moving.keys.filter { it.startsWith(prefix) }) moving.remove(key)?.cancel()
        cards = cards.filterNot { it.key.startsWith(prefix) }
        tell()
    }

    private fun change(key: String, how: (IslandNotification) -> IslandNotification) {
        cards = cards.map { if (it.key == key) how(it) else it }
        tell()
    }

    private fun run(key: String, block: suspend () -> Unit) {
        moving.remove(key)?.cancel()
        moving[key] = scope.launch { block() }
    }

    /** The app of a card was opened: a message is read then, all else goes on and comes back with the home screen. */
    fun opened(card: IslandNotification) {
        brain.leave(card.key)
        if (card.mode == IslandMode.Notification) scope.launch {
            delay(READ_MS)
            remove(card.key)
        }
    }

    // ---- the shelf, with a few things already on it

    val shelf: ShelfHost = object : ShelfHost {
        override val items = MutableStateFlow(emptyList<ShelfItem>())
        override val thumbs = MutableStateFlow(emptyMap<String, Bitmap>())
        override val coming = MutableStateFlow(0)
        override val refused = MutableStateFlow(false)
        override fun copy(item: ShelfItem) = Unit
        override fun open(item: ShelfItem) = Unit
        override fun share(items: List<ShelfItem>) = Unit
        override fun dragOut(view: View, items: List<ShelfItem>) = false
        override fun remove(items: List<ShelfItem>) {
            this.items.value -= items.toSet()
            val key = DemoKind.Shelf.name
            if (this.items.value.isEmpty()) remove(key) else change(key) { it.copy(progress = this.items.value.size) }
        }
    }

    private fun fillShelf() {
        (shelf.thumbs as MutableStateFlow).value = mapOf("a" to DemoArt.cover(0xFFFFB25E.toInt(), 0xFFE0507A.toInt()), "b" to DemoArt.cover(0xFF4FC3F7.toInt(), 0xFF3949AB.toInt()))
        (shelf.items as MutableStateFlow).value = listOf(
            ShelfItem("a", ShelfKind.Picture, "sunset.jpg", "image/jpeg", file = "a"),
            ShelfItem("b", ShelfKind.Video, "sea.mp4", "video/mp4", file = "b", lengthMs = 42_000L),
            say("Hẹn 7 giờ tối ở quán cũ nhé", "See you at 7 at the usual place").let { ShelfItem("c", ShelfKind.Text, it, "text/plain", it) },
            ShelfItem("d", ShelfKind.File, say("Bao gia.pdf", "Offer.pdf"), "application/pdf", file = "d")
        )
    }

    // ---- the lock screen and the camera

    private var scan = UnlockScan.State()

    fun unlock(kind: UnlockScan.Kind) {
        val finger = kind == UnlockScan.Kind.Finger
        scan = UnlockScan.State(
            scan.session + 1, true, kind, if (finger) UnlockScan.Verdict.Match else UnlockScan.Verdict.None, SystemClock.elapsedRealtime()
        )
        brain.unlock(scan)
        val session = scan.session
        if (!finger) scope.launch {
            delay(FACE_MS)
            if (scan.session == session && scan.active) {
                scan = scan.copy(verdict = UnlockScan.Verdict.Match)
                brain.unlock(scan)
            }
        }
    }

    fun unlockDone(session: Int) {
        if (scan.session != session) return
        scan = scan.copy(active = false)
        brain.unlock(scan)
    }

    fun openCamera() {
        cameraJob?.cancel()
        cameraJob = scope.launch {
            camera = false
            delay(60L)
            camera = true
            delay(CAMERA_MS)
            camera = false
        }
    }

    // ---- what its buttons do

    val actions: CardActions = object : CardActions(app, repository) {
        override fun press(card: IslandNotification, action: IslandNotificationAction): Boolean {
            val now = System.currentTimeMillis()
            val pause = action.title == PAUSE
            when (card.mode) {
                IslandMode.IncomingCall -> if (VoipCallDetector.classifyCallAction(action.title) == CallActionRole.Answer) {
                    change(card.key) { it.copy(timeMillis = now, text = "", actionIntents = buttons("Hang up")) }
                } else {
                    change(card.key) { it.copy(mode = IslandMode.CallEnded, callEnd = CallEnd(CallEndReason.ByUser, now - it.timeMillis)) }
                    run(card.key) {
                        delay(READ_MS * 4)
                        remove(card.key)
                    }
                }
                IslandMode.Timer -> when {
                    pause -> change(card.key) {
                        it.copy(recordingPaused = true, recordingFrozenMs = it.timeMillis - now, actionIntents = buttons(RESUME, STOP))
                    }
                    action.title == RESUME -> change(card.key) {
                        it.copy(
                            recordingPaused = false, recordingFrozenMs = null, timeMillis = now + (it.recordingFrozenMs ?: 0L),
                            actionIntents = buttons(PAUSE, STOP)
                        )
                    }
                    else -> remove(card.key)
                }
                IslandMode.Stopwatch, IslandMode.AudioRecording, IslandMode.ScreenRecording -> when {
                    pause -> change(card.key) {
                        it.copy(recordingPaused = true, recordingFrozenMs = now - it.timeMillis, actionIntents = buttons(RESUME, STOP))
                    }
                    action.title == RESUME -> change(card.key) {
                        it.copy(
                            recordingPaused = false, recordingFrozenMs = null, timeMillis = now - (it.recordingFrozenMs ?: 0L),
                            actionIntents = buttons(PAUSE, STOP)
                        )
                    }
                    else -> remove(card.key)
                }
                else -> scope.launch {
                    delay(READ_MS)
                    remove(card.key)
                }
            }
            return true
        }

        override fun playPause(card: IslandNotification) = change(card.key) {
            it.copy(
                mediaPositionMs = heard(it), mediaPositionAt = SystemClock.elapsedRealtime(), mediaIsPlaying = !it.mediaIsPlaying,
                lastPostedMs = System.currentTimeMillis()
            )
        }

        override fun next(card: IslandNotification) = turn(1)
        override fun previous(card: IslandNotification) = turn(-1)
        override fun seek(card: IslandNotification, ms: Long) =
            change(card.key) { it.copy(mediaPositionMs = ms, mediaPositionAt = SystemClock.elapsedRealtime(), lastPostedMs = System.currentTimeMillis()) }

        override fun reply(card: IslandNotification, action: IslandNotificationAction, text: String): Boolean {
            scope.launch {
                delay(READ_MS)
                remove(card.key)
            }
            return true
        }

        override fun copy(code: String) = Unit
    }

    private fun heard(card: IslandNotification): Long =
        (card.mediaPositionMs ?: 0L) + if (card.mediaIsPlaying) System.currentTimeMillis() - card.lastPostedMs else 0L

    private fun turn(way: Int) {
        track = (track + way).mod(Songs.size)
        val playing = cards.firstOrNull { it.mode == IslandMode.Music }?.mediaIsPlaying ?: true
        change(DemoKind.Music.name) { song().copy(mediaIsPlaying = playing) }
    }

    private suspend fun load() {
        val key = DemoKind.Download.name
        var done = 8
        while (done < 100) {
            delay(420L)
            done = (done + 3).coerceAtMost(100)
            change(key) { it.copy(progress = done, text = "$done%") }
        }
        change(key) { it.copy(transferState = TransferState.COMPLETE, transferDetail = say("Đã tải xong", "Finished")) }
        delay(FLASH_MS)
        remove(key)
    }

    // ---- the events themselves

    private fun buttons(vararg titles: String) = titles.map { IslandNotificationAction(it, intent) }

    private fun card(key: String, mode: IslandMode, title: String, text: String, app: String = key, at: Long = System.currentTimeMillis()) =
        IslandNotification(key = key, packageName = "demo.$app", appName = title, title = title, text = text, mode = mode, timeMillis = at)

    private val answers
        get() = listOf(IslandNotificationAction(say("Trả lời", "Reply"), intent, remoteInputKey = "reply", hasRemoteInput = true)) +
            buttons(say("Đánh dấu đã đọc", "Mark as read"))

    /** All of them from one app: the second one in a row opens a short card. */
    private fun message(n: Int): IslandNotification {
        val sender = Senders[0]
        val text = sender.texts[n % sender.texts.size]
        return card("Message", IslandMode.Notification, sender.name, text).copy(
            bigText = text, icon = DemoArt.app(sender.color, sender.letter), largeIcon = DemoArt.person(sender.name, sender.color), actionIntents = answers
        )
    }

    private fun other(n: Int): IslandNotification {
        val sender = Senders[n]
        return card("Apps$n", IslandMode.Notification, sender.name, sender.texts[0]).copy(
            bigText = sender.texts[0], icon = DemoArt.app(sender.color, sender.letter),
            largeIcon = DemoArt.person(sender.name, sender.color).takeIf { sender.person }, actionIntents = if (sender.person) answers else emptyList()
        )
    }

    private fun song(): IslandNotification {
        val song = Songs[track]
        return card(DemoKind.Music.name, IslandMode.Music, song.title, song.by).copy(
            icon = DemoArt.app(0xFFE8486A.toInt(), "\u266B"), largeIcon = DemoArt.cover(song.from, song.to), mediaIsPlaying = true,
            mediaDurationMs = song.length, mediaPositionMs = song.length / 3, mediaPositionAt = SystemClock.elapsedRealtime(), lastPostedMs = System.currentTimeMillis()
        )
    }

    private fun make(kind: DemoKind): IslandNotification {
        val now = System.currentTimeMillis()
        val key = kind.name
        return when (kind) {
            DemoKind.Music -> song()
            DemoKind.Call -> card(key, IslandMode.IncomingCall, say("Minh Anh", "Anna"), say("Cuộc gọi đến", "Incoming call")).copy(
                largeIcon = DemoArt.person("Anna", 0xFF7C66DC.toInt()), actionIntents = buttons("Decline", "Answer")
            )
            DemoKind.Timer -> card(key, IslandMode.Timer, say("Hẹn giờ", "Timer"), "05:00", at = now + 300_000L)
                .copy(timerTotalMs = 300_000L, actionIntents = buttons(PAUSE, STOP))
            DemoKind.Stopwatch -> card(key, IslandMode.Stopwatch, say("Bấm giờ", "Stopwatch"), "", at = now - 45_000L).copy(actionIntents = buttons(PAUSE, STOP))
            DemoKind.Voice -> card(key, IslandMode.AudioRecording, say("Ghi âm", "Recording"), "", at = now - 8_000L).copy(actionIntents = buttons(PAUSE, STOP))
            DemoKind.Screen -> card(key, IslandMode.ScreenRecording, say("Quay màn hình", "Screen recorder"), "", at = now - 12_000L)
                .copy(actionIntents = buttons(PAUSE, STOP))
            DemoKind.Route -> card(key, IslandMode.Navigation, say("Rẽ trái vào Lê Lợi", "Turn left onto Main St"), say("250 m • 12 phút • 4,2 km", "250 m • 12 min • 4.2 km"))
            DemoKind.Delivery -> card(key, IslandMode.LiveActivity, say("Đơn hàng sắp tới", "Order arriving"), say("Tài xế còn 5 phút nữa", "Courier is 5 min away"))
                .copy(progress = 60, progressMax = 100)
            DemoKind.Download -> card(key, IslandMode.DownloadUpload, say("phim-ngan.mp4", "short-film.mp4"), "8%").copy(
                progress = 8, progressMax = 100, transferKind = TransferKind.DOWNLOAD, transferDetail = say("4,2 MB/giây", "4.2 MB/s")
            )
            DemoKind.Charging -> card(key, IslandMode.Battery, say("Đang sạc", "Charging"), "${battery()}%").copy(category = "battery_plugged_in")
            DemoKind.Ringer -> DeviceStates.ringer(DeviceStates.RINGER_MODE_SILENT).let { state ->
                card(key, IslandMode.Bluetooth, state?.title.orEmpty(), state?.text.orEmpty()).copy(category = state?.category)
            }
            DemoKind.Volume -> card(key, IslandMode.Volume, VolumeStream.Music.pulseTitle, "67%").copy(
                category = VolumeStates.encodeCategory(VolumeStream.Music, VolumeDirection.Up, previousPercent = 53, muted = false), progress = 10, progressMax = 15
            )
            DemoKind.Buds -> card(key, IslandMode.Bluetooth, say("Tai nghe", "Earbuds"), say("Đã kết nối • 82%", "Connected • 82%")).copy(progress = 82, progressMax = 100)
            DemoKind.Shelf -> ShelfCard.of(4, 0).copy(key = key).also { fillShelf() }
            DemoKind.Torch -> card(key, IslandMode.Flashlight, say("Đèn pin", "Flashlight"), say("Đang bật", "On")).copy(actionIntents = buttons(say("Tắt", "Turn off")))
            DemoKind.Message, DemoKind.Apps -> message(0)
        }
    }

    /** Of the phone the app runs on. */
    fun battery(): Int =
        quietly { app.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }?.takeIf { it in 1..100 } ?: 82

    private class Sender(val name: String, val letter: String, val color: Int, val person: Boolean, val texts: List<String>)
    private class Song(val title: String, val by: String, val from: Int, val to: Int, val length: Long)

    private val Senders = listOf(
        Sender(
            say("Minh Anh", "Anna"), "T", 0xFF3E8BFF.toInt(), true, listOf(
                say("Tối nay 7 giờ đi ăn nhé? Mình đặt bàn rồi", "Dinner at seven? I have booked a table"),
                say("À nhớ mang theo cuốn sách nha", "And please bring the book"), say("Mình tới rồi", "I am here"), say("Bạn đang ở đâu đó?", "Where are you?")
            )
        ),
        Sender(say("Nhóm lớp", "Study group"), "Z", 0xFF24B36B.toInt(), true, listOf(say("Lan: Mai nhớ nộp bài trước 9 giờ nhé mọi người", "Lena: Hand in your work before nine tomorrow"))),
        Sender(say("Mã xác nhận", "Security code"), "S", 0xFFF59A1B.toInt(), false, listOf(say("Mã xác nhận của bạn là 482913", "Your verification code is 482913"))),
        Sender(say("Hộp thư", "Mail"), "@", 0xFFE5484D.toInt(), false, listOf(say("Hoá đơn tháng 12 của bạn đã sẵn sàng để xem", "Your invoice for December is ready"))),
        Sender(say("Lịch", "Calendar"), "31", 0xFF0FA3B1.toInt(), false, listOf(say("Họp nhóm lúc 15:00, phòng 2", "Team meeting at 3 pm, room 2")))
    )

    private val Songs = listOf(
        Song(say("Đêm hè", "Summer night"), say("Bản nhạc thử", "Sample song"), 0xFF3A1C71.toInt(), 0xFFFFAF7B.toInt(), 243_000L),
        Song(say("Phố mưa", "Rainy street"), say("Bản nhạc thử", "Sample song"), 0xFF134E5E.toInt(), 0xFF71B280.toInt(), 201_000L),
        Song(say("Sóng xa", "Far waves"), say("Bản nhạc thử", "Sample song"), 0xFF1F4FD8.toInt(), 0xFF7FE3F0.toInt(), 188_000L)
    )

    private companion object {
        val PAUSE get() = say("Tạm dừng", "Pause")
        val RESUME get() = say("Tiếp tục", "Resume")
        val STOP get() = say("Dừng", "Stop")
        const val FLASH_MS = 6_000L
        const val READ_MS = 450L
        const val FACE_MS = 900L
        const val CAMERA_MS = 3_400L
    }
}

/** Pictures for the samples, painted here so that nobody's logo is needed. */
private object DemoArt {
    private const val SIZE = 192

    private fun paint(draw: (Canvas, Paint) -> Unit): Bitmap =
        Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), Paint(Paint.ANTI_ALIAS_FLAG)) }

    private fun sweep(from: Int, to: Int) = LinearGradient(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), from, to, Shader.TileMode.CLAMP)

    private fun lighter(color: Int): Int {
        fun up(shift: Int) = ((color shr shift and 0xFF) + 70).coerceAtMost(255) shl shift
        return 0xFF shl 24 or up(16) or up(8) or up(0)
    }

    private fun Canvas.write(text: String, paint: Paint, size: Float) {
        paint.shader = null
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = size
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        drawText(text, SIZE / 2f, SIZE / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    fun app(color: Int, letter: String): Bitmap = paint { canvas, paint ->
        paint.shader = sweep(lighter(color), color)
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
        canvas.write(letter, paint, if (letter.length > 1) 92f else 118f)
    }

    fun person(name: String, color: Int): Bitmap = paint { canvas, paint ->
        paint.shader = sweep(color, lighter(color))
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
        canvas.write(name.take(1), paint, 96f)
    }

    fun cover(from: Int, to: Int): Bitmap = paint { canvas, paint ->
        paint.shader = sweep(from, to)
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
        paint.shader = null
        paint.color = 0x55FFFFFF
        canvas.drawCircle(SIZE * 0.70f, SIZE * 0.32f, SIZE * 0.17f, paint)
        paint.color = 0x33000000
        for (i in 0..2) canvas.drawCircle(SIZE * (0.12f + 0.38f * i), SIZE * (1.08f - 0.05f * i), SIZE * 0.36f, paint)
    }
}
