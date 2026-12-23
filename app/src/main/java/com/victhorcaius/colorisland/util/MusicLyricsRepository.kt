/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import android.util.LruCache
import com.victhorcaius.colorisland.BuildConfig
import com.victhorcaius.colorisland.model.LyricLine
import com.victhorcaius.colorisland.model.MusicLyricsMatcher
import com.victhorcaius.colorisland.model.SongGuess
import com.victhorcaius.colorisland.model.TrackLyricsQuery
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Fetches and caches time-synced LRC lyrics from LRCLIB for the active media track.
 */
object MusicLyricsRepository {
    private const val TAG = "MusicLyricsRepository"
    private const val BASE_URL = "https://lrclib.net/api"
    private const val TIMEOUT_MS = 8_000
    private const val CACHE_SIZE = 40
    private val USER_AGENT = "ColorIsland/${BuildConfig.VERSION_NAME}"

    private data class CacheEntry(val lines: List<LyricLine>?)

    private sealed interface FetchOutcome {
        data class Synced(val lines: List<LyricLine>) : FetchOutcome
        data object DefinitiveMiss : FetchOutcome
        data object TransientError : FetchOutcome
    }

    private val cache = LruCache<String, CacheEntry>(CACHE_SIZE)
    private val cacheLock = Any()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<List<LyricLine>?>>()

    fun cached(query: TrackLyricsQuery?): List<LyricLine>? {
        query ?: return null
        return synchronized(cacheLock) { cache.get(query.cacheKey) }?.lines
    }

    /** Whether the answer for this song is known, also when there are no words to it. */
    fun settled(query: TrackLyricsQuery?): Boolean = query == null || synchronized(cacheLock) { cache.get(query.cacheKey) } != null

    suspend fun getSyncedLyrics(query: TrackLyricsQuery?, networkAllowed: Boolean): List<LyricLine>? {
        if (query == null) return null
        synchronized(cacheLock) { cache.get(query.cacheKey) }?.let { return it.lines }
        if (!networkAllowed) return null

        val key = query.cacheKey
        val created = CompletableDeferred<List<LyricLine>?>()
        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null) return existing.await()

        var resolved: List<LyricLine>? = null
        try {
            resolved = withContext(Dispatchers.IO) {
                val outcome = runSuspendCatchingLogged(TAG, "Music lyrics fetch failed") {
                    fetchFromNetwork(query)
                } ?: FetchOutcome.TransientError
                when (outcome) {
                    is FetchOutcome.Synced -> {
                        synchronized(cacheLock) { cache.put(key, CacheEntry(outcome.lines)) }
                        outcome.lines
                    }
                    FetchOutcome.DefinitiveMiss -> {
                        synchronized(cacheLock) { cache.put(key, CacheEntry(null)) }
                        null
                    }
                    FetchOutcome.TransientError -> null
                }
            }
            return resolved
        } finally {
            inFlight.remove(key, created)
            created.complete(resolved)
        }
    }

    private suspend fun fetchFromNetwork(query: TrackLyricsQuery): FetchOutcome {
        var refused = false
        // The name of a video is nobody's title as it stands
        if (!SongGuess.isVideo(query.title)) {
            coroutineContext.ensureActive()
            val exact = httpGet(buildExactUrl(query))
            if (exact is HttpResult.Success) {
                val obj = quietly { JSONObject(exact.body) }
                if (obj?.optBoolean("instrumental", false) == true) {
                    return FetchOutcome.DefinitiveMiss
                }
                MusicLyricsMatcher.parseSingleResponse(exact.body)?.let { return FetchOutcome.Synced(it) }
            } else if (exact is HttpResult.Error && exact.transient) {
                return FetchOutcome.TransientError
            }

            coroutineContext.ensureActive()
            when (val search = httpGet(buildSearchUrl(query.cleanTitle, query.primaryArtist))) {
                is HttpResult.Success -> MusicLyricsMatcher.pickBestCandidate(search.body, query)?.let { return FetchOutcome.Synced(it) }
                is HttpResult.Error -> refused = search.transient
            }
        }
        for (words in SongGuess.searches(query.title, query.artist)) {
            coroutineContext.ensureActive()
            when (val found = httpGet("$BASE_URL/search?q=${encode(words)}")) {
                is HttpResult.Success ->
                    SongGuess.pick(found.body, query.title, query.artist, query.durationSec)?.let { return FetchOutcome.Synced(it) }
                is HttpResult.Error -> refused = refused || found.transient
            }
        }
        return if (refused) FetchOutcome.TransientError else FetchOutcome.DefinitiveMiss
    }

    private fun buildExactUrl(query: TrackLyricsQuery): String {
        val params = buildList {
            add("track_name=${encode(query.title)}")
            add("artist_name=${encode(query.artist)}")
            query.album?.takeIf { it.isNotBlank() }?.let { add("album_name=${encode(it)}") }
            query.durationSec?.takeIf { it > 0 }?.let { add("duration=$it") }
        }
        return "$BASE_URL/get?${params.joinToString("&")}"
    }

    private fun buildSearchUrl(title: String, artist: String): String =
        "$BASE_URL/search?track_name=${encode(title)}&artist_name=${encode(artist)}"

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private sealed interface HttpResult {
        data class Success(val body: String) : HttpResult
        data class Error(val transient: Boolean) : HttpResult
    }

    private fun httpGet(address: String): HttpResult {
        val conn = (URL(address).openConnection() as? HttpURLConnection)
            ?: return HttpResult.Error(transient = true)
        return try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val code = conn.responseCode
            when {
                code == 200 -> HttpResult.Success(conn.inputStream.bufferedReader().use { it.readText() })
                code in 400..499 && code != 408 && code != 429 -> HttpResult.Error(transient = false)
                else -> HttpResult.Error(transient = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogRecorder.w(TAG, "Lyrics lookup failed: ${e.javaClass.simpleName}")
            HttpResult.Error(transient = true)
        } finally {
            conn.disconnect()
        }
    }
}
