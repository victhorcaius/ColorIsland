/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.adb

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The key exchange behind "Pair device with pairing code": both sides know a short code, nobody who only listens learns
 * anything about it. It has to agree to the bit with the one in BoringSSL (spake25519), which Android's debugging service uses.
 */
internal class Spake2(password: ByteArray, private val client: Boolean, random: SecureRandom = SecureRandom()) {
    private val passwordHash = sha512(password)
    private val passwordScalar: BigInteger
    private val secret: BigInteger

    /** What the other side has to get. */
    val message: ByteArray

    init {
        // A multiple of eight, so that nothing of the other point's small part is left later on
        secret = little(ByteArray(64).also(random::nextBytes)).mod(L).shiftLeft(3)
        var w = little(passwordHash).mod(L)
        // Adding the order changes nothing in the group and makes this one a multiple of eight, too
        for (bit in 0..2) if (w.testBit(bit)) w = w.add(L.shiftLeft(bit))
        passwordScalar = w
        message = (BASE * secret + (if (client) M else N) * w).encoded()
    }

    /** 64 bytes that only somebody with the same code can have, null when [theirs] is no message at all. */
    fun key(theirs: ByteArray): ByteArray? {
        if (theirs.size != 32) return null
        val masked = Point.decoded(theirs) ?: return null
        val shared = ((masked - (if (client) N else M) * passwordScalar) * secret).encoded()
        val sha = MessageDigest.getInstance("SHA-512")
        fun add(part: ByteArray) {
            for (i in 0 until 8) sha.update((part.size.toLong() ushr (8 * i)).toByte())
            sha.update(part)
        }
        add(CLIENT)
        add(SERVER)
        add(if (client) message else theirs)
        add(if (client) theirs else message)
        add(shared)
        add(passwordHash)
        return sha.digest()
    }

    /** A point of edwards25519 in extended coordinates. */
    private class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger) {
        operator fun plus(o: Point): Point {
            val a = ((y - x) * (o.y - o.x)).mod(P)
            val b = ((y + x) * (o.y + o.x)).mod(P)
            val c = (t * D2 * o.t).mod(P)
            val d = (z * o.z).shiftLeft(1).mod(P)
            val e = b - a
            val f = d - c
            val g = d + c
            val h = b + a
            return Point((e * f).mod(P), (g * h).mod(P), (f * g).mod(P), (e * h).mod(P))
        }

        operator fun minus(o: Point) = this + Point(P - o.x, o.y, o.z, P - o.t)

        operator fun times(n: BigInteger): Point {
            var sum = NOTHING
            for (i in n.bitLength() - 1 downTo 0) {
                sum += sum
                if (n.testBit(i)) sum += this
            }
            return sum
        }

        fun encoded(): ByteArray {
            val inverse = z.modInverse(P)
            val out = bytes((y * inverse).mod(P))
            if ((x * inverse).mod(P).testBit(0)) out[31] = (out[31].toInt() or 0x80).toByte()
            return out
        }

        companion object {
            fun decoded(from: ByteArray): Point? {
                val y = little(from).clearBit(255)
                if (y >= P) return null
                val yy = (y * y).mod(P)
                val xx = ((yy - BigInteger.ONE) * (D * yy + BigInteger.ONE).modInverse(P)).mod(P)
                var x = xx.modPow((P + BigInteger.valueOf(3)).shiftRight(3), P)
                if ((x * x - xx).mod(P).signum() != 0) x = (x * ROOT).mod(P)
                if ((x * x - xx).mod(P).signum() != 0) return null
                if (x.testBit(0) != (from[31].toInt() and 0x80 != 0)) x = (P - x).mod(P)
                return Point(x, y, BigInteger.ONE, (x * y).mod(P))
            }
        }
    }

    internal companion object {
        private val P: BigInteger = BigInteger.ONE.shiftLeft(255) - BigInteger.valueOf(19)

        /** How many points there are to choose from. */
        private val L: BigInteger = BigInteger.ONE.shiftLeft(252) + BigInteger("27742317777372353535851937790883648493")
        private val D: BigInteger = (BigInteger.valueOf(-121665) * BigInteger.valueOf(121666).modInverse(P)).mod(P)
        private val D2: BigInteger = D.shiftLeft(1).mod(P)

        /** The square root of -1. */
        private val ROOT: BigInteger = BigInteger.valueOf(2).modPow((P - BigInteger.ONE).shiftRight(2), P)
        private val NOTHING = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
        private val BASE = point("5866666666666666666666666666666666666666666666666666666666666666")

        /** Two points nobody knows a relation of, found by BoringSSL from the hash of a sentence. */
        private val M = point("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
        private val N = point("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")

        /** Names of the two sides, each with the zero at its end that they have in C. */
        private val CLIENT = "adb pair client\u0000".toByteArray()
        private val SERVER = "adb pair server\u0000".toByteArray()

        private fun point(hex: String): Point =
            requireNotNull(Point.decoded(ByteArray(32) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }))

        private fun sha512(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-512").digest(data)
        private fun little(data: ByteArray) = BigInteger(1, data.reversedArray())

        private fun bytes(n: BigInteger): ByteArray {
            val big = n.toByteArray()
            return ByteArray(32) { i -> if (i < big.size) big[big.size - 1 - i] else 0 }
        }
    }
}
