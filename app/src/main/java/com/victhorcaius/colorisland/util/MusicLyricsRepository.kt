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
import com.victhorcaius.colorisland.model.WordLyrics
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Fetches and caches time-synced lyrics for the active media track: from lrcmux.dev with word times, from LRCLIB with line times.
 */
object MusicLyricsRepository {
    private const val TAG = "MusicLyricsRepository"
    private const val BASE_URL = "https://lrclib.net/api"

    /** Open to every app that says who it is (github.com/f1nniboy/lrcmux). */
    private const val WORDS_URL = "https://api.lrcmux.dev/get"
    private const val WORDS_WAIT_MS = 7_000L
    private const val TIMEOUT_MS = 8_000
    private const val CACHE_SIZE = 40
    private val USER_AGENT = "ColorIsland/${BuildConfig.VERSION_NAME} (https://github.com/victhorcaius/ColorIsland)"

    private data class CacheEntry(val lines: List<LyricLine>?)

    private sealed interface FetchOutcome {
        data class Synced(val lines: List<LyricLine>) : FetchOutcome
        data object DefinitiveMiss : FetchOutcome
        data object TransientError : FetchOutcome
    }

    private val cache = LruCache<String, CacheEntry>(CACHE_SIZE)
    private val cacheLock = Any()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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

    /** One source knows when each word is sung, the other one knows more songs. Both are asked at once. */
    private suspend fun fetchFromNetwork(query: TrackLyricsQuery): FetchOutcome {
        // Not children of this call: a request that hangs cannot be stopped, and nobody is to wait for it
        val words = background.async { runSuspendCatchingLogged(TAG, "No word times") { wordTimes(query) } }
        val lines = background.async { runSuspendCatchingLogged(TAG, "No line times") { lineTimes(query) } }
        withTimeoutOrNull(WORDS_WAIT_MS) { words.await() }?.let {
            lines.cancel()
            return FetchOutcome.Synced(it)
        }
        words.cancel()
        return lines.await() ?: FetchOutcome.TransientError
    }

    private suspend fun wordTimes(query: TrackLyricsQuery): List<LyricLine>? {
        val seconds = query.durationSec ?: return null
        for ((song, singer) in SongGuess.pairs(query.title, query.artist)) {
            coroutineContext.ensureActive()
            val answer = httpGet("$WORDS_URL?artist=${encode(singer)}&title=${encode(song)}&duration=$seconds&level=word&strict=true")
            if (answer !is HttpResult.Success) continue
            WordLyrics.parse(answer.body, query.title, query.artist, seconds)?.let { return it }
        }
        return null
    }

    private suspend fun lineTimes(query: TrackLyricsQuery): FetchOutcome {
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
