/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.adb

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.net.ssl.SSLSocket

/** The phone does not know the app's key (any more): it has to be paired again. */
class NotPaired : IOException("the debugging service does not know this app")

/** A line to the debugging service of this phone, just long enough to have one command run by the shell. */
internal class AdbConnection(private val key: AdbKey) : Closeable {
    private var socket: Socket = Socket()
    private lateinit var input: DataInputStream
    private lateinit var output: OutputStream
    private var streams = 0

    /** Blocking. */
    fun connect(port: Int, host: String = LOOPBACK, timeoutMs: Int = TIMEOUT_MS) {
        val plain = socket
        plain.connect(InetSocketAddress(host, port), timeoutMs)
        plain.soTimeout = timeoutMs
        plain.tcpNoDelay = true
        use(plain)
        send(CNXN, VERSION, MAX_DATA, "host::\u0000".toByteArray())
        var answer = receive()
        if (answer.command == STLS) {
            send(STLS, STLS_VERSION, 0)
            val tls = key.tls.socketFactory.createSocket(plain, host, port, true) as SSLSocket
            socket = tls
            // In TLS 1.3 a refused key shows only when something is read
            try {
                tls.startHandshake()
                use(tls)
                answer = receive()
            } catch (e: IOException) {
                throw NotPaired().apply { initCause(e) }
            }
        }
        if (answer.command == AUTH) throw NotPaired()
        if (answer.command != CNXN) throw IOException("no answer from the debugging service")
        // A command may take its time
        plain.soTimeout = TIMEOUT_MS
    }

    private fun use(s: Socket) {
        input = DataInputStream(s.getInputStream().buffered())
        output = s.getOutputStream()
    }

    /** Blocking. What the command wrote; ends with it. */
    fun shell(command: String): String {
        val mine = ++streams
        send(OPEN, mine, 0, "shell:$command\u0000".toByteArray())
        val out = ByteArrayOutputStream()
        while (true) {
            val m = receive()
            if (m.arg1 != mine) continue
            when (m.command) {
                WRTE -> {
                    out.write(m.data)
                    send(OKAY, mine, m.arg0)
                }
                CLSE -> {
                    send(CLSE, mine, m.arg0)
                    return out.toString("UTF-8")
                }
                else -> Unit
            }
        }
    }

    private class Message(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private fun send(command: Int, arg0: Int, arg1: Int, data: ByteArray = ByteArray(0)) {
        val m = ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command).putInt(arg0).putInt(arg1).putInt(data.size).putInt(data.sumOf { it.toInt() and 0xFF }).putInt(command.inv()).put(data)
        output.write(m.array())
        output.flush()
    }

    private fun receive(): Message {
        val head = ByteArray(24).also(input::readFully)
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val command = b.int
        val arg0 = b.int
        val arg1 = b.int
        val size = b.int
        b.int
        if (b.int != command.inv() || size !in 0..MAX_DATA) throw IOException("not the debugging service")
        return Message(command, arg0, arg1, ByteArray(size).also(input::readFully))
    }

    override fun close() {
        try {
            socket.close()
        } catch (e: IOException) {
            // Gone is gone
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val VERSION = 0x01000000
        const val STLS_VERSION = 0x01000000
        const val MAX_DATA = 256 * 1024
        const val CNXN = 0x4e584e43
        const val AUTH = 0x48545541
        const val OPEN = 0x4e45504f
        const val OKAY = 0x59414b4f
        const val CLSE = 0x45534c43
        const val WRTE = 0x45545257
        const val STLS = 0x534c5453
    }
}
