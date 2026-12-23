/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * This file was added in the unofficial "Root" edition (22 Dec 2026). It is not part of the original project.
 */

package com.victhorcaius.colorisland.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Runs against a real `sh` that answers "0" to `id -u`, which is all a root shell is from this side. */
class RootSessionsTest {
    private val launched = AtomicInteger()
    private val shells = java.util.Collections.synchronizedList(ArrayList<Process>())

    private fun shell(uid: Int = 0): Process {
        launched.incrementAndGet()
        val bin = File.createTempFile("smart", "bin").apply { delete(); mkdirs(); deleteOnExit() }
        File(bin, "id").apply { writeText("#!/bin/sh\necho $uid\n"); setExecutable(true) }
        return ProcessBuilder("sh").apply {
            environment()["PATH"] = "${bin.path}:${System.getenv("PATH")}"
        }.start().also { shells.add(it) }
    }

    private fun pool(keep: Int = 2) = RootSessionPool(keep) { shell() }

    private fun RootSessionPool.text(command: String) = run(command, WAIT).stdout.toString(Charsets.UTF_8)

    @Test
    fun outputErrorsAndExitCodeStayApart() {
        val result = pool().run("echo out; echo err >&2; exit 7", WAIT)
        assertEquals("out\n", result.stdout.toString(Charsets.UTF_8))
        assertEquals("err\n", result.stderr)
        assertEquals(7, result.exitCode)
    }

    @Test
    fun oneShellServesManyCommands() {
        val pool = pool()
        repeat(40) { assertEquals("$it", pool.text("printf $it")) }
        assertEquals(1, launched.get())
    }

    @Test
    fun aCommandCannotBreakTheShell() {
        val pool = pool()
        assertEquals(3, pool.run("exit 3", WAIT).exitCode)
        assertTrue(pool.run("if then (", WAIT).exitCode != 0)
        assertEquals("", pool.text("cat"))
        assertEquals("it's \"\$HOME\" \\n", pool.text("printf %s 'it'\\''s \"\$HOME\" \\n'"))
        assertEquals("a\nb\n", pool.text("echo a\necho b"))
        assertEquals("fine", pool.text("printf fine"))
        assertEquals(1, launched.get())
    }

    @Test
    fun bytesComeThroughUnchanged() {
        val data = ByteArray(3_000_000) { (it * 31 + it / 7).toByte() }
        val file = File.createTempFile("smart", "bin").apply { writeBytes(data); deleteOnExit() }
        val pool = pool()
        val started = System.nanoTime()
        assertArrayEquals(data, pool.run("cat ${file.path}", WAIT).stdout)
        val ms = (System.nanoTime() - started) / 1_000_000
        println("3 MB in $ms ms")
        assertTrue("took $ms ms", ms < 3_000)
        // Text that looks like the start of the mark must not confuse the reader
        assertEquals("\nSI-\n\nSI-\nSI\n", pool.text("printf '\\nSI-\\n\\nSI-\\nSI\\n'"))
        assertEquals("", pool.text("true"))
        assertEquals("\n\n", pool.text("echo; echo"))
    }

    @Test
    fun tooMuchOutputIsCutAndTheNextCommandStillWorks() {
        val pool = pool()
        val result = pool.run("yes 0123456789 | head -c 500000", WAIT, maxBytes = 1000)
        assertTrue(result.overflow)
        assertEquals(1000, result.stdout.size)
        assertEquals("next", pool.text("printf next"))
        assertFalse(pool.run("printf 12345", WAIT, maxBytes = 5).overflow)
        assertTrue(pool.run("printf 123456", WAIT, maxBytes = 5).overflow)
    }

    @Test
    fun overlappingCommandsGetTheirOwnShell() {
        val pool = pool()
        val workers = Executors.newFixedThreadPool(6)
        val answers = (1..30).map { n -> workers.submit(Callable { pool.text("sleep 0.0$n; printf $n") to "$n" }) }
        answers.forEach { val (got, expected) = it.get(20, TimeUnit.SECONDS); assertEquals(expected, got) }
        workers.shutdown()
        assertTrue("${launched.get()} shells", launched.get() in 2..30)
        Thread.sleep(300)
        assertTrue("only two stay open", shells.count { it.isAlive } <= 2)
    }

    @Test
    fun aDeadShellIsReplaced() {
        val pool = pool()
        assertEquals("a", pool.text("printf a"))
        shells.single().destroyForcibly().waitFor()
        assertEquals("b", pool.text("printf b"))
        assertEquals(2, launched.get())
    }

    @Test
    fun aBackgroundCommandDoesNotHoldTheShell() {
        val started = System.nanoTime()
        pool().run("nohup sleep 5 >/dev/null 2>&1 &", WAIT)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 2_000)
    }

    @Test
    fun aStreamIsReadWhileItRunsAndEndsOnDestroy() {
        val pool = pool()
        val mark = File.createTempFile("smart", "stream").apply { deleteOnExit() }
        val process = pool.stream("echo first; while true; do echo tick; date +%N > ${mark.path}; sleep 0.05; done", WAIT)
        val reader = process.inputStream.bufferedReader()
        assertEquals("first", reader.readLine())
        assertEquals("tick", reader.readLine())
        process.destroy()
        Thread.sleep(700)
        val before = mark.readText()
        Thread.sleep(300)
        assertEquals("still running", before, mark.readText())
        assertEquals("ok", pool.text("printf ok"))
    }

    @Test
    fun reasonsForNoRoot() {
        assertEquals(RootFailure.NotFound, failure(RootSessionPool { throw IOException("no su") }))
        assertEquals(RootFailure.Denied, failure(RootSessionPool { ProcessBuilder("sh", "-c", "echo 'Permission denied' >&2; exit 13").start() }))
        assertEquals(RootFailure.Denied, failure(RootSessionPool { shell(uid = 10_123) }))
        assertEquals(RootFailure.TimedOut, failure(RootSessionPool { ProcessBuilder("sleep", "30").start() }, 300))
    }

    private fun failure(pool: RootSessionPool, timeoutMs: Long = WAIT): RootFailure? = try {
        pool.open(timeoutMs)
        fail("opened")
        null
    } catch (e: RootOpenException) {
        e.failure
    }

    @Test
    fun aDetachedScriptOutlivesTheShell() {
        val done = File.createTempFile("smart", "detached").apply { delete(); deleteOnExit() }
        val pool = pool()
        assertEquals(0, pool.run(detachedScript("sleep 0.5; echo 'it'\\''s done' > ${done.path}"), WAIT).exitCode)
        pool.closeAll()
        shells.forEach { it.destroyForcibly() }
        assertFalse(done.exists())
        Thread.sleep(1_200)
        assertEquals("it's done\n", done.readText())
    }

    private companion object {
        const val WAIT = 5_000L
    }
}
