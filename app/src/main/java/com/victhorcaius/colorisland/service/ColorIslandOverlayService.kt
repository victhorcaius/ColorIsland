/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Rewritten for ColorIsland.
 */

package com.victhorcaius.colorisland.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.view.KeyEvent
import android.view.Surface
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.victhorcaius.colorisland.data.ColorIslandCommand
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.island.BrainRules
import com.victhorcaius.colorisland.island.CardActions
import com.victhorcaius.colorisland.island.Extent
import com.victhorcaius.colorisland.island.Eye
import com.victhorcaius.colorisland.island.HoleFinder
import com.victhorcaius.colorisland.island.IslandBrain
import com.victhorcaius.colorisland.island.IslandFilter
import com.victhorcaius.colorisland.island.IslandFrame
import com.victhorcaius.colorisland.island.IslandLook
import com.victhorcaius.colorisland.island.IslandView
import com.victhorcaius.colorisland.island.IslandWorld
import com.victhorcaius.colorisland.island.Rehearsal
import com.victhorcaius.colorisland.island.Scene
import com.victhorcaius.colorisland.island.ShelfCard
import com.victhorcaius.colorisland.island.Stage
import com.victhorcaius.colorisland.island.stripReach
import com.victhorcaius.colorisland.island.touchArea
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.IslandCover
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.shelf.DragLook
import com.victhorcaius.colorisland.shelf.DropSpot
import com.victhorcaius.colorisland.shelf.LocalDrag
import com.victhorcaius.colorisland.shelf.LocalShelf
import com.victhorcaius.colorisland.shelf.PhoneShelf
import com.victhorcaius.colorisland.shelf.Shelf
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.AppScreen
import com.victhorcaius.colorisland.util.Boost
import com.victhorcaius.colorisland.util.DoNotDisturbState
import com.victhorcaius.colorisland.util.FrontApp
import com.victhorcaius.colorisland.util.FullscreenDetector
import com.victhorcaius.colorisland.util.HapticKind
import com.victhorcaius.colorisland.util.HapticStrength
import com.victhorcaius.colorisland.util.IslandHaptics
import com.victhorcaius.colorisland.util.ModuleLink
import com.victhorcaius.colorisland.util.RootAccess
import com.victhorcaius.colorisland.util.RootShell
import com.victhorcaius.colorisland.util.ShadeDetector
import com.victhorcaius.colorisland.util.SideThread
import com.victhorcaius.colorisland.util.SilentActionGuard
import com.victhorcaius.colorisland.util.Smoothness
import com.victhorcaius.colorisland.util.SystemAnimScale
import com.victhorcaius.colorisland.util.TorchWatch
import com.victhorcaius.colorisland.util.UnlockScan
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.runCatchingLogged
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import dagger.hilt.android.AndroidEntryPoint
import java.io.FileDescriptor
import java.io.PrintWriter
import javax.inject.Inject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Keeps the island on the screen. It watches the phone (screen, lock, shade, the app in front) and hands what it sees to
 * [IslandBrain]; what comes out of there is drawn by [IslandView] in an [IslandWindow].
 */
@AndroidEntryPoint
class ColorIslandOverlayService : AccessibilityService() {
    @Inject lateinit var repository: ColorIslandSettingsRepository
    @Inject lateinit var notificationRepository: INotificationRepository

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, error -> AppLogRecorder.e(TAG, "unhandled overlay failure", error) }
    )
    private val handler = Handler(Looper.getMainLooper())
    private val owners = OverlayViewTreeOwners()
    @Volatile private var destroyed = false
    private var ready = false

    private lateinit var settings: StateFlow<ColorIslandSettings>
    private lateinit var brain: IslandBrain
    private lateinit var window: IslandWindow
    private lateinit var music: MusicFeed
    private val screen by lazy { ScreenWatch(this, handler, ::lookAtScreen) }

    // ---- what the phone is doing

    /** Not on the always-on display, nor on the dark screen that waits for a finger. */
    private val awake = MutableStateFlow(true)
    private val locked = MutableStateFlow(false)
    private val turned = MutableStateFlow(false)
    private val fullscreen = MutableStateFlow(false)
    private val shadeOpen = MutableStateFlow(false)
    private val front = MutableStateFlow<String?>(null)
    private val typing = MutableStateFlow(false)
    private val origin = MutableStateFlow(0 to 0)

    /** The status bar according to the window list. */
    private val listedBar = MutableStateFlow(BarWatch.Listed.Unknown)

    /** The status bar according to the island's own window, null until it has heard of it. */
    private val seenBar = MutableStateFlow<Boolean?>(null)

    /** The user is at it: a card is open or a finger is on the island. */
    private val engaged = MutableStateFlow(false)
    private var finger = false

    /** Some app uses the front camera. */
    private val camera = MutableStateFlow(false)

    /** Do Not Disturb is on. */
    private val quiet = MutableStateFlow(false)

    /** Switched on, and not sent away by Do Not Disturb. */
    private fun wanted(s: ColorIslandSettings, still: Boolean) = s.enabled && !(still && s.dnd == DndChoice.Off)

    /** Counts up when the screen itself changed: another resolution, another density. */
    private val screenChange = MutableStateFlow(0)
    private lateinit var frame: StateFlow<IslandFrame>

    override fun onCreate() {
        super.onCreate()
        destroyed = false
        SystemAnimScale.start(this)
        runCatchingLogged(TAG, "Old channel not removed") {
            // Up to 1.1 a notification said that the island runs. The system keeps the service without one.
            getSystemService(NotificationManager::class.java).deleteNotificationChannel("color_island_overlay")
        }
        runCatchingLogged(TAG, "Overlay could not start") {
            owners.resume()
            HoleFinder.restore(this)
            settings = repository.settings.stateIn(scope, SharingStarted.Eagerly, ColorIslandSettings.Default)
            brain = IslandBrain(scope)
            music = MusicFeed(this, notificationRepository) { settings.value }
            frame = combine(settings, HoleFinder.place, origin, turned, screenChange) { s, place, at, _, _ -> frameFor(s, place, at) }
                .distinctUntilChanged()
                .stateIn(scope, SharingStarted.Eagerly, frameFor(ColorIslandSettings.Default, HoleFinder.place.value, 0 to 0))
            window = IslandWindow(
                this, owners,
                onOutside = { if (!typing.value) brain.close() },
                onBack = { setTyping(false) },
                onOrigin = { x, y -> origin.value = x to y },
                // Not believed before it has said once that there is one: a phone that never tells must not lose the island
                onBar = { if (it || seenBar.value != null) seenBar.value = it },
                onView = { spot.attach(it) }
            )
            awake.value = screen.inUse()
            quiet.value = DoNotDisturbState.isOn()
            locked.value = keyguardUp()
            turned.value = landscape(resources.configuration)
            listenToPhone()
            startMonitors()
            startBrain()
            startWindow()
            ready = true
        }
    }

    private fun frameFor(s: ColorIslandSettings, place: String?, at: Pair<Int, Int>): IslandFrame {
        val metrics = resources.displayMetrics
        val found = HoleFinder.find(this, place)
        val screen = screenSize()
        val upright = minOf(screen.width(), screen.height()).toFloat()
        if (turned.value) {
            val f = IslandFrame.sideways(screen.width().toFloat(), metrics.density, statusBarHeight(), s.islandWidth, s.islandHeight, upright)
            return f.copy(hole = f.hole.copy(centreX = f.hole.centreX - at.first, centreY = f.hole.centreY - at.second))
        }
        val hole = found.hole.copy(centreX = found.hole.centreX - at.first, centreY = found.hole.centreY - at.second)
        return IslandFrame.of(upright, metrics.density, hole, s.islandX, s.islandY, s.islandWidth, s.islandHeight, statusBarHeight() - at.second)
    }

    /** The whole screen as it is held now, px. */
    private fun screenSize(): Rect {
        val all = quietly { getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds }
        val metrics = resources.displayMetrics
        return all?.takeIf { !it.isEmpty } ?: Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    /** The lens on the screen as it is held now. */
    private fun eye(f: IslandFrame): Eye {
        if (f.lens) return Eye(f.centreX, f.centreY, f.hole.size)
        val hole = HoleFinder.find(this, HoleFinder.place.value).hole
        val screen = screenSize()
        val (x, y) = origin.value
        val at = when (display?.rotation) {
            Surface.ROTATION_90 -> hole.centreY to screen.height() - hole.centreX
            Surface.ROTATION_270 -> screen.width() - hole.centreY to hole.centreX
            else -> hole.centreX to hole.centreY
        }
        return Eye(at.first - x, at.second - y, hole.size)
    }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun statusBarHeight(): Float {
        // As high as it is on the screen as it is held now, whether or not it is there at the moment
        val now = quietly {
            getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
        } ?: 0
        if (now > 0) return now.toFloat()
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id).toFloat() else 0f
    }

    // ---- events in, scenes out

    private fun startBrain() {
        // It is there while something is on it, on its way to it or may be dragged to it
        val shelf = combine(settings.map { it.shelf }, combine(Shelf.items, Shelf.coming, Shelf.news, Shelf.refused, dragged) { items, coming, news, no, drag ->
            ShelfCard.of(items.size, news).takeIf { drag || no || coming > 0 || items.isNotEmpty() }
        }) { on, card -> card.takeIf { on } }.distinctUntilChanged()
        val all = combine(notificationRepository.notifications, shelf) { cards, tray -> if (tray == null) cards else cards + tray }
        collect("Events", combine(all, settings, front, locked, quiet) { cards, s, app, lock, still ->
            if (wanted(s, still)) IslandFilter.visible(cards, s, app, lock) else emptyList()
        }.distinctUntilChanged()) { brain.show(it) }

        collect("Arrivals", notificationRepository.autoExpandEvent) { key ->
            val card = notificationRepository.notifications.value.firstOrNull { it.key == key }
            if (card != null && IslandFilter.opens(card, settings.value, quiet.value)) brain.open(key)
            notificationRepository.settleAutoExpand(key)
        }

        // Shared to it from an app: it shows what has come
        collect("Shelf", Shelf.news.drop(1)) {
            if (!dragged.value) handler.postDelayed({ if (!destroyed) brain.open(ShelfCard.KEY) }, SHELF_MS)
        }

        collect("Rules", combine(settings, turned, quiet) { s, _, _ -> s }) { s ->
            brain.rules = BrainRules(!s.idleTimeoutNever, s.idleTimeoutMs.toLong(), dot = turned.value, bubbles = s.bubbles, middle = s.middle, always = s.alwaysThere)
            UnlockScan.enabled = wanted(s, quiet.value) && s.isEventEnabled(IslandEvent.FACE_UNLOCK.id)
            AppLogRecorder.applySetting(applicationContext, s.recordLogs)
        }

        // On its side the island goes with the status bar: it is there when the bar is, or while somebody is using it
        val listed = combine(listedBar, seenBar) { listed, seen -> if (seen == null) listed else if (seen) BarWatch.Listed.There else BarWatch.Listed.Gone }
        val noBar = combine(turned, ModuleLink.bar, listed, engaged) { side, told, list, used -> side && !BarWatch.shown(told, list) && !used }
        // Whoever is told does not have to look: the module first, then the island's own window, the list of windows last
        val noBarUpright = combine(ModuleLink.bar, seenBar, fullscreen, turned) { told, seen, listed, side ->
            !side && if (told != null) !told else if (seen != null) !seen else listed
        }
        val outOfTheWay = combine(shadeOpen, noBar, noBarUpright, locked, settings) { shade, side, full, lock, s ->
            shade || side || (full && s.hideInFullscreen && !lock) || (lock && !s.showOnLockScreen)
        }.combine(glowing) { out, eye -> out || eye }.combine(AppScreen.open) { out, own -> out || own }.distinctUntilChanged()
        collect("Cover", combine(outOfTheWay, combine(settings, quiet, ::wanted).distinctUntilChanged(), awake) { out, on, lit -> Triple(out, on, lit) }) { (out, on, lit) ->
            brain.cover(out || !lit)
            if (out || !lit) setTyping(false)
            // While the island is out of the way ColorOS pops notifications up itself again
            ModuleLink.setIslandOnScreen(visible = on && !out, live = on && !out)
        }
        // What was open on one side of the turn is not dragged over to the other
        collect("Turn", turned.drop(1)) {
            setTyping(false)
            brain.close()
        }
        collect("Bar", combine(turned, awake, ModuleLink.bar, seenBar) { side, lit, told, seen -> side && lit && told != false && seen == null }.distinctUntilChanged()) {
            barWatch.watch(it)
        }
        // Only where neither the module nor the island's own window tells of the bar
        collect(
            "Fullscreen",
            combine(combine(settings, combine(ModuleLink.bar, seenBar) { told, seen -> told == null && seen == null }) { s, untold -> untold && s.enabled && s.hideInFullscreen }, turned, locked, shadeOpen, awake) { on, side, lock, shade, lit ->
                on && !side && !lock && !shade && lit
            }.distinctUntilChanged()
        ) { detector.watch(it) }
        collect("Hold", combine(turned, engaged) { side, used -> side && used }.distinctUntilChanged()) { ModuleLink.holdBar(it) }

        // The module tells it the moment it changes; without it the list of windows is looked at, see lookAround
        collect("Front", combine(ModuleLink.quiet, ModuleLink.front, locked) { on, app, lock -> if (on) (if (lock) "" else app.orEmpty()) else null }.distinctUntilChanged()) { app ->
            if (app == null) return@collect lookSoon()
            front.value = app.takeIf { it.isNotEmpty() && it != packageName }
            if (app.isNotEmpty()) cameToFront(app)
        }

        collect("Unlock", combine(UnlockScan.state, awake) { state, lit -> state to lit }) { (state, lit) ->
            when {
                // It has to wait until there is a screen to play on, and what went wrong before that is of no interest
                !lit -> if (state.active && state.verdict != UnlockScan.Verdict.Match && state.verdict != UnlockScan.Verdict.None) {
                    UnlockScan.finish(state.session)
                } else brain.unlock(UnlockScan.State())
                state.active && (turned.value || UnlockScan.stale(state)) -> UnlockScan.finish(state.session)
                else -> brain.unlock(state)
            }
        }
    }

    /**
     * The app has just been translated for this phone, but a running process keeps the slow code. It ends itself once the screen
     * is off, when nobody sees the island go and come back ([OverlayCare]).
     */
    private var stale = false
    private val renew = Runnable {
        if (!stale || awake.value && !nothingThere() || AppScreen.open.value) return@Runnable
        if (!ModuleLink.status.value.server && !RootAccess.hasPermission()) return@Runnable
        AppLogRecorder.i(TAG, "starting again with translated code")
        Process.killProcess(Process.myPid())
    }

    private fun renewSoon() {
        handler.removeCallbacks(renew)
        if (!stale) return
        if (!awake.value) handler.postDelayed(renew, RENEW_MS) else if (nothingThere()) handler.postDelayed(renew, RENEW_AWAKE_MS)
    }

    /** The island is not to be seen and does not wait behind the lens either. */
    private fun nothingThere() = brain.scene.value.let { it.stage == Stage.Hidden && !it.waiting } && !finger && !glowing.value

    /** The front camera is in use. Not for the look for a face at the lock screen, which is over once the phone is open. */
    private val glowing = MutableStateFlow(false)
    private var farLight = false
    private val glow = Runnable { glowing.value = camera.value && !locked.value && awake.value && wanted(settings.value, quiet.value) }

    private fun cameraChanged() {
        handler.removeCallbacks(glow)
        if (camera.value && !locked.value && awake.value) handler.postDelayed(glow, CAMERA_MS) else glow.run()
    }

    // ---- the window

    private fun startWindow() {
        collect("Sizes", frame) { f ->
            // The whole screen: several long messages below each other need it, and what the island does not cover takes no touch
            window.tallHeight = screenSize().height()
            touchFor(brain.scene.value, null)
        }
        // Room for the words of a song, and only while there is one
        collect("Room", combine(frame, settings, brain.scene.map { it.song != null }.distinctUntilChanged()) { f, s, song ->
            f.capsuleY + f.capsuleHeight / 2f + max(28f * f.density, if (song && s.showMusicLyrics && s.lyricStrip) f.stripReach(s.lyricStripTwo) else 0f)
        }.distinctUntilChanged()) { window.smallHeight = ceil(it).toInt() }
        collect("Scenes", brain.scene) { scene ->
            if (scene.stage == Stage.Card || scene.stage == Stage.Unlock) window.tall(true)
            val what = scene.stage to scene.card?.key
            if (what != shownLast) {
                shownLast = what
                // It is about to move: the screen gets ready while the first frame is still being made
                window.moving(true)
                hurry()
            }
            renewSoon()
            if (scene.stage != Stage.Card) setTyping(false)
            engaged.value = finger || scene.stage == Stage.Card
            if (scene.stage == Stage.Hidden || scene.stage == Stage.Dot || scene.stage == Stage.Unlock) touchFor(scene, null)
        }
        collect("Gaps", settings.map { it.clockGap to it.batteryGap }.distinctUntilChanged()) { tellCover(covers) }
        collect("Camera", combine(camera, locked, awake) { _, _, _ -> }) { cameraChanged() }
        collect("Glow", combine(glowing, turned) { on, side -> on && side }.distinctUntilChanged()) { far ->
            if (!far) return@collect
            // The lens is at the side of the screen then, far below the island
            farLight = true
            window.tall(true)
            delay(GLOW_MS)
            farLight = false
            small.run()
        }
        val enabled = settings.map { it.enabled }.distinctUntilChanged()
        collect("Session", enabled) { on ->
            if (on) {
                music.start()
                ListenerCare.look(this)
                notificationRepository.sendCommand(ColorIslandCommand.SyncShade)
                HoleFinder.ask(this)
            } else music.stop()
        }
        collect("Translate", RootShell.report.map { it.state == RootShell.State.Ready }.distinctUntilChanged()) { root ->
            if (!root) return@collect
            delay(TRANSLATE_MS)
            if (Smoothness.translate(this)) {
                stale = true
                renewSoon()
            }
        }
        // Taken away altogether while the phone sleeps: a window without frames would leave its last picture on the screen
        collect("Window", combine(combine(settings, quiet, ::wanted), awake) { on, lit -> on && lit }.distinctUntilChanged()) { on ->
            handler.removeCallbacks(putUp)
            windowDue = on
            if (on) {
                putUp.run()
                handler.postDelayed(threads, THREADS_MS)
                handler.postDelayed(rehearse, REHEARSE_MS)
            } else {
                handler.removeCallbacks(rehearse)
                rehearsing.value = false
                boost.stop()
                spot.forget()
                window.hide()
                tellCover(null)
            }
        }
    }

    private val boost by lazy { Boost(this) }
    private val threads = Runnable {
        Smoothness.raiseThreads()
        boost.prepare(window.fullRate)
    }

    /** All cards are being drawn once without anybody seeing it, see [Rehearsal]. Once for each process is enough. */
    private val rehearsing = MutableStateFlow(false)
    private var rehearsed = false
    private val rehearse = object : Runnable {
        override fun run() {
            if (rehearsed || !window.shown) return
            // Not while there is something to be seen moving
            if (sailing || finger || brain.scene.value.stage == Stage.Card || brain.scene.value.stage == Stage.Unlock) {
                handler.postDelayed(this, REHEARSE_MS)
                return
            }
            rehearsed = true
            handler.removeCallbacks(small)
            window.tall(true)
            rehearsing.value = true
        }
    }

    /** The shape is on its way. */
    private var sailing = false
    private var shownLast: Pair<Stage, String?>? = null

    /** All frames there are, and a fast processor, but only while something moves or a finger is there. */
    private fun hurry() {
        window.moving(sailing || finger)
        if (sailing || finger) {
            Smoothness.raiseThreads()
            boost.start()
        } else boost.stop()
    }

    // ---- the shelf

    private val dragLook = DragLook()
    private val shelfHost by lazy { PhoneShelf(this) }

    /** Something that may leave its app is being dragged across the screen. */
    private val dragged = MutableStateFlow(false)

    private val spot = DropSpot(dragLook, object : DropSpot.Side {
        override fun wanted() = ready && !destroyed && settings.value.enabled && settings.value.shelf && !locked.value

        override fun begins() {
            handler.removeCallbacks(small)
            window.tall(true)
            dragged.value = true
            brain.offer(ShelfCard.KEY)
            world.buzz(HapticKind.Swipe)
        }

        override fun inside(on: Boolean) {
            if (on) world.buzz(HapticKind.Expand)
            sailing = on
            hurry()
            sailing = false
        }

        override fun ends(dropped: Boolean) {
            if (dropped) world.buzz(HapticKind.Lock)
            brain.offer(null, taken = dropped)
            dragged.value = false
            touchFor(brain.scene.value, null)
        }
    })

    /** Larger than the card: whoever drags something does not aim well. */
    private fun dropArea(): Rect {
        val f = frame.value
        val d = f.density
        return Rect((f.cardLeft - 8f * d).toInt(), 0, (f.cardLeft + f.cardWidth + 8f * d).toInt(), (f.cardTop + SHELF_REACH_DP * d).toInt())
    }

    private var windowDue = false

    /** Android takes the window only once it has finished binding the service, which can be a moment after the settings are read. */
    private val putUp = object : Runnable {
        override fun run() {
            if (!windowDue || destroyed || window.shown) return
            window.show { Island() }
            if (!window.shown) handler.postDelayed(this, WINDOW_AGAIN_MS)
        }
    }

    @Composable
    private fun Island() {
        val scene by brain.scene.collectAsState()
        val now by settings.collectAsState()
        val place by frame.collectAsState()
        val on by awake.collectAsState()
        val lock by locked.collectAsState()
        val writes by typing.collectAsState()
        val glows by glowing.collectAsState()
        val rehearses by rehearsing.collectAsState()
        val look = remember(now, writes, on, lock) {
            IslandLook(
                speed = AnimationSpeed.fromId(now.animSpeedPortrait), lyrics = now.showMusicLyrics,
                strip = now.lyricStrip, stripTwo = now.lyricStripTwo,
                bubbles = now.bubbles, spin = now.spinCover, effects = now.effects,
                private = lock && now.lockScreenPrivacy == "AppIconOnly", awake = on, typing = writes
            )
        }
        if (rehearses) Rehearsal(place, look, world, actions) {
            rehearsing.value = false
            handler.postDelayed(small, REST_MS)
        }
        CompositionLocalProvider(LocalShelf provides shelfHost, LocalDrag provides dragLook) { IslandView(
            scene, place, look,
            world, actions,
            onTyping = ::setTyping,
            onGoal = ::touchFor,
            onExtent = ::tellCover,
            onMoving = {
                sailing = it
                hurry()
            },
            eye = if (glows) remember(place) { eye(place) } else null,
            onRest = { stage ->
                handler.removeCallbacks(small)
                if (stage != Stage.Card && stage != Stage.Unlock) handler.postDelayed(small, REST_MS)
            }
        ) }
    }

    private fun touchFor(scene: Scene, goal: Extent?) {
        if (dragged.value) return window.touchable(dropArea())
        val area = touchArea(scene, goal, frame.value) ?: return
        window.touchable(Rect(floor(area.left).toInt(), floor(area.top).toInt(), ceil(area.right).toInt(), ceil(area.bottom).toInt()))
    }

    /** What the island covers of the status bar at the moment, window px. */
    private var covers: Extent? = null

    private fun tellCover(extent: Extent?) {
        covers = extent
        val (x, y) = origin.value
        val dp = frame.value.density
        val s = settings.value
        ModuleLink.setCover(extent?.let { IslandCover(it.left + x - s.clockGap * dp, it.right + x + s.batteryGap * dp, it.top + y) })
    }

    private fun setTyping(on: Boolean) {
        if (typing.value == on) return
        typing.value = on
        brain.typing(on)
        window.typing(on)
    }

    private val actions by lazy { CardActions(this, notificationRepository) }

    private val small = Runnable {
        val stage = brain.scene.value.stage
        if (stage != Stage.Card && stage != Stage.Unlock && !farLight && !rehearsing.value) window.tall(false)
    }

    private val world = object : IslandWorld {
        override fun tap() = brain.tap()
        override fun choose(card: IslandNotification) = brain.choose(card.key)
        override fun turnTo(card: IslandNotification) = brain.turnTo(card.key)
        override fun close() = brain.close()
        override fun hide() = brain.hide()
        override fun swipe(way: Int) = brain.swipe(way)
        override fun hold(on: Boolean) {
            finger = on
            engaged.value = on || brain.scene.value.stage == Stage.Card
            brain.hold(on)
            hurry()
            handler.removeCallbacks(small)
            // Room for a card already while the finger is down, so that the opening need not wait for the window
            if (on) window.tall(true) else handler.postDelayed(small, SMALL_AGAIN_MS)
        }

        override fun engage() = brain.engage()
        override fun keep() = brain.keep()
        override fun openShade() {
            performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        }

        override fun openApp(card: IslandNotification) {
            if (!actions.opensSomething(card)) return
            // The card is on its way before the system even hears of it, and in one movement when nothing of it will stay
            if (IslandFilter.goesWithItsApp(card)) brain.leave(card.key) else brain.close()
            scope.launch(Dispatchers.IO) { actions.openApp(card) }
        }

        override fun chooseOutput(card: IslandNotification) {
            brain.stepAside()
            // The sheet and the island would otherwise both start to move in the same moment
            handler.postDelayed({ scope.launch(Dispatchers.IO) { actions.chooseOutput(card) } }, SHEET_MS)
        }

        override fun buzz(kind: HapticKind) =
            IslandHaptics.play(this@ColorIslandOverlayService, HapticStrength.fromId(settings.value.hapticStrength), kind)

        override fun unlockDone(session: Int) = UnlockScan.finish(session)
    }

    // ---- watching the phone

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            runCatchingLogged(TAG, "Screen state not read") {
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON -> {
                        lookAtScreen()
                        if (awake.value) locked.value = keyguardUp() else screen.lookAgain()
                    }
                    Intent.ACTION_SCREEN_OFF -> lookAtScreen()
                    Intent.ACTION_USER_PRESENT -> locked.value = false
                    NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> quiet.value = DoNotDisturbState.isOn()
                }
            }
        }
    }

    /** Asked beside: Android tells of new windows many times in a row, just when an app opens or the island does. */
    private fun lookAtScreenSoon() = screenSide.ask {
        val on = screen.inUse()
        // What it says may be over by now, so it is only a reason to look
        handler.post { if (on != awake.value) lookAtScreen() }
    }

    private fun lookAtScreen() {
        if (destroyed) return
        val on = screen.inUse()
        if (on == awake.value) return
        if (on) {
            owners.resume()
            locked.value = keyguardUp()
            awake.value = true
        } else {
            awake.value = false
            shade.forget()
            locked.value = true
            owners.pause()
            renewSoon()
        }
    }

    private val barWatch by lazy { BarWatch(this, getSystemService(WindowManager::class.java), handler) { listedBar.value = it } }
    private val cameras by lazy { CameraWatch(this, handler) { camera.value = it } }
    private var systemEvents: SystemEventReceiver? = null
    private var monitors: OverlayEventMonitors? = null
    private var torch: TorchWatch? = null
    private val detector by lazy { FullscreenDetector(this, getSystemService(WindowManager::class.java)) { fullscreen.value = it } }

    private fun listenToPhone() {
        screen.start()
        cameras.start()
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            },
            RECEIVER_NOT_EXPORTED
        )
        val receiver = SystemEventReceiver(
            notificationRepository, settingsProvider = { settings.value },
            isBatteryCardExpanded = { openMode() == IslandMode.Battery }
        )
        systemEvents = receiver
        registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_BATTERY_LOW)
                addAction(Intent.ACTION_BATTERY_OKAY)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            },
            RECEIVER_NOT_EXPORTED
        )
    }

    private fun startMonitors() {
        torch = TorchWatch(this, notificationRepository) { settings.value }.also { it.start() }
        monitors = OverlayEventMonitors(
            context = this, scope = scope, repository = notificationRepository, settings = { settings.value },
            shadeOpen = shadeOpen, awake = awake, isVolumeCardExpanded = { openMode() == IslandMode.Volume }
        ).also { it.start() }
    }

    private fun openMode(): IslandMode? = brain.scene.value.takeIf { it.stage == Stage.Card }?.card?.mode

    private fun keyguardUp(): Boolean = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun landscape(config: Configuration) = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    private val shade by lazy { OverlayShadeTracker(this, { shadeOpen.value = it }) { frontApp.packageOf(it) } }
    private val keyboards = InputMethodPackageCache(this)
    private val frontApp by lazy {
        FrontApp(this) { it == packageName || it == ShadeDetector.SYSTEM_UI || keyboards.isInputMethodPackage(it) }
    }

    private var lastLook = 0L
    private var lookWaiting = false
    private val look = Runnable {
        lookWaiting = false
        lookAround()
    }

    private val shadeSide by lazy { SideThread("shade") }
    private val screenSide by lazy { SideThread("screen") }
    private val frontSide by lazy { SideThread("front-app") }

    /**
     * Looks at the window list again for everything that needs it, and only once for all of them: Android has to go through all
     * its windows each time. Never on this thread, see [SideThread].
     */
    private fun lookAround() {
        if (destroyed || !ready || !awake.value) return
        lastLook = SystemClock.elapsedRealtime()
        shadeSide.ask {
            val lock = keyguardUp()
            val list = windows.orEmpty()
            val open = shade.read(lock, list)
            barWatch.read(list)
            handler.post {
                if (destroyed) return@post
                if (awake.value) locked.value = lock
                if (open != null) shade.take(open)
            }
            if (!ModuleLink.quiet.value) frontSide.ask {
                val app = if (lock) null else frontApp.read(list)
                handler.post { if (!destroyed && !ModuleLink.quiet.value) front.value = app }
            }
        }
    }

    /** A recorder that opens only because one of its buttons was pressed is closed again. */
    private fun cameToFront(app: String) {
        if (SilentActionGuard.consume(app)) handler.postDelayed({ if (!destroyed) performGlobalAction(GLOBAL_ACTION_BACK) }, SILENT_BACK_MS)
    }

    /** Now, or a moment later when it was read just before; and again once an animation will have ended. */
    private fun lookSoon() {
        val wait = LOOK_GAP_MS - (SystemClock.elapsedRealtime() - lastLook)
        if (wait <= 0L) lookAround() else if (!lookWaiting) {
            lookWaiting = true
            handler.postDelayed(look, wait)
        }
        handler.removeCallbacks(settled)
        handler.postDelayed(settled, LOOK_AGAIN_MS)
    }

    private val settled = Runnable { lookAround() }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || destroyed || !ready) return
        runCatchingLogged(TAG, "Event not handled") {
            val type = event.eventType
            val from = event.packageName?.toString()
            lookAtScreenSoon()
            detector.refresh()
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && from != null && from != packageName) {
                frontApp.opened(from)
                cameToFront(from)
            }
            lookSoon()
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null || destroyed || !ready || event.action != KeyEvent.ACTION_DOWN) return false
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE ->
                monitors?.onVolumeKeyPressed(event.keyCode)
        }
        return false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // A throw in here would make Android switch the service off
        runCatchingLogged(TAG, "Configuration not handled") {
            if (!ready) return@runCatchingLogged
            detector.holdForRotation()
            turned.value = landscape(newConfig)
            screenChange.value++
        }
    }

    // ---- being there

    override fun dump(fd: FileDescriptor?, writer: PrintWriter?, args: Array<out String>?) {
        writer?.println(told())
    }

    /** For a bug report. */
    private fun told(): String {
        if (!ready) return "not ready"
        val scene = brain.scene.value
        val out = listOf(
            "asleep" to !awake.value, "locked" to locked.value, "sideways" to turned.value, "fullscreen" to fullscreen.value,
            "shade" to shadeOpen.value, "camera" to glowing.value, "app open" to AppScreen.open.value, "dnd" to quiet.value, "stale" to stale
        ).filter { it.second }.joinToString { it.first }
        val bar = "bar ${ModuleLink.bar.value ?: seenBar.value ?: "untold"}"
        return "${scene.stage}, ${notificationRepository.notifications.value.size} cards, window ${if (window.shown) "on" else "off"}, $bar, [$out]"
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        OverlayCare.tell = ::told
        OverlayCare.connected(true)
        ModuleLink.lookAgain()
        ListenerCare.look(this)
        AppLogRecorder.i(TAG, "overlay service bound (pid=${Process.myPid()})")
        if (ready) {
            handler.removeCallbacks(putUp)
            putUp.run()
            lookAround()
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        OverlayCare.connected(false)
        AppLogRecorder.w(TAG, "overlay service unbound by the system")
        return true
    }

    override fun onDestroy() {
        if (destroyed) return
        AppLogRecorder.w(TAG, "overlay service destroyed (pid=${Process.myPid()})")
        destroyed = true
        OverlayCare.connected(false)
        SystemAnimScale.stop(this)
        handler.removeCallbacksAndMessages(null)
        detector.stop()
        torch?.stop()
        monitors?.stop()
        if (ready) {
            music.close()
            window.hide()
            boost.close()
        }
        ModuleLink.setCover(null)
        ModuleLink.setIslandOnScreen(visible = false, live = false)
        scope.cancel()
        screen.stop()
        cameras.stop()
        barWatch.stop()
        runCatchingLogged(TAG, "Receivers not removed") { unregisterReceiver(screenReceiver) }
        systemEvents?.let { receiver ->
            runCatchingLogged(TAG, "Receivers not removed") {
                receiver.release()
                unregisterReceiver(receiver)
            }
        }
        shadeSide.stop()
        screenSide.stop()
        frontSide.stop()
        handler.removeCallbacksAndMessages(null)
        owners.destroy()
        super.onDestroy()
    }

    /** One value that goes wrong is left out; the ones after it still count. */
    private fun <T> collect(what: String, flow: Flow<T>, take: suspend (T) -> Unit) {
        scope.launch {
            runSuspendCatchingLogged(TAG, "$what not followed any more") {
                flow.collect { value -> runSuspendCatchingLogged(TAG, "$what: not taken") { take(value) } }
            }
        }
    }

    companion object {
        private const val TAG = "ColorIslandOverlay"
        private const val LOOK_GAP_MS = 120L

        /** Not in the rush after a start. */
        private const val TRANSLATE_MS = 6_000L
        private const val RENEW_MS = 2_500L

        /** Longer while the phone is used: only when the island really has nothing to do. */
        private const val RENEW_AWAKE_MS = 12_000L
        private const val WINDOW_AGAIN_MS = 500L

        /** The scan for a face ends about when the lock screen goes; a camera that is used stays longer. */
        private const val CAMERA_MS = 450L

        /** The light round the lens is over after this. */
        private const val GLOW_MS = 3_600L

        /** The island is nearly behind the lens by then. */
        private const val SHEET_MS = 190L

        /** The thread that draws exists only once something has been drawn. */
        private const val THREADS_MS = 1_500L

        /** After the threads, and when the rush of a start is over. */
        private const val REHEARSE_MS = 2_200L

        /** Not right at the end of a movement: an app may just be opening. */
        private const val REST_MS = 600L

        /** Longer than any way back to the capsule. */
        private const val SMALL_AGAIN_MS = 1_200L

        private const val LOOK_AGAIN_MS = 450L
        private const val SILENT_BACK_MS = 250L

        /** The card is in the list of events by then. */
        private const val SHELF_MS = 60L

        /** From the upper edge of the card. */
        private const val SHELF_REACH_DP = 190f
    }
}
