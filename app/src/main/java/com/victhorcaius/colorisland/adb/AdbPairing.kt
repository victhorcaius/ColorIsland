/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.adb

import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket

/** The six digits were not the ones on the screen. */
class WrongCode : IOException("wrong pairing code")

/** Makes the app's key known to the debugging service of this phone, as "adb pair" does it from a computer. */
internal object AdbPairing {
    private const val VERSION: Byte = 1
    private const val TYPE_MESSAGE: Byte = 0
    private const val TYPE_KEY: Byte = 1
    private const val KEY_SIZE = 8192
    private const val LABEL = "adb-label\u0000"
    private const val TIMEOUT_MS = 12_000

    /** Something both ends of one TLS connection know and nobody else. Android has it, but does not offer it to apps. */
    var exporter: (SSLSocket, String, Int) -> ByteArray = { socket, label, size ->
        Class.forName("com.android.org.conscrypt.Conscrypt")
            .getMethod("exportKeyingMaterial", SSLSocket::class.java, String::class.java, ByteArray::class.java, Int::class.javaPrimitiveType)
            .invoke(null, socket, label, null, size) as ByteArray
    }

    /** Blocking. Returns when the phone has taken the key, and throws in every other case. */
    fun pair(port: Int, code: String, key: AdbKey, host: String = LOOPBACK) {
        Socket().use { plain ->
            plain.connect(InetSocketAddress(host, port), TIMEOUT_MS)
            plain.soTimeout = TIMEOUT_MS
            plain.tcpNoDelay = true
            val tls = key.tls.socketFactory.createSocket(plain, host, port, true) as SSLSocket
            tls.startHandshake()
            val input = DataInputStream(tls.inputStream)
            // The code alone would be easy to try out. With this it is good for one connection only.
            val exchange = Spake2(code.toByteArray() + exporter(tls, LABEL, 64), client = true)
            send(tls, TYPE_MESSAGE, exchange.message)
            val shared = exchange.key(receive(input, TYPE_MESSAGE)) ?: throw IOException("no key exchange")
            val cipher = Sealed(shared)
            send(tls, TYPE_KEY, cipher.seal(byteArrayOf(0) + key.line.copyOf(KEY_SIZE - 1)))
            // With a wrong code the phone cannot read this and hangs up, or sends what we cannot read
            val answer = try {
                receive(input, TYPE_KEY)
            } catch (e: IOException) {
                throw WrongCode()
            }
            if (cipher.open(answer)?.size != KEY_SIZE) throw WrongCode()
        }
    }

    private fun send(to: SSLSocket, type: Byte, data: ByteArray) {
        val head = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN).put(VERSION).put(type).putInt(data.size).array()
        to.outputStream.write(head + data)
        to.outputStream.flush()
    }

    private fun receive(from: DataInputStream, type: Byte): ByteArray {
        val version = from.readByte()
        val got = from.readByte()
        val size = from.readInt()
        if (version != VERSION || got != type || size !in 1..KEY_SIZE * 2) throw IOException("not a pairing service")
        return ByteArray(size).also(from::readFully)
    }

    /** Each message is sealed with the next number. */
    internal class Sealed(shared: ByteArray) {
        private val key = SecretKeySpec(hkdf(shared, "adb pairing_auth aes-128-gcm key".toByteArray(), 16), "AES")
        private var sent = 0L
        private var read = 0L

        fun seal(data: ByteArray): ByteArray = cipher(Cipher.ENCRYPT_MODE, sent++).doFinal(data)

        fun open(data: ByteArray): ByteArray? = try {
            cipher(Cipher.DECRYPT_MODE, read).doFinal(data).also { read++ }
        } catch (e: java.security.GeneralSecurityException) {
            null
        }

        private fun cipher(mode: Int, number: Long): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            val nonce = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putLong(number).array()
            init(mode, key, GCMParameterSpec(128, nonce))
        }

        private fun hkdf(from: ByteArray, info: ByteArray, size: Int): ByteArray {
            fun mac(key: ByteArray, data: ByteArray) = Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(key, "HmacSHA256"))
                doFinal(data)
            }
            return mac(mac(ByteArray(32), from), info + 1).copyOf(size)
        }
    }
}

internal const val LOOPBACK = "127.0.0.1"
