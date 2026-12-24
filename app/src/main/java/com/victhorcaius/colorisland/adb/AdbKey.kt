/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.adb

import android.annotation.SuppressLint
import android.content.Context
import com.victhorcaius.colorisland.util.quietly
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Principal
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509ExtendedTrustManager

/**
 * The key by which the debugging service of this phone knows the app again. It never leaves the phone: it lies in the app's
 * own folder, outside of every backup, and what it opens listens on this phone only.
 */
class AdbKey internal constructor(private val secret: RSAPrivateCrtKey) {
    private val open: PublicKey =
        KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(secret.modulus, secret.publicExponent))

    internal val certificate: X509Certificate = CertificateFactory.getInstance("X.509")
        .generateCertificate(ByteArrayInputStream(certificateOf(open, secret))) as X509Certificate

    /** The way adb writes a key down, with a name for the list of paired devices. */
    internal val line: ByteArray by lazy { Base64.getEncoder().encode(adbForm()) + " $NAME\u0000".toByteArray() }

    private fun adbForm(): ByteArray {
        val n = secret.modulus
        val word = BigInteger.ONE.shiftLeft(32)
        fun words(v: BigInteger) = v.toByteArray().let { big -> ByteArray(SIZE) { i -> if (i < big.size) big[big.size - 1 - i] else 0 } }
        return ByteBuffer.allocate(4 + 4 + SIZE + SIZE + 4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(SIZE / 4)
            .putInt(n.mod(word).modInverse(word).negate().toInt())
            .put(words(n))
            .put(words(BigInteger.ONE.shiftLeft(SIZE * 8).modPow(BigInteger.valueOf(2), n)))
            .putInt(secret.publicExponent.toInt())
            .array()
    }

    /** Shows this key, and takes any on the other side: that one is the phone itself and has none that could be checked. */
    internal val tls: SSLContext by lazy {
        SSLContext.getInstance("TLSv1.3").apply { init(arrayOf(Shown()), arrayOf(Anybody()), SecureRandom()) }
    }

    private inner class Shown : X509ExtendedKeyManager() {
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = NAME
        override fun chooseEngineClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, engine: SSLEngine?) = NAME
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?) = arrayOf(NAME)
        override fun getServerAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        override fun getCertificateChain(alias: String?) = arrayOf(certificate)
        override fun getPrivateKey(alias: String?): PrivateKey = secret
    }

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private class Anybody : X509ExtendedTrustManager() {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?) = Unit
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?, socket: Socket?) = Unit
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?, engine: SSLEngine?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?, socket: Socket?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?, engine: SSLEngine?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    companion object {
        private const val NAME = "ColorIsland"
        private const val SIZE = 2048 / 8

        /** The one that was made before, or a new one. */
        @Synchronized
        fun of(context: Context): AdbKey {
            val file = File(context.noBackupFilesDir, "adb_key")
            quietly { if (file.exists()) read(file.readBytes()) else null }?.let { return it }
            val fresh = make()
            file.writeBytes(fresh.encoded)
            return AdbKey(fresh)
        }

        internal fun make(): RSAPrivateCrtKey =
            KeyPairGenerator.getInstance("RSA").apply { initialize(SIZE * 8) }.generateKeyPair().private as RSAPrivateCrtKey

        internal fun read(bytes: ByteArray) =
            AdbKey(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes)) as RSAPrivateCrtKey)

        // ---- the smallest certificate there is, since TLS wants one

        private fun certificateOf(open: PublicKey, secret: PrivateKey): ByteArray {
            val rsaSha256 = seq(byteArrayOf(0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B), byteArrayOf(0x05, 0x00))
            val name = seq(der(0x31, seq(byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x03), der(0x0C, NAME.toByteArray()))))
            val body = seq(
                der(0xA0, byteArrayOf(0x02, 0x01, 0x02)), byteArrayOf(0x02, 0x01, 0x01), rsaSha256, name,
                seq(der(0x17, "700101000000Z".toByteArray()), der(0x17, "491231235959Z".toByteArray())), name, open.encoded
            )
            val signed = Signature.getInstance("SHA256withRSA").run {
                initSign(secret)
                update(body)
                sign()
            }
            return seq(body, rsaSha256, der(0x03, byteArrayOf(0), signed))
        }

        private fun seq(vararg parts: ByteArray) = der(0x30, *parts)

        private fun der(tag: Int, vararg parts: ByteArray): ByteArray {
            val size = parts.sumOf { it.size }
            val head = when {
                size < 0x80 -> byteArrayOf(tag.toByte(), size.toByte())
                size < 0x100 -> byteArrayOf(tag.toByte(), 0x81.toByte(), size.toByte())
                else -> byteArrayOf(tag.toByte(), 0x82.toByte(), (size shr 8).toByte(), size.toByte())
            }
            return parts.fold(head) { all, part -> all + part }
        }
    }
}
