/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import android.util.LruCache
import com.victhorcaius.colorisland.BuildConfig
import com.victhorcaius.colorisland.model.LyricRecord
import com.victhorcaius.colorisland.model.LyricTiming
import com.victhorcaius.colorisland.model.SongGuess
import com.victhorcaius.colorisland.model.SongWords
import com.victhorcaius.colorisland.model.TrackLyricsQuery
import com.victhorcaius.colorisland.model.Trust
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

/**
 * Fetches and caches time-synced lyrics for the active media track: from lrcmux.dev with word times, from LRCLIB with line times.
 */
object MusicLyricsRepository {
    private const val TAG = "MusicLyricsRepository"
    private const val BASE_URL = "https://lrclib.net/api"

    /** Open to every app that says who it is (github.com/f1nniboy/lrcmux). */
    private const val WORDS_URL = "https://api.lrcmux.dev/get"
    private const val WORDS_WAIT_MS = 5_000L
    private const val TIMEOUT_MS = 8_000
    private const val CACHE_SIZE = 40
    private val USER_AGENT = "ColorIsland/${BuildConfig.VERSION_NAME} (https://github.com/victhorcaius/ColorIsland)"

    private data class CacheEntry(val words: SongWords?)

    private sealed interface FetchOutcome {
        data class Synced(val words: SongWords) : FetchOutcome
        data object DefinitiveMiss : FetchOutcome
        data object TransientError : FetchOutcome
    }

    private val cache = LruCache<String, CacheEntry>(CACHE_SIZE)
    private val cacheLock = Any()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<SongWords?>>()

    /** Whether the answer for this song is known, also when there are no words to it. */
    fun settled(query: TrackLyricsQuery?): Boolean = query == null || synchronized(cacheLock) { cache.get(query.cacheKey) } != null

    suspend fun getSyncedLyrics(query: TrackLyricsQuery?, networkAllowed: Boolean): SongWords? {
        if (query == null) return null
        synchronized(cacheLock) { cache.get(query.cacheKey) }?.let { return it.words }
        if (!networkAllowed) return null

        val key = query.cacheKey
        val created = CompletableDeferred<SongWords?>()
        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null) return existing.await()

        var resolved: SongWords? = null
        try {
            resolved = withContext(Dispatchers.IO) {
                val outcome = runSuspendCatchingLogged(TAG, "Music lyrics fetch failed") {
                    fetchFromNetwork(query)
                } ?: FetchOutcome.TransientError
                when (outcome) {
                    is FetchOutcome.Synced -> {
                        synchronized(cacheLock) { cache.put(key, CacheEntry(outcome.words)) }
                        outcome.words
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

    /** One source knows when each word is sung, the other one knows more songs and more cuts of them. Both are asked at once. */
    private suspend fun fetchFromNetwork(query: TrackLyricsQuery): FetchOutcome {
        // Not a child of this call: a request that hangs cannot be stopped, and nobody is to wait for it
        val words = background.async { runSuspendCatchingLogged(TAG, "No word times") { wordTimes(query) } }
        val records = LinkedHashMap<Long, LyricRecord>()
        var refused = false
        var found: SongWords? = null
        fun take(answer: HttpResult) {
            if (answer is HttpResult.Success) {
                SongGuess.records(answer.body, query.title, query.artist, query.durationSec).forEach { records.putIfAbsent(it.id, it) }
            } else if (answer is HttpResult.Error) refused = refused || answer.transient
        }
        val pairs = SongGuess.pairs(query.title, query.artist)
        // A search brings twenty at most, and the one of this length may not be among them
        if (query.durationSec != null) pairs.firstOrNull()?.let { (song, singer) ->
            take(httpGet("$BASE_URL/get?track_name=${encode(song)}&artist_name=${encode(singer)}&duration=${query.durationSec}"))
        }
        for (search in SongGuess.searches(query.title, query.artist)) {
            coroutineContext.ensureActive()
            take(httpGet("$BASE_URL/search?q=${encode(search)}"))
            val timed = withTimeoutOrNull(WORDS_WAIT_MS) { words.await() }
            found = LyricTiming.choose(records.values.toList(), timed, query.durationSec, query.title, query.artist)
            if (found?.trust == Trust.Sure) break
        }
        words.cancel()
        AppLogRecorder.i(TAG, "lyrics: ${records.size} records, ${found?.trust ?: "none"}")
        return found?.let { FetchOutcome.Synced(it) } ?: if (refused) FetchOutcome.TransientError else FetchOutcome.DefinitiveMiss
    }

    private suspend fun wordTimes(query: TrackLyricsQuery): LyricRecord? {
        for ((song, singer) in SongGuess.pairs(query.title, query.artist)) {
            coroutineContext.ensureActive()
            val answer = httpGet("$WORDS_URL?artist=${encode(singer)}&title=${encode(song)}&level=word&strict=true")
            if (answer !is HttpResult.Success) continue
            WordLyrics.parse(answer.body, query.title, query.artist)?.let { return it }
        }
        return null
    }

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
