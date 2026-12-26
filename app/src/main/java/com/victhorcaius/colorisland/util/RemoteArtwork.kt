/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * A cover that a player gives only as an address. SoundCloud does this: its session has no picture, just the link to one
 * on its own image servers. Only those servers are asked, over HTTPS, a few seconds at most, and a picture that is
 * too big is refused. The result is kept for a while, so that the same song does not ask twice.
 */
object RemoteArtwork {
    private const val TIMEOUT_MS = 5_000
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_SIDE_PX = 500
    private const val KEEP = 8

    private val keys = listOf(
        MediaMetadata.METADATA_KEY_ART_URI,
        MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
        MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
    )

    private val cache = Collections.synchronizedMap(object : LinkedHashMap<String, Bitmap>(KEEP, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > KEEP
    })

    /** Who waits for an address that is being fetched, and when an address could not be had. */
    private val waiting = HashMap<String, MutableList<(Bitmap) -> Unit>>()
    private val failed = HashMap<String, Long>()
    private const val RETRY_AFTER_NS = 60_000_000_000L

    /** Gets the picture itself; tests put their own here. */
    internal var fetch: (String) -> Bitmap? = { address -> candidates(address).firstNotNullOfOrNull(::download) }

    private val worker by lazy { Executors.newSingleThreadExecutor { Thread(it, "artwork").apply { isDaemon = true } } }

    /** The address of a cover the session gives, when it is one this app fetches. */
    fun addressOf(metadata: MediaMetadata?): String? =
        keys.firstNotNullOfOrNull { key -> metadata?.getString(key)?.takeIf(::allowed) }

    /** Only SoundCloud's image servers, over HTTPS. */
    fun allowed(address: String): Boolean {
        val url = runCatching { URL(address) }.getOrNull() ?: return false
        val host = url.host.orEmpty().lowercase()
        return url.protocol == "https" && (host == "sndcdn.com" || host.endsWith(".sndcdn.com"))
    }

    /** A picture that was fetched before, or null. Never waits for the network. */
    fun cached(address: String): Bitmap? = cache[address]

    /**
     * Fetches the picture on a thread of its own and then tells [then] about it, unless it is known already. Asking again
     * while it is on its way downloads nothing more, and an address that failed is left alone for a minute.
     */
    fun load(address: String, then: (Bitmap) -> Unit) {
        cached(address)?.let { return then(it) }
        synchronized(waiting) {
            waiting[address]?.let {
                it.add(then)
                return
            }
            val failedAt = failed[address]
            if (failedAt != null && System.nanoTime() - failedAt < RETRY_AFTER_NS) return
            waiting[address] = mutableListOf(then)
        }
        worker.execute {
            val bitmap = runCatching { fetch(address) }.getOrNull()
            val listeners = synchronized(waiting) {
                if (bitmap == null) failed[address] = System.nanoTime()
                else {
                    failed.remove(address)
                    cache[address] = bitmap
                }
                waiting.remove(address).orEmpty()
            }
            if (bitmap != null) listeners.forEach { it(bitmap) }
        }
    }

    /** SoundCloud has a bigger size in the address itself; the address as it is comes second. */
    internal fun candidates(address: String): List<String> =
        if ("-large." in address) listOf(address.replace("-large.", "-t500x500."), address) else listOf(address)

    private fun download(address: String): Bitmap? {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = false
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val bytes = connection.inputStream.use { readAtMost(it, MAX_BYTES) } ?: return null
            decode(bytes)
        } finally {
            connection.disconnect()
        }
    }

    private fun readAtMost(stream: java.io.InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            if (out.size() + read > limit) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}
