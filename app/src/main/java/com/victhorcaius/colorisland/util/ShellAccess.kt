/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import com.victhorcaius.colorisland.adb.ShellLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The island's privileged shell commands. They run with the rights of the debugging shell, through [ShellLink]. */
object ShellAccess {
    private const val MAX_TEXT = 4 * 1024 * 1024

    /** Never blocks, so the UI may ask. */
    fun hasPermission(): Boolean = ShellLink.ready

    /** Runs one shell command and returns its stdout. Fails when there is no helper. */
    suspend fun runShellForOutput(command: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val result = ShellLink.run(command, MAX_TEXT) ?: throw IllegalStateException("No shell")
            if (result.exitCode != 0) throw RuntimeException("Command failed (exit ${result.exitCode}): ${result.stderr}".trim())
            result.stdout.toString(Charsets.UTF_8)
        }
    }

    /** Blocking. Runs one shell command and returns its raw stdout, null when that is more than [maxBytes] or it failed. */
    fun runShellForBytes(command: String, maxBytes: Int): ByteArray? {
        require(maxBytes >= 0) { "maxBytes must not be negative" }
        val result = ShellLink.run(command, maxBytes) ?: return null
        return result.stdout.takeIf { !result.overflow && result.exitCode == 0 }
    }
}

internal fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
