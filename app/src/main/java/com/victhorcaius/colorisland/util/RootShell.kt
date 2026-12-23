/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * This file was added in the unofficial "Root" edition (22 Dec 2026). It is not part of the original project.
 */

package com.victhorcaius.colorisland.util

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Root access (KernelSU first, Magisk and APatch too). The first look is part of the setup, after that root is picked up
 * again by itself: at every start of the process, and from time to time while it is missing
 */
object RootShell {
    enum class State {
        Unknown,
        Checking,
        Ready,

        /** A process that starts now has root, this one is too old: the app has to start anew. */
        RestartNeeded,

        /** Something answered and said no. */
        Denied,

        /** Nobody answered: not allowed yet, or no root on this phone. */
        NotFound
    }

    /** [way]: what opened the shell. [attempts]: everything that was tried, for the details in the setup. */
    data class Report(val state: State = State.Unknown, val way: String? = null, val attempts: List<String> = emptyList())

    private const val TAG = "RootShell"
    private const val PREFS = "root_shell"
    private const val KEY_WANTED = "wanted"

    /** Time for the user to answer Magisk's prompt. */
    private const val ASK_TIMEOUT_MS = 60_000L
    private const val OPEN_TIMEOUT_MS = 10_000L
    private const val RETRY_MS = 5_000L

    /** After a clear no, a look in the background is rare: Magisk shows a toast for each. */
    private const val RETRY_REFUSED_MS = 300_000L

    private val pool = RootSessionPool { launchKnown() }
    private val connecting = AtomicBoolean(false)

    // The application context, so nothing leaks
    @SuppressLint("StaticFieldLeak")
    @Volatile internal var app: Context? = null
        private set

    /** Root was there once, so it is looked for again without being asked. */
    @Volatile var wanted = false
        private set
    @Volatile private var lastTryMs = 0L
    @Volatile private var known: RootWay? = null

    private val _report = MutableStateFlow(Report())
    val report: StateFlow<Report> = _report.asStateFlow()

    private fun launchKnown(): Process = RootLauncher.start(known ?: throw IOException("no root yet"))

    /** Called when the process starts. Opens the root shell right away if there was one before. */
    fun init(context: Context) {
        app = context.applicationContext
        wanted = quietly(false) { prefs()?.getBoolean(KEY_WANTED, false) == true }
        if (wanted) connect(OPEN_TIMEOUT_MS, probe = false)
    }

    /** Never blocks. While root is wanted but not there yet (early boot, just allowed), it tries again. */
    fun isReady(): Boolean {
        val state = _report.value.state
        if (state == State.Ready) return true
        val gap = if (state == State.Denied) RETRY_REFUSED_MS else RETRY_MS
        if (wanted && SystemClock.elapsedRealtime() - lastTryMs >= gap) connect(OPEN_TIMEOUT_MS, probe = false)
        return false
    }

    /** Looks from scratch, also from a new process; follow it in [report]. */
    fun check() {
        if (_report.value.state == State.Ready && known != null) {
            thread(name = "root-verify", isDaemon = true) {
                // Still there? A root that was taken away shows here
                val alive = quietly(false) { run("id -u").stdout.toString(Charsets.UTF_8).trim() == "0" }
                if (!alive) {
                    known = null
                    pool.closeAll()
                    connect(ASK_TIMEOUT_MS, probe = true)
                }
            }
            return
        }
        connect(ASK_TIMEOUT_MS, probe = true)
    }

    private fun connect(timeoutMs: Long, probe: Boolean) {
        val context = app ?: return
        if (!connecting.compareAndSet(false, true)) return
        lastTryMs = SystemClock.elapsedRealtime()
        if (probe) _report.value = _report.value.copy(state = State.Checking)
        thread(name = "root-connect", isDaemon = true) {
            val result = try {
                look(context, timeoutMs, probe)
            } catch (t: Throwable) {
                AppLogRecorder.w(TAG, "root is not available", t)
                Report(State.Denied, attempts = listOf(t.toString()))
            }
            if (result.state == State.Ready) setWanted(true)
            else AppLogRecorder.w(TAG, "root is not available: ${result.state} ${result.attempts}")
            lastTryMs = SystemClock.elapsedRealtime()
            _report.value = result
            connecting.set(false)
        }
    }

    private fun look(context: Context, timeoutMs: Long, probe: Boolean): Report {
        val (session, attempts) = RootLauncher.find(RootLauncher.ways(context), timeoutMs, pool = pool)
        val lines = attempts.map { it.toString() }
        if (session != null) {
            known = attempts.last().way
            pool.giveBack(session)
            return Report(State.Ready, attempts.last().way.label, lines)
        }
        val fresh = if (probe) RootProbeProvider.ask(context) else null
        val all = lines + fresh?.attempts.orEmpty().map { "+ $it" }
        val refused = attempts.any { it.answer == RootAnswer.Refused || it.answer == RootAnswer.TimedOut }
        return Report(
            state = when {
                fresh?.root == true -> State.RestartNeeded
                refused -> State.Denied
                else -> State.NotFound
            },
            attempts = all
        )
    }

    /** Blocking. */
    internal fun run(command: String, maxBytes: Int = Int.MAX_VALUE): ShellResult =
        guarded { pool.run(command, OPEN_TIMEOUT_MS, maxBytes) }

    /** Blocking until the process runs. */
    internal fun stream(command: String): Process = guarded { pool.stream(command, OPEN_TIMEOUT_MS) }

    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: RootOpenException) {
        // Root was taken away while the app was running
        when (e.failure) {
            RootFailure.NotFound -> _report.value = Report(State.NotFound)
            RootFailure.Denied -> _report.value = Report(State.Denied)
            RootFailure.TimedOut -> Unit
        }
        throw e
    }

    private fun setWanted(value: Boolean) {
        wanted = value
        quietly { prefs()?.edit()?.putBoolean(KEY_WANTED, value)?.apply() }
    }

    private fun prefs() = app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
