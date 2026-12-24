/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.helper

import com.victhorcaius.colorisland.util.shellQuote
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom

/** The app's side of the line to [HelperMain]. Everything in here blocks. */
internal class HelperClient(val port: Int, private val secret: ByteArray) {
    class Output(val exitCode: Int, val stdout: ByteArray, val stderr: String, val overflow: Boolean)

    /** An open line after both sides have shown who they are. */
    class Line(private val socket: Socket, val input: DataInputStream, val output: DataOutputStream, val version: Int) : Closeable {
        override fun close() = try {
            socket.close()
        } catch (e: IOException) {
            // Closed is closed
        }
    }

    fun open(answerMs: Int = 0): Line {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress("127.0.0.1", port), CONNECT_MS)
            socket.tcpNoDelay = true
            socket.soTimeout = GREETING_MS
            val input = DataInputStream(socket.getInputStream())
            val output = DataOutputStream(socket.getOutputStream())
            if (input.readInt() != HelperMain.MAGIC) throw IOException("somebody else on this port")
            val theirs = ByteArray(32).also(input::readFully)
            val mine = ByteArray(32).also(SecureRandom()::nextBytes)
            output.write(mine + HelperMain.proof(secret, "app", theirs, mine))
            output.flush()
            val proof = ByteArray(32).also(input::readFully)
            if (!MessageDigest.isEqual(proof, HelperMain.proof(secret, "helper", mine, theirs))) throw IOException("not our helper")
            val version = input.readInt()
            socket.soTimeout = answerMs
            return Line(socket, input, output, version)
        } catch (e: Exception) {
            socket.close()
            throw e
        }
    }

    fun version(): Int = open().use { it.version }

    fun run(command: String, maxBytes: Int): Output = open(RUN_MS).use { line ->
        val text = command.toByteArray()
        line.output.run {
            write(HelperMain.RUN)
            writeInt(maxBytes)
            writeInt(text.size)
            write(text)
            flush()
        }
        val exit = line.input.readInt()
        val over = line.input.readBoolean()
        val out = ByteArray(line.input.readInt()).also(line.input::readFully)
        val err = ByteArray(line.input.readInt()).also(line.input::readFully)
        Output(exit, out, err.toString(Charsets.UTF_8), over)
    }

    /** Ends the helper, which runs [lastWill] before it goes. */
    fun quit(lastWill: String) = tell(HelperMain.QUIT, lastWill)

    /** What the helper is to run when it finds that the app is no longer there. */
    fun leaveWill(lastWill: String) = tell(HelperMain.LAST_WILL, lastWill)

    private fun tell(what: Int, text: String) = open().use {
        val bytes = text.toByteArray()
        it.output.write(what)
        it.output.writeInt(bytes.size)
        it.output.write(bytes)
        it.output.flush()
    }

    companion object {
        internal const val HOLD = HelperMain.HOLD
        private const val CONNECT_MS = 1_500
        private const val GREETING_MS = 5_000

        /** Translating the whole app takes a while. */
        private const val RUN_MS = 300_000

        fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

        /**
         * Starts [HelperMain] from the app's own file so that it outlives the shell that does it: out of the group of processes
         * that ends with the debugging service where the phone allows that, and in a session of its own.
         */
        fun startCommand(apk: String, port: Int, secret: ByteArray, version: Int, packageName: String): String =
            "for g in /acct /dev/cg2_bpf /sys/fs/cgroup; do { echo \$\$ > \$g/cgroup.procs; } 2>/dev/null; done; " +
                "CLASSPATH=${shellQuote(apk)} setsid nohup app_process /system/bin --nice-name=colorisland_helper " +
                "${HelperMain::class.java.name} $port ${hex(secret)} $version $packageName </dev/null >/dev/null 2>&1 & sleep 0.3; echo started"
    }
}
