/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One way to a root shell: a program that turns into `sh` as root. */
internal data class RootWay(val label: String, val command: String)

/** How one [RootWay] ended. */
internal enum class RootAnswer {
    Root,

    /** The program is not there, or KernelSU hides it from this process. */
    Missing,

    /** Somebody answered, and the answer was no. */
    Refused,

    /** The kernel ended the helper: this process started before KernelSU allowed the app. */
    OldProcess,
    TimedOut
}

internal data class RootAttempt(val way: RootWay, val answer: RootAnswer, val detail: String) {
    override fun toString(): String = "${way.label}: $answer${if (detail.isBlank()) "" else " ($detail)"}"
}

/**
 * Looks for a root shell. KernelSU shows `su` only at /system/bin/su and only to processes that started after the app
 * was allowed, and it can hide that path altogether ("Classic SU command"). Its own call stays open to every allowed
 * app, [HELPER] makes it (app/src/main/native/ciroot.c)
 */
internal object RootLauncher {
    const val HELPER = "libciroot.so"

    /** Exit codes of the helper. */
    private const val EXIT_NOBODY = 41
    private const val EXIT_REFUSED = 42
    private const val EXIT_NO_SHELL = 43

    /** A process ended by SIGSYS: the app sandbox does not let this process make KernelSU's call yet. */
    private const val EXIT_SIGSYS = 128 + 31
    private const val EXIT_WAIT_MS = 1_500L

    // KernelSU answers for /system/bin/su, Magisk has su on the path or in its own folder
    private val SU_PATHS = listOf("/system/bin/su", "su", "/debug_ramdisk/su", "/sbin/su", "/system/xbin/su")

    fun ways(context: Context): List<RootWay> {
        val helper = File(context.applicationInfo.nativeLibraryDir, HELPER)
        return SU_PATHS.map { RootWay(it, it) } + RootWay("KernelSU", helper.absolutePath)
    }

    fun start(way: RootWay): Process = ProcessBuilder(way.command).start()

    /** Tries [ways] one after another. The session of the last attempt is open when that one is [RootAnswer.Root]. */
    fun find(
        ways: List<RootWay>,
        timeoutMs: Long,
        start: (RootWay) -> Process = ::start,
        pool: RootSessionPool
    ): Pair<RootSession?, List<RootAttempt>> {
        val attempts = ArrayList<RootAttempt>()
        var refused = false
        for (way in ways) {
            // One su that said no speaks for all of them: Magisk would ask the user again for each path
            if (refused && !way.command.endsWith(HELPER)) continue
            val process = try {
                start(way)
            } catch (e: IOException) {
                attempts += RootAttempt(way, RootAnswer.Missing, shortReason(e))
                continue
            }
            val session = pool.session(process)
            val attempt = try {
                if (session.handshake(timeoutMs)) RootAttempt(way, RootAnswer.Root, "")
                else RootAttempt(way, RootAnswer.Refused, "not root")
            } catch (e: RootOpenException) {
                if (e.failure == RootFailure.TimedOut) RootAttempt(way, RootAnswer.TimedOut, "")
                else ended(way, process)
            }
            attempts += attempt
            if (attempt.answer == RootAnswer.Root) return session to attempts
            session.close()
            refused = refused || attempt.answer == RootAnswer.Refused || attempt.answer == RootAnswer.TimedOut
        }
        return null to attempts
    }

    private fun ended(way: RootWay, process: Process): RootAttempt {
        val code = if (process.waitFor(EXIT_WAIT_MS, TimeUnit.MILLISECONDS)) process.exitValue() else null
        val answer = when (code) {
            EXIT_NOBODY -> RootAnswer.Missing
            EXIT_SIGSYS -> RootAnswer.OldProcess
            else -> RootAnswer.Refused
        }
        val detail = when (code) {
            null -> "no answer"
            EXIT_NOBODY -> "no KernelSU answer"
            EXIT_REFUSED -> "KernelSU said no"
            EXIT_NO_SHELL -> "sh did not start"
            EXIT_SIGSYS -> "process older than the permission"
            else -> "exit $code"
        }
        return RootAttempt(way, answer, detail)
    }

    private fun shortReason(e: IOException): String =
        Regex("error=\\d+, .*").find(e.message.orEmpty())?.value ?: e.message.orEmpty().take(80)
}
