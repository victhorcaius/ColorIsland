/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.os.RemoteException
import android.service.notification.StatusBarNotification
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.SettingsSource
import com.victhorcaius.colorisland.island.HoleFinder
import com.victhorcaius.colorisland.model.IslandCover
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.xposed.LinkContract
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The app's end of the line to its own hooks ([LinkContract], loaded by LSPosed): the one inside system UI hears what the
 * island covers and what to do, the one inside the system server can grant permissions. Without the module nothing answers
 */
object ModuleLink {
    private const val TAG = "ModuleLink"
    private const val RETRY_FIRST_MS = 2_000L
    private const val RETRY_MAX_MS = 60_000L
    private const val STEP_PX = 2

    /** The system server's own package. */
    private const val SYSTEM = "android"

    /** What the hook found in this phone's system UI. */
    data class Status(
        val connected: Boolean = false,
        val icons: Boolean = false,
        val popups: Boolean = false,
        val stock: Boolean = false,
        val unlock: Boolean = false,
        /** Can pass notifications on while the app's own listener is not bound. */
        val relay: Boolean = false,
        /** The hooks come from an older version of this app: they are renewed when the phone starts again. */
        val outdated: Boolean = false,
        /** The hook inside the system server answers too. */
        val server: Boolean = false
    )

    /** Everything that decides what system UI is asked to do, apart from the settings. */
    private data class Island(
        val visible: Boolean = false, val live: Boolean = false, val listening: Boolean = false, val relay: Boolean = false
    )

    internal data class Rules(val flags: Int, val popping: Set<String>)

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    private val _bar = MutableStateFlow<Boolean?>(null)

    /** Whether the status bar is on the screen, null while the module does not tell. */
    val bar: StateFlow<Boolean?> = _bar

    private val _front = MutableStateFlow<String?>(null)

    /** The app in front as the system server tells it, null while it does not, see [quiet]. */
    val front: StateFlow<String?> = _front

    private val _quiet = MutableStateFlow(false)

    /**
     * The other apps do not hear of the island's accessibility service and are spared the work it would make them. The list
     * of windows then lacks theirs, so everything about them comes from the module.
     */
    val quiet: StateFlow<Boolean> = _quiet

    private val island = MutableStateFlow(Island())
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var app: Context? = null
    private var systemUiUid = -1
    /** Takes what system UI passes on. */
    interface ListenerSide {
        fun relayed(on: Boolean)
        fun posted(sbn: StatusBarNotification, importance: Int, mayBeHeard: Boolean, wasThere: Boolean)
        fun removed(key: String, reason: Int)
    }

    @Volatile var side: ListenerSide? = null

    private var link: IBinder? = null
    @Volatile private var server: IBinder? = null
    private var retryMs = RETRY_FIRST_MS
    private var rules: Rules? = null
    private var left = 0
    private var right = 0

    private val linkGone = IBinder.DeathRecipient { handler.post { lost() } }
    private val hello = Runnable { sayHello() }

    /** The app's own binder: system UI answers a hello on it, and hears from it when this process ends. */
    private val self = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == LinkContract.TX_SERVER) {
                if (getCallingUid() != Process.SYSTEM_UID) return true
                server = data.readStrongBinder()
                handler.post { _status.value = _status.value.copy(server = server != null) }
                return true
            }
            if (code == LinkContract.TX_FRONT) {
                if (getCallingUid() == Process.SYSTEM_UID) _front.value = data.readString()
                return true
            }
            if (code == LinkContract.TX_BAR) {
                if (systemUiUid >= 0 && getCallingUid() == systemUiUid) _bar.value = data.readInt() != 0
                return true
            }
            if (code == LinkContract.TX_UNLOCK) {
                if (systemUiUid >= 0 && getCallingUid() == systemUiUid) UnlockScan.onEvent(data.readInt())
                return true
            }
            if (code == LinkContract.TX_POSTED || code == LinkContract.TX_REMOVED) {
                if (systemUiUid >= 0 && getCallingUid() == systemUiUid) passedOn(code, data)
                return true
            }
            if (code != LinkContract.TX_WELCOME) return super.onTransact(code, data, reply, flags)
            if (systemUiUid < 0 || getCallingUid() != systemUiUid) return true
            val binder = data.readStrongBinder()
            val features = data.readInt()
            val version = data.readInt()
            val hole = if (data.dataAvail() > 0) data.readString() else null
            handler.post {
                app?.let { HoleFinder.learn(it, hole) }
                connected(binder, features, version)
            }
            return true
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun start(context: Context, settings: SettingsSource, scope: CoroutineScope) {
        if (app != null) return
        app = context
        systemUiUid = quietly(-1) { context.packageManager.getPackageUid(LinkContract.SYSTEM_UI, 0) }
        runCatchingLogged(TAG, "Receiver not registered") {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    // system UI has just started; whoever sent this, the answer goes to system UI alone
                    retryMs = RETRY_FIRST_MS
                    sayHello()
                }
            }
            val filter = IntentFilter(LinkContract.ACTION_READY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }
        scope.launch {
            runSuspendCatchingLogged(TAG, "Rules collector failed") {
                combine(settings.settings, island) { s, now ->
                    val rules = rulesFor(s, now.visible && now.live, now.listening)
                    if (s.enabled && now.relay) rules.copy(flags = rules.flags or LinkContract.RULE_RELAY) else rules
                }
                    .distinctUntilChanged()
                    .collect { next ->
                        handler.post {
                            rules = next
                            sendRules()
                        }
                    }
            }
        }
        // Only with a system UI that tells of its bar: without the windows of the apps nobody else would know
        scope.launch(Dispatchers.IO) {
            runSuspendCatchingLogged(TAG, "Quiet collector failed") {
                combine(settings.settings, _status, _bar) { s, now, told -> s.enabled && s.quietAccess && now.server && told != null }
                    .distinctUntilChanged()
                    .collect { on -> _quiet.value = askQuiet(on) && on }
            }
        }
        handler.post(hello)
    }

    /** Blocking. True when the system server did it. */
    private fun askQuiet(on: Boolean): Boolean {
        val to = server ?: return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeStrongBinder(self)
            data.writeInt(if (on) 1 else 0)
            // Hooks from before an update do not know the question and answer nothing
            to.transact(LinkContract.TX_QUIET, data, reply, 0) && reply.dataAvail() > 0 && reply.readInt() == 1
        } catch (e: RemoteException) {
            AppLogRecorder.w(TAG, "system server did not take the question", e)
            false
        } finally {
            reply.recycle()
            data.recycle()
        }.also { AppLogRecorder.i(TAG, "quiet accessibility: asked $on, done $it") }
    }

    internal fun rulesFor(s: ColorIslandSettings, onScreen: Boolean, listening: Boolean): Rules {
        val showsNotifications = onScreen && listening && s.isEventEnabled(IslandEvent.NOTIFICATION.id)
        var flags = 0
        if (s.enabled && s.hideIconsBehindIsland) flags = flags or LinkContract.RULE_HIDE_ICONS
        if (s.enabled && s.blockSystemPopups && showsNotifications) flags = flags or LinkContract.RULE_BLOCK_POPUPS
        if (s.enabled && s.keepAlive) flags = flags or LinkContract.RULE_KEEP_ALIVE
        if (s.enabled && s.stockIslandOff) flags = flags or LinkContract.RULE_STOCK_OFF
        // an app that is switched off for the island keeps its own pop-ups
        return Rules(flags, s.disabledNotificationPackages)
    }

    /**
     * [visible]: the overlay window is up and not hidden (landscape, lock screen, an exempt app). [live]: it also
     * answers events, unlike the still pill over an exempt app. Main thread
     */
    fun setIslandOnScreen(visible: Boolean, live: Boolean) {
        val before = island.value
        if (before.visible == visible && before.live == live) return
        island.value = before.copy(visible = visible, live = live)
        if (before.visible != visible) sendCover()
    }

    /** Blocking. Asks the hook inside the system server for every permission. True when it did its part. */
    internal fun grantAll(): Boolean {
        val to = server ?: return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            to.transact(LinkContract.TX_GRANT, data, reply, 0) && reply.readInt() >= 0
        } catch (e: RemoteException) {
            AppLogRecorder.w(TAG, "system server did not grant", e)
            false
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    /** Blocking. The system server binds the notification listener anew. */
    internal fun renewListener(): Boolean {
        val to = server ?: return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            to.transact(LinkContract.TX_RENEW_LISTENER, data, reply, 0) && reply.dataAvail() > 0 && reply.readInt() == 0
        } catch (e: RemoteException) {
            AppLogRecorder.w(TAG, "system server did not renew the listener", e)
            false
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun passedOn(code: Int, data: Parcel) {
        runCatchingLogged(TAG, "Passed on notification not read") {
            if (code == LinkContract.TX_REMOVED) {
                side?.removed(data.readString().orEmpty(), data.readInt())
            } else {
                val sbn = StatusBarNotification(data)
                side?.posted(
                    sbn, importance = data.readInt(), mayBeHeard = data.readInt() != 0, wasThere = data.readInt() != 0
                )
            }
        }
    }

    /** System UI takes a notification away for the app while the app's own listener cannot. */
    fun cancelNotification(key: String) = send(LinkContract.TX_CANCEL) { it.writeString(key) }

    /** A status bar that was swiped in stays while the island is in use. */
    fun holdBar(on: Boolean) {
        if (heldBar == on) return
        heldBar = on
        send(LinkContract.TX_HOLD_BAR) { it.writeInt(if (on) 1 else 0) }
    }

    private var heldBar = false

    /** The app's own listener is not bound: system UI is to pass notifications on. */
    fun setRelayWanted(on: Boolean) {
        if (island.value.relay != on) island.value = island.value.copy(relay = on)
    }

    /** Restarts the phone through the system server. False when that hook is not there. */
    fun reboot(): Boolean {
        val to = server ?: return false
        return tell(to, LinkContract.TX_REBOOT)
    }

    /** Starts system UI anew: the hooks there load again. False when that hook is not there. */
    fun restartSystemUi(): Boolean {
        val to = link ?: return false
        return tell(to, LinkContract.TX_RESTART_UI)
    }

    private fun tell(to: IBinder, code: Int): Boolean {
        val data = Parcel.obtain()
        return try {
            to.transact(code, data, null, IBinder.FLAG_ONEWAY)
        } catch (e: RemoteException) {
            false
        } finally {
            data.recycle()
        }
    }

    /** The app's own screen opened or the overlay started: a good moment to look for the hooks again. */
    fun lookAgain() {
        handler.post {
            if (link?.isBinderAlive == true && server != null) return@post
            retryMs = RETRY_FIRST_MS
            sayHello()
        }
    }

    /** The notification listener is bound, so new notifications do reach the island. */
    fun setListening(on: Boolean) {
        island.value = island.value.copy(listening = on)
    }

    /** What the island covers of the screen, px; null while it covers nothing. */
    fun setCover(cover: IslandCover?) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { setCover(cover) }
            return
        }
        val newLeft = if (cover == null) 0 else floor(cover.leftPx).toInt()
        val newRight = if (cover == null) 0 else ceil(cover.rightPx).toInt()
        val gone = newRight <= newLeft
        if (gone && right <= left) return
        if (!gone && right > left && abs(newLeft - left) < STEP_PX && abs(newRight - right) < STEP_PX) return
        left = newLeft
        right = newRight
        sendCover()
    }

    private fun sayHello() {
        val context = app ?: return
        val linked = link?.isBinderAlive == true
        if (server == null) greet(context, SYSTEM)
        if (linked) return
        greet(context, LinkContract.SYSTEM_UI)
        // Not there yet, or no module: ask again ever more rarely, a restarted system UI calls by itself
        handler.removeCallbacks(hello)
        if (retryMs <= RETRY_MAX_MS) {
            handler.postDelayed(hello, retryMs)
            retryMs *= 2
        }
    }

    private fun greet(context: Context, target: String) {
        runCatchingLogged(TAG, "Hello not sent") {
            context.sendBroadcast(
                Intent(LinkContract.ACTION_HELLO).setPackage(target)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(LinkContract.EXTRA_LINK, Bundle().apply { putBinder(LinkContract.KEY_BINDER, self) })
            )
        }
    }

    private fun connected(binder: IBinder?, features: Int, version: Int) {
        if (binder == null || binder == link) return
        runCatchingLogged(TAG, "Link not watched") { binder.linkToDeath(linkGone, 0) } ?: return
        link = binder
        retryMs = RETRY_FIRST_MS
        handler.removeCallbacks(hello)
        _status.value = _status.value.copy(
            connected = true,
            icons = features and LinkContract.FEATURE_ICONS != 0,
            popups = features and LinkContract.FEATURE_POPUPS != 0,
            stock = features and LinkContract.FEATURE_STOCK != 0,
            unlock = features and LinkContract.FEATURE_UNLOCK != 0,
            relay = features and LinkContract.FEATURE_RELAY != 0,
            outdated = version != LinkContract.VERSION
        )
        AppLogRecorder.i(TAG, "system UI hook connected, features=$features")
        sendRules()
        sendCover()
        side?.relayed(_status.value.relay)
    }

    private fun lost() {
        if (link?.isBinderAlive == true) return
        link = null
        heldBar = false
        _bar.value = null
        _status.value = Status(server = server != null)
        side?.relayed(false)
        retryMs = RETRY_FIRST_MS
        handler.postDelayed(hello, retryMs)
    }

    private fun sendRules() {
        val now = rules ?: return
        send(LinkContract.TX_RULES) {
            it.writeStrongBinder(self)
            it.writeInt(now.flags)
            it.writeStringArray(now.popping.toTypedArray())
        }
    }

    private fun sendCover() = send(LinkContract.TX_COVER) {
        val covers = island.value.visible
        it.writeInt(if (covers) left else 0)
        it.writeInt(if (covers) right else 0)
    }

    private inline fun send(code: Int, write: (Parcel) -> Unit) {
        val to = link ?: return
        val data = Parcel.obtain()
        try {
            write(data)
            to.transact(code, data, null, IBinder.FLAG_ONEWAY)
        } catch (e: RemoteException) {
            AppLogRecorder.w(TAG, "system UI did not take code=$code", e)
        } finally {
            data.recycle()
        }
    }
}
