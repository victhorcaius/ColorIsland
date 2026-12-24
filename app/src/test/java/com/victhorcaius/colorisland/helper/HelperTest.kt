/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.helper

import java.io.IOException
import java.net.ServerSocket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** App and helper talk to each other here as they do on the phone, only without the shell's rights. */
class HelperTest {
    private val secret = ByteArray(32) { (it * 7).toByte() }

    private fun helper(): HelperClient {
        val port = ServerSocket(0).use { it.localPort }
        Thread { HelperMain.main(arrayOf("$port", HelperClient.hex(secret), "42", "x.y")) }.apply { isDaemon = true }.start()
        val client = HelperClient(port, secret)
        repeat(50) {
            try {
                client.version()
                return client
            } catch (e: IOException) {
                Thread.sleep(50)
            }
        }
        throw AssertionError("helper does not answer")
    }

    @Test
    fun `runs what it is asked and nobody else gets in`() {
        val client = helper()
        assertEquals(42, client.version())
        val good = client.run("printf 'a b'; printf wrong >&2; exit 3", 100)
        assertEquals(3, good.exitCode)
        assertArrayEquals("a b".toByteArray(), good.stdout)
        assertEquals("wrong", good.stderr)
        assertFalse(good.overflow)
        val much = client.run("yes | head -c 100000", 1000)
        assertTrue(much.overflow)
        assertEquals(1000, much.stdout.size)
        assertThrows(IOException::class.java) { HelperClient(client.port, ByteArray(32)).version() }
        assertEquals("still there", 42, client.version())
    }

    @Test
    fun `the command that starts it carries everything`() {
        val command = HelperClient.startCommand("/data/app/it's/base.apk", 20_001, secret, 7, "x.y")
        assertTrue(command.contains("CLASSPATH='/data/app/it'\\''s/base.apk' setsid"))
        assertTrue(command.contains("com.victhorcaius.colorisland.helper.HelperMain 20001 ${HelperClient.hex(secret)} 7 x.y"))
        assertTrue(command.contains("echo \$\$ > \$g/cgroup.procs"))
    }
}
