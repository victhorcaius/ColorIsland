/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.adb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.victhorcaius.colorisland.BuildConfig
import com.victhorcaius.colorisland.helper.HelperClient
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * How the app gets the rights of the debugging shell without root: it pairs with the wireless debugging of its own phone,
 * once, and has a helper of its own started through it ([com.victhorcaius.colorisland.helper.HelperMain]). The helper stays
 * when the Wi-Fi goes; after a restart of the phone the app starts it again by itself as soon as there is Wi-Fi.
 */
object ShellLink {
    enum class State { Unknown, Off, Working, Ready }

    enum class Problem {
        None,

        /** Wireless debugging needs a Wi-Fi network, whichever. */
        NoWifi,

        /** Wireless debugging is off and the app may not switch it on (yet). */
        Off,

        /** It is on, but nobody answers. */
        NotFound,

        /** The phone does not know the app, or not any more. */
        NotPaired,

        /** Connected, but the helper did not start. */
        NoHelper
    }

    data class Report(
        val state: State, val problem: Problem = Problem.None, val detail: String = "",
        /** It was paired once, and the phone has forgotten that. */
        val forgotten: Boolean = false
    )

    private const val TAG = "ShellLink"
    private const val NEXT = "; "
    private const val STORE = "shell_link"
    private const val FIND_MS = 9_000L
    private const val SEEK_MS = 4_000L
    private const val TURN_MS = 1_200L
    private const val START_TRIES = 80
    private const val START_STEP_MS = 250L
    private const val QUIET_MS = 1_500L
    private const val ASKS_MS = 900L
    private const val ANSWER_MS = 12_000L
    private const val ASK_AGAIN_MS = 6 * 3_600_000L
    private const val WIFI_ENABLED = "adb_wifi_enabled"
    private const val USB_ENABLED = Settings.Global.ADB_ENABLED
    private const val TIME_LIMIT = "adb_allowed_connection_time"
    private val AGAIN_MS = longArrayOf(5_000L, 20_000L, 60_000L, 300_000L)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val _report = MutableStateFlow(Report(State.Unknown))
    val report: StateFlow<Report> = _report
    val ready: Boolean get() = _report.value.state == State.Ready

    private var app: Context? = null
    private var job: Job? = null

    /** Android has asked whether to allow it in this network, and is not to ask again before this time (since the phone started). */
    @Volatile private var quietUntil = 0L

    /** Something has changed, so that waiting any longer makes no sense. */
    private val nudge = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile private var client: HelperClient? = null

    fun start(context: Context) {
        if (app != null) return
        val own = context.applicationContext
        app = own
        quietly {
            own.getSystemService(ConnectivityManager::class.java).registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = look()
                }
            )
        }
        look()
    }

    /** Whether the phone was paired with the app once. */
    fun paired(context: Context): Boolean = Memory.read(context).paired

    /** Cheap to call: sees to it that the helper runs, and tries again for a while when it does not. */
    @Synchronized
    fun look() {
        val context = app ?: return
        if (ready) return
        if (job?.isActive == true) {
            nudge.tryEmit(Unit)
            return
        }
        job = scope.launch {
            runSuspendCatchingLogged(TAG, "Helper not looked after") {
                for (i in 0..AGAIN_MS.size) {
                    val now = connect(context)
                    if (now.state == State.Ready) break
                    // Nothing of this gets better by waiting; Wi-Fi reports by itself
                    if (now.problem == Problem.NotPaired || now.problem == Problem.NoWifi || now.problem == Problem.Off) break
                    val pause = AGAIN_MS.getOrElse(i) { return@runSuspendCatchingLogged }
                    withTimeoutOrNull(pause) { nudge.first() }
                }
            }
        }
    }

    /** The line to the helper broke off. */
    fun lost() {
        if (_report.value.state != State.Ready) return
        client = null
        _report.value = Report(State.Off)
        scope.launch {
            delay(QUIET_MS)
            look()
        }
    }

    /** Blocking inside. Throws [WrongCode] and other [IOException]s; afterwards the phone knows the app. */
    suspend fun pair(context: Context, port: Int, code: String) = withContext(Dispatchers.IO) {
        AdbPairing.pair(port, code.filter { it.isDigit() }, AdbKey.of(context))
        Memory.read(context).copy(paired = true).write(context)
        AppLogRecorder.i(TAG, "paired")
    }

    /** One look, from the helper that may still be there to a new one. [asked]: by the user. [port]: typed in by hand. */
    suspend fun connect(context: Context, asked: Boolean = false, port: Int? = null): Report = lock.withLock {
        withContext(Dispatchers.IO) {
            if (_report.value.state != State.Ready) _report.value = Report(State.Working)
            val result = try {
                find(context, port, asked)
            } catch (e: IOException) {
                AppLogRecorder.w(TAG, "not connected", e)
                Report(State.Off, if (e is NotPaired) Problem.NotPaired else Problem.NotFound, e.toString(), forgotten = e is NotPaired)
            }
            _report.value = result
            result
        }
    }

    private suspend fun find(context: Context, typed: Int?, asked: Boolean): Report {
        val memory = Memory.read(context)
        memory.client()?.let { known ->
            val version = quietly { known.version() }
            if (version == BuildConfig.VERSION_CODE) return ready(context, known)
            // Still the one of the version before: its last duty is to start the new one
            if (version != null) launch(context) { quietly { known.run(it, 4096) } }?.let { return ready(context, it) }
        }
        if (!memory.paired) return Report(State.Off, Problem.NotPaired)
        if (!onWifi(context)) return Report(State.Off, Problem.NoWifi)
        val resolver = context.contentResolver
        val wasOn = wirelessOn(context)
        if (!wasOn) {
            // Up to Android 12 the phone forgets with each restart what it was allowed, and would only ask the user again
            val remembers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || memory.boot == boot(context)
            if (!mayWriteSettings(context) || !asked && (!remembers || SystemClock.elapsedRealtime() < quietUntil)) return Report(State.Off, Problem.Off)
            quietly { Settings.Global.putInt(resolver, WIFI_ENABLED, 1) }
            // In a network it does not know yet Android switches it off again and asks the user first
            delay(ASKS_MS)
            if (asked) withTimeoutOrNull(ANSWER_MS) { while (!wirelessOn(context)) delay(300L) }
            if (!wirelessOn(context)) {
                quietUntil = SystemClock.elapsedRealtime() + ASK_AGAIN_MS
                return Report(State.Off, Problem.Off)
            }
            quietUntil = 0L
        }
        try {
            val key = AdbKey.of(context)
            val helper = AdbConnection(key).use { line ->
                val port = typed ?: seek(context, if (wasOn) SEEK_MS else FIND_MS) ?: if (wasOn && mayWriteSettings(context)) seekAnew(context) else null
                if (port != null) line.connect(port)
                val open = if (port != null) line else AdbFinder.scan(key) ?: return Report(State.Off, if (wirelessOn(context)) Problem.NotFound else Problem.Off)
                open.use { shell -> launch(context) { shell.shell(it) } }
            }
            return if (helper == null) Report(State.Off, Problem.NoHelper) else ready(context, helper)
        } finally {
            // Without USB debugging the shell would end with it, and the helper too
            if (!wasOn && usbDebuggingOn(context)) quietly { Settings.Global.putInt(resolver, WIFI_ENABLED, 0) }
        }
    }

    private suspend fun seek(context: Context, ms: Long): Int? =
        withTimeoutOrNull(ms) { AdbFinder.ports(context, AdbFinder.CONNECT).first() }

    /**
     * Android tells the port once, when wireless debugging is switched on, and forgets it as soon as nobody has looked for it for
     * a moment. So it is switched off and on again while somebody looks.
     */
    private suspend fun seekAnew(context: Context): Int? = coroutineScope {
        val found = async { seek(context, FIND_MS + 2 * TURN_MS) }
        delay(TURN_MS)
        quietly { Settings.Global.putInt(context.contentResolver, WIFI_ENABLED, 0) }
        delay(TURN_MS)
        quietly { Settings.Global.putInt(context.contentResolver, WIFI_ENABLED, 1) }
        found.await()
    }

    private fun ready(context: Context, helper: HelperClient): Report {
        client = helper
        quietly { helper.leaveWill(undo(context)) }
        Memory.read(context).let { if (it.boot != boot(context)) it.copy(boot = boot(context)).write(context) }
        AppLogRecorder.i(TAG, "helper answers on ${helper.port}")
        return Report(State.Ready)
    }

    /** Starts the helper with whatever can run a shell command. Null when it does not answer. */
    private suspend fun launch(context: Context, shell: suspend (String) -> Any?): HelperClient? {
        val secret = ByteArray(32).also(SecureRandom()::nextBytes)
        val port = Random.nextInt(20_000, 32_000)
        val helper = HelperClient(port, secret)
        Memory.read(context).copy(port = port, secret = HelperClient.hex(secret)).write(context)
        shell(HelperClient.startCommand(context.applicationInfo.sourceDir, port, secret, BuildConfig.VERSION_CODE, context.packageName))
        repeat(START_TRIES) {
            delay(START_STEP_MS)
            if (quietly { helper.version() } == BuildConfig.VERSION_CODE) return helper
        }
        AppLogRecorder.w(TAG, "helper did not start")
        return null
    }

    // ---- what goes through it

    /** Blocking. Null when there is no helper or it has gone. */
    internal fun run(command: String, maxBytes: Int): HelperClient.Output? {
        val to = client ?: return null
        return try {
            to.run(command, maxBytes)
        } catch (e: IOException) {
            AppLogRecorder.w(TAG, "command not run", e)
            if (quietly { to.version() } == null) lost()
            null
        }
    }

    /** Blocking. A line on which the helper hears what to hold, see [com.victhorcaius.colorisland.util.BarLink]. */
    internal fun hold(): HelperClient.Line? = quietly { client?.open() }

    /** The app is about to go: [keep] is taken back and the helper ends, which may take the shell with it. */
    suspend fun leave(context: Context) = withContext(Dispatchers.IO) {
        val to = client
        client = null
        _report.value = Report(State.Off)
        val memory = Memory.read(context)
        if (to != null && quietly { to.quit(memory.undo) } != null) memory.copy(undo = "").write(context)
        Unit
    }

    /** What the helper has to put back should it find the app gone. */
    private fun undo(context: Context): String = Memory.read(context).undo

    /** [command] puts something back that was changed on the phone. It runs when the app goes, for as long as it is [due]. */
    @Synchronized
    internal fun atTheEnd(context: Context, command: String, due: Boolean) {
        val memory = Memory.read(context)
        val undo = endsWith(memory.undo, command, due)
        if (undo != memory.undo) memory.copy(undo = undo).write(context)
        quietly { client?.leaveWill(undo) }
    }

    internal fun isDueAtTheEnd(context: Context, command: String): Boolean = command in undo(context).split(NEXT)

    internal fun endsWith(all: String, command: String, due: Boolean): String =
        (all.split(NEXT).filter { it.isNotBlank() && it != command } + listOfNotNull(command.takeIf { due })).joinToString(NEXT)

    // ---- how the phone is set

    private fun boot(context: Context): Int = quietly(-2) { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }

    fun onWifi(context: Context): Boolean = quietly(false) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        manager.allNetworks.any { manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    fun wirelessOn(context: Context): Boolean = quietly(false) { Settings.Global.getInt(context.contentResolver, WIFI_ENABLED, 0) == 1 }

    fun usbDebuggingOn(context: Context): Boolean =
        quietly(false) { Settings.Global.getInt(context.contentResolver, USB_ENABLED, 0) == 1 }

    /**
     * On the user's word only. USB debugging on: the helper outlives the Wi-Fi. No time limit for what was allowed: Android
     * would forget the app after a week in which it did not have to connect. Both are given back when the app goes.
     */
    suspend fun keep(context: Context): Boolean = withContext(Dispatchers.IO) {
        val undo = ArrayList<String>()
        if (!usbDebuggingOn(context)) undo += "settings put global $USB_ENABLED 0"
        val limit = quietly { Settings.Global.getString(context.contentResolver, TIME_LIMIT) }
        if (limit != "0") undo += if (limit.isNullOrBlank()) "settings delete global $TIME_LIMIT" else "settings put global $TIME_LIMIT ${limit.filter { it.isDigit() }}"
        run("settings put global $TIME_LIMIT 0; settings put global $USB_ENABLED 1", 1024)
        val done = kept(context)
        if (done && undo.isNotEmpty()) Memory.read(context).run { copy(undo = (listOf(this.undo) + undo).filter { it.isNotBlank() }.joinToString(NEXT)) }.write(context)
        quietly { client?.leaveWill(undo(context)) }
        done
    }

    fun kept(context: Context): Boolean =
        usbDebuggingOn(context) && quietly { Settings.Global.getString(context.contentResolver, TIME_LIMIT) } == "0"

    private fun mayWriteSettings(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** What must be known in the next process. Kept where no backup reaches it: it is good for this phone only. */
    private data class Memory(val paired: Boolean, val port: Int, val secret: String, val undo: String = "", val boot: Int = -1) {
        fun client(): HelperClient? = if (port <= 0 || secret.length != 64) null
        else HelperClient(port, ByteArray(32) { secret.substring(2 * it, 2 * it + 2).toInt(16).toByte() })

        fun write(context: Context) {
            val text = JSONObject().put("paired", paired).put("port", port).put("secret", secret).put("undo", undo).put("boot", boot).toString()
            quietly { File(context.noBackupFilesDir, STORE).writeText(text) }
        }

        companion object {
            fun read(context: Context): Memory = quietly {
                val o = JSONObject(File(context.noBackupFilesDir, STORE).readText())
                Memory(o.getBoolean("paired"), o.getInt("port"), o.getString("secret"), o.optString("undo"), o.optInt("boot", -1))
            } ?: Memory(false, 0, "")
        }
    }
}
