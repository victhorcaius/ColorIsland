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
import java.io.DataOutputStream
import java.io.File
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import java.security.Security
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import org.conscrypt.Conscrypt
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class AdbPairingTest {
    private val before = AdbPairing.exporter

    @Before fun conscrypt() {
        Security.insertProviderAt(Conscrypt.newProvider(), 1)
        AdbPairing.exporter = { socket, label, size -> Conscrypt.exportKeyingMaterial(socket, label, null, size) }
    }

    @After fun back() {
        AdbPairing.exporter = before
        Security.removeProvider("Conscrypt")
    }

    /** The phone's end of the pairing: the same steps with the roles changed. Gives what it learned about the other side. */
    private class Phone(private val code: String) {
        private val key = AdbKey(AdbKey.make())
        private val door: SSLServerSocket
        val port: Int get() = door.localPort
        val learned = CompletableFuture<ByteArray?>()

        init {
            val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
            val secret = AdbKey::class.java.getDeclaredField("secret").apply { isAccessible = true }.get(key) as java.security.PrivateKey
            store.setKeyEntry("k", secret, CharArray(0), arrayOf(key.certificate))
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
            val anybody = AdbKey::class.java.declaredClasses.first { it.simpleName == "Anybody" }.getDeclaredConstructor()
                .apply { isAccessible = true }.newInstance() as TrustManager
            val tls = SSLContext.getInstance("TLSv1.3").apply { init(keys.keyManagers, arrayOf(anybody), null) }
            door = tls.serverSocketFactory.createServerSocket(0, 1, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
            door.needClientAuth = true
            Thread {
                try {
                    (door.accept() as SSLSocket).use { learned.complete(serve(it)) }
                } catch (e: Exception) {
                    learned.completeExceptionally(e)
                }
            }.apply { isDaemon = true }.start()
        }

        private fun serve(socket: SSLSocket): ByteArray? {
            socket.startHandshake()
            val input = DataInputStream(socket.inputStream)
            val output = DataOutputStream(socket.outputStream)
            fun send(type: Int, data: ByteArray) {
                output.write(byteArrayOf(1, type.toByte()))
                output.writeInt(data.size)
                output.write(data)
                output.flush()
            }
            fun receive(type: Int): ByteArray {
                assertEquals(1, input.readByte().toInt())
                assertEquals(type, input.readByte().toInt())
                return ByteArray(input.readInt()).also(input::readFully)
            }
            val exchange = Spake2(code.toByteArray() + Conscrypt.exportKeyingMaterial(socket, "adb-label\u0000", null, 64), client = false)
            send(0, exchange.message)
            val sealed = AdbPairing.Sealed(exchange.key(receive(0))!!)
            val theirs = sealed.open(receive(1)) ?: return null
            send(1, sealed.seal(byteArrayOf(1) + "adb-1234-abcdef".toByteArray().copyOf(8191)))
            return theirs
        }
    }

    @Test fun bothSidesAgree() {
        val bond = ByteArray(70) { it.toByte() }
        val a = Spake2(bond, client = true)
        val b = Spake2(bond, client = false)
        assertArrayEquals(a.key(b.message), b.key(a.message))
        val c = Spake2(bond + 1, client = false)
        assertTrue(!a.key(c.message).contentEquals(c.key(a.message)))
        assertNull(a.key(ByteArray(5)))
    }

    @Test fun phoneLearnsTheKey() {
        val phone = Phone("123456")
        val key = AdbKey(AdbKey.make())
        AdbPairing.pair(phone.port, "123456", key)
        val info = phone.learned.get(10, TimeUnit.SECONDS)!!
        assertEquals(8192, info.size)
        checkPublicKey(info, key)
    }

    @Test fun wrongCodeIsToldApart() {
        val phone = Phone("123456")
        assertThrows(WrongCode::class.java) { AdbPairing.pair(phone.port, "654321", AdbKey(AdbKey.make())) }
    }

    /** What the phone keeps has to be the key in the certificate the app shows later. */
    private fun checkPublicKey(info: ByteArray, key: AdbKey) {
        assertEquals(0, info[0].toInt())
        val text = String(info, 1, info.size - 1).substringBefore('\u0000')
        val b = ByteBuffer.wrap(Base64.getDecoder().decode(text.substringBefore(' '))).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(524, b.capacity())
        assertEquals(64, b.int)
        b.int
        val n = ByteArray(256).also { b.get(it) }
        assertEquals((key.certificate.publicKey as java.security.interfaces.RSAPublicKey).modulus, java.math.BigInteger(1, n.reversedArray()))
        b.position(b.position() + 256)
        assertEquals(65537, b.int)
        key.certificate.verify(key.certificate.publicKey)
    }

    /** The adb of the Android SDK itself pairs with the phone made above, if there is one. */
    @Test fun realAdbUnderstandsIt() {
        val adb = System.getenv("ADB_BIN")?.let(::File)
        assumeTrue(adb?.canExecute() == true)
        val phone = Phone("424242")
        val said = ProcessBuilder(adb!!.path, "pair", "127.0.0.1:${phone.port}", "424242").redirectErrorStream(true).start()
            .inputStream.bufferedReader().readText()
        val info = phone.learned.get(20, TimeUnit.SECONDS)
        assertTrue(said, said.contains("Successfully paired"))
        assertEquals(0, info!![0].toInt())
        assertTrue(String(info, 1, 700).contains("QAAA"))
    }
}
