/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * This file was added in the unofficial "Root" edition (22 Dec 2026). It is not part of the original project.
 */

package com.victhorcaius.colorisland.util

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Why a root shell could not be opened. */
internal enum class RootFailure { NotFound, Denied, TimedOut }

internal class RootOpenException(val failure: RootFailure, cause: Throwable? = null) :
    IOException("root shell: $failure", cause)

internal class ShellResult(val stdout: ByteArray, val stderr: String, val exitCode: Int, val overflow: Boolean = false)

/**
 * One `su` shell that stays open and runs many commands, one after another. A new `su` per command would work too, but
 * Magisk shows a toast for each and it costs a process start each time
 */
internal class RootSession(private val process: Process, private val io: ExecutorService) {
    private val stdin: OutputStream = process.outputStream
    // Buffered: the mark at the end of an output is looked for in small steps
    private val stdout: InputStream = process.inputStream.buffered(64 * 1024)
    private val stderr: InputStream = process.errorStream.buffered()

    /** Waits for the shell to answer, which on Magisk includes the user's answer to the prompt. True when it is root. */
    fun handshake(timeoutMs: Long): Boolean {
        val answer = io.submit(Callable { run("id -u") })
        val result = try {
            answer.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            close()
            throw RootOpenException(RootFailure.TimedOut, e)
        } catch (e: Exception) {
            close()
            throw RootOpenException(RootFailure.Denied, e)
        }
        return result.exitCode == 0 && result.stdout.toString(Charsets.UTF_8).trim() == "0"
    }

    fun isAlive(): Boolean = process.isAlive

    /** Blocking. The command runs in its own `sh`, so nothing it does (exit, cd, a syntax error) can end this shell. */
    fun run(command: String, maxBytes: Int = Int.MAX_VALUE): ShellResult {
        val mark = "SI-" + UUID.randomUUID()
        val script = "sh -c ${shellQuote(command)} </dev/null\n" +
            "si_code=\$?; echo; echo \"$mark \$si_code\"; { echo; echo $mark; } >&2\n"
        stdin.write(script.toByteArray())
        stdin.flush()
        val errors = io.submit(Callable { stderr.readUntil("\n$mark\n".toByteArray(), Int.MAX_VALUE).first })
        val (out, complete) = stdout.readUntil("\n$mark ".toByteArray(), maxBytes)
        if (!complete) {
            // Too much output: what is left would run into the next command, so this shell is given up
            close()
            return ShellResult(out, "", -1, overflow = true)
        }
        val exitCode = stdout.readLine().trim().toIntOrNull() ?: -1
        return ShellResult(out, errors.get().toString(Charsets.UTF_8), exitCode)
    }

    /**
     * Turns this shell into [command] for good and returns the process, for output that is read while it runs. The
     * first line of stderr is the process id, kept to end it later: this app may not signal a root process
     */
    fun become(command: String, killer: (String) -> Unit): Process {
        stdin.write("echo \$\$ >&2; exec sh -c ${shellQuote(command)} </dev/null\n".toByteArray())
        stdin.flush()
        val pid = stderr.readLine().trim().toIntOrNull()
        return RootStream(process, stdout, stderr, pid, killer)
    }

    fun close() {
        // Closing the pipes ends the shell even where this app may not signal it
        quietly { stdin.close() }
        quietly { stdout.close() }
        quietly { stderr.close() }
        quietly { process.destroy() }
    }
}

/** A root process that is stopped by a second root shell, see [RootSession.become]. */
private class RootStream(
    private val process: Process,
    private val stdout: InputStream,
    private val stderr: InputStream,
    private val pid: Int?,
    private val killer: (String) -> Unit
) : Process() {
    override fun getOutputStream(): OutputStream = process.outputStream
    override fun getInputStream(): InputStream = stdout
    override fun getErrorStream(): InputStream = stderr
    override fun waitFor(): Int = process.waitFor()
    override fun exitValue(): Int = process.exitValue()
    override fun destroy() {
        val running = process.isAlive
        if (running && pid != null) killer("pkill -P $pid; kill $pid")
        quietly { process.outputStream.close() }
        quietly { process.destroy() }
    }
}

/**
 * Open root shells that are waiting for work. Commands that overlap each get their own shell, and [keep] of them stay
 * open afterwards
 */
internal class RootSessionPool(private val keep: Int = 2, private val launch: () -> Process) {
    private val io: ExecutorService = Executors.newCachedThreadPool { task ->
        Thread(task, "root-shell").apply { isDaemon = true }
    }
    private val idle = ArrayDeque<RootSession>()

    /** Wraps a shell that somebody else started. */
    fun session(process: Process): RootSession = RootSession(process, io)

    /** Opens a shell and checks that it is root. Throws [RootOpenException] with the reason when it is not. */
    fun open(timeoutMs: Long): RootSession {
        val process = try {
            launch()
        } catch (e: IOException) {
            throw RootOpenException(RootFailure.NotFound, e)
        }
        val session = session(process)
        if (!session.handshake(timeoutMs)) {
            session.close()
            throw RootOpenException(RootFailure.Denied)
        }
        return session
    }

    fun giveBack(session: RootSession) {
        val kept = session.isAlive() && synchronized(idle) {
            (idle.size < keep).also { room -> if (room) idle.addLast(session) }
        }
        if (!kept) session.close()
    }

    private fun take(timeoutMs: Long): RootSession {
        while (true) {
            val waiting = synchronized(idle) { idle.removeLastOrNull() } ?: return open(timeoutMs)
            if (waiting.isAlive()) return waiting
            waiting.close()
        }
    }

    /** Blocking. */
    fun run(command: String, timeoutMs: Long, maxBytes: Int = Int.MAX_VALUE): ShellResult {
        val session = take(timeoutMs)
        return try {
            val result = session.run(command, maxBytes)
            if (!result.overflow) giveBack(session)
            result
        } catch (t: Throwable) {
            session.close()
            throw t
        }
    }

    /** Blocking until the process runs. */
    fun stream(command: String, timeoutMs: Long): Process {
        val session = take(timeoutMs)
        return try {
            session.become(command) { kill -> io.execute { quietly { run(kill, timeoutMs) } } }
        } catch (t: Throwable) {
            session.close()
            throw t
        }
    }

    fun closeAll() {
        val all = synchronized(idle) { idle.toList().also { idle.clear() } }
        all.forEach { it.close() }
    }
}

/**
 * Wraps [script] so that it keeps running after this app is force-stopped: Android ends everything in the app's control
 * group, so the script first leaves it
 */
internal fun detachedScript(script: String): String {
    val leaveGroup = "for g in /sys/fs/cgroup /acct /dev/cg2_bpf /dev/memcg/apps; do " +
        "[ -w \$g/cgroup.procs ] && echo \$\$ > \$g/cgroup.procs; done 2>/dev/null"
    return "setsid sh -c ${shellQuote("$leaveGroup; $script")} </dev/null >/dev/null 2>&1 &"
}

internal fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

private fun InputStream.readLine(): String {
    val line = java.io.ByteArrayOutputStream()
    while (true) {
        val next = read()
        if (next < 0) throw IOException("root shell ended")
        if (next == '\n'.code) return line.toString(Charsets.UTF_8.name())
        line.write(next)
    }
}

/**
 * Reads up to [mark] and drops the mark itself. False when more than [maxBytes] came first, then only those are
 * returned. It never reads past the mark, so what follows is left for the next reader
 */
private fun InputStream.readUntil(mark: ByteArray, maxBytes: Int): Pair<ByteArray, Boolean> {
    var data = ByteArray(8 * 1024)
    var size = 0
    while (true) {
        if (size == data.size) data = data.copyOf(size * 2)
        val read = read(data, size, minOf(data.size - size, missingOf(mark, data, size)))
        if (read < 0) throw IOException("root shell ended")
        size += read
        if (endsWith(data, size, mark)) {
            val length = size - mark.size
            return if (length > maxBytes) data.copyOf(maxBytes) to false else data.copyOf(length) to true
        }
        if (size - mark.size > maxBytes) return data.copyOf(maxBytes) to false
    }
}

/** How many more bytes are needed at least to complete [mark], given the end of [data]. */
private fun missingOf(mark: ByteArray, data: ByteArray, size: Int): Int {
    var matched = minOf(size, mark.size - 1)
    while (matched > 0) {
        var same = true
        for (i in 0 until matched) {
            if (data[size - matched + i] != mark[i]) {
                same = false
                break
            }
        }
        if (same) break
        matched--
    }
    return mark.size - matched
}

private fun endsWith(data: ByteArray, size: Int, mark: ByteArray): Boolean {
    if (size < mark.size) return false
    for (i in mark.indices) if (data[size - mark.size + i] != mark[i]) return false
    return true
}
