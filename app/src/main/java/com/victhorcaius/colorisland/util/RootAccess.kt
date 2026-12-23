/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Changed for ColorIsland: root only, one setup that grants everything.
 */

package com.victhorcaius.colorisland.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

/** The island's privileged shell commands, all of them through [RootShell]. */
object RootAccess {
    /** Never blocks, so the UI may ask. */
    fun hasPermission(): Boolean = RootShell.isReady()

    /** Runs one shell command and returns its stdout. Fails when there is no root. */
    suspend fun runShellForOutput(command: String): Result<String> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext Result.failure(IllegalStateException("No root"))
        runCatching {
            val result = RootShell.run(command)
            if (result.exitCode != 0) {
                throw RuntimeException("Command failed (exit ${result.exitCode}): ${result.stderr}".trim())
            }
            result.stdout.toString(Charsets.UTF_8)
        }
    }

    /** Starts one shell command and returns the running process, so output can be read line by line while it runs. */
    fun openShellStream(command: String): Process? {
        if (!hasPermission()) return null
        return quietly {
            RootShell.stream(command).also { process ->
                thread(name = "root-stderr", isDaemon = true) {
                    process.errorStream.use { stream ->
                        val buffer = ByteArray(4 * 1024)
                        while (stream.read(buffer) >= 0) Unit
                    }
                }
            }
        }
    }

    /**
     * Blocking. Runs 1 shell command and returns its raw stdout bytes (at most [maxBytes], else null). Reads a picture
     * file the app itself may not open
     */
    fun runShellForBytes(command: String, maxBytes: Int): ByteArray? {
        if (!hasPermission()) return null
        return quietly {
            require(maxBytes >= 0) { "maxBytes must not be negative" }
            val result = RootShell.run(command, maxBytes)
            if (!result.overflow && result.exitCode != 0) {
                throw RuntimeException("Command failed (exit ${result.exitCode}).")
            }
            if (result.overflow) null else result.stdout
        }
    }
}
