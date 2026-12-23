/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

/** Lyrics as somebody has handed them in, for a recording said to last [seconds]. */
class LyricRecord(val id: Long, val seconds: Float?, val lines: List<LyricLine>, /** How far it is to be believed. */ val weight: Int = 1)

/** Whether the times of some lyrics belong to what is playing. */
enum class Trust {
    /** They were made for a recording of this length. */
    Sure,

    /** Made for another cut of the song and moved to where they most likely belong. */
    Guess,

    /** Nobody can say where in this video the song begins. The user can. */
    Open
}

class SongWords(val lines: List<LyricLine>, val trust: Trust)

/**
 * Finds the times that fit what is playing. A music video has a story before the song, so it is sung later there than on the
 * album. Worse, many players hand in the times of the album together with the length of the video, so the length alone proves
 * nothing. What gives them away is that the very same times are also there for other lengths.
 */
object LyricTiming {
    private const val SAME_LENGTH = 2.5f
    private const val FEWEST = 3

    fun choose(records: List<LyricRecord>, words: LyricRecord?, seconds: Int?, title: String, channel: String = ""): SongWords? {
        val every = (records.distinctBy { it.id } + listOfNotNull(words)).filter { r -> r.lines.count { it.text.isNotBlank() } >= FEWEST }
        if (every.isEmpty()) return null
        // Some have only the chorus
        val usual = every.map { it.lines.size }.sorted().let { it[it.size / 2] }
        val cuts = ArrayList<Cut>()
        for (r in every.sortedByDescending { it.weight }) {
            if (r !== words && r.lines.size < usual * 0.6f) continue
            val sheet = Sheet(r)
            (cuts.firstOrNull { it.first.sameTimes(sheet) } ?: Cut(sheet).also(cuts::add)).sheets += sheet
        }
        if (cuts.isEmpty()) return null
        val timed = words?.let(::Sheet)
        if (seconds == null) return SongWords(best(cuts.maxBy { it.support }, null, timed), Trust.Guess)
        cuts.filter { cut -> cut.length?.let { abs(it - seconds) <= SAME_LENGTH } == true }
            .maxWithOrNull(compareBy({ it.supportAt(seconds) }, { it.first.lines.size }))
            ?.let { return SongWords(best(it, seconds, timed), Trust.Sure) }
        val cut = cuts.filter { it.length != null }.maxByOrNull { it.support } ?: cuts.maxBy { it.support }
        val lines = best(cut, null, timed)
        val shift = cut.length?.let { shift(seconds - it, title, channel) } ?: return SongWords(lines, Trust.Open)
        return SongWords(lines.map { it.later((shift * 1000f).roundToLong()) }, Trust.Guess)
    }

    // ---- how much later it is sung

    private val SOUND = Regex("""(?<!\p{L})(?:audio|lyrics?|visuali[sz]er|topic)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val FILM = Regex("""(?<!\p{L})(?:m\s*/\s*v|mv|music\s+video|official\s+video|video\s+clip|official\s+film)(?!\p{L})""", RegexOption.IGNORE_CASE)

    /** Seconds, null when it is anybody's guess. [more] is how much longer the video is than the song on the album. */
    internal fun shift(more: Float, title: String, channel: String): Float? = when {
        // Cut off at the end
        more < 0f -> if (more >= -8f) 0f else null
        // A picture with the song: only the end is longer
        SOUND.containsMatchIn(title) || SOUND.containsMatchIn(channel) -> if (more <= 20f) 0f else null
        // The story comes before the song, and a little after it
        FILM.containsMatchIn(title) -> if (more <= 35f) 0.85f * (more - 1f).coerceAtLeast(0f) else null
        else -> if (more <= 10f) 0.5f * (more - 1f).coerceAtLeast(0f) else null
    }

    // ---- the same times or not

    private class Sheet(val record: LyricRecord) {
        val lines = record.lines
        val sung = lines.filter { it.text.isNotBlank() }
        val keys = sung.map { line -> SongGuess.fold(line.text).filter { it.isLetterOrDigit() } }

        /** Null when it cannot be true: it is still being sung after that. */
        val length: Float? = record.seconds?.takeIf { it + 1f >= sung.last().timeMs / 1000f }

        fun sameTimes(other: Sheet): Boolean {
            val both = align(this, other)
            if (both.size * 5 >= min(sung.size, other.sung.size) * 2) {
                val apart = both.map { (a, b) -> other.sung[b].timeMs - sung[a].timeMs }.sorted()
                val middle = apart[apart.size / 2]
                return abs(middle) <= 1_000L && apart.count { abs(it - middle) <= 1_000L } * 10 >= apart.size * 7
            }
            // Written down differently, or in another alphabet
            return other.sung.count { line -> sung.any { abs(it.timeMs - line.timeMs) <= 450L } } * 10 >= other.sung.size * 8
        }
    }

    /** All records with the same times. */
    private class Cut(val first: Sheet) {
        val sheets = ArrayList<Sheet>()
        val support: Int get() = sheets.sumOf { if (it.length == null) 0 else it.record.weight }

        fun supportAt(seconds: Int): Int = sheets.sumOf { s -> if (s.length?.let { abs(it - seconds) <= SAME_LENGTH } == true) s.record.weight else 0 }

        /**
         * The length these times were made for: the one most records tell. Of two alike the shorter, since times wander from the
         * album to the video and hardly ever back.
         */
        val length: Float? get() {
            val told = sheets.mapNotNull { s -> s.length?.let { it to s.record.weight } }.sortedBy { it.first }
            return told.maxByOrNull { (at, _) -> told.sumOf { (l, w) -> if (abs(l - at) <= SAME_LENGTH) w else 0 } }?.first
        }
    }

    /** Lines that are the same in both, in their order. */
    private fun align(a: Sheet, b: Sheet): List<Pair<Int, Int>> {
        val n = a.keys.size
        val m = b.keys.size
        val most = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            most[i][j] = if (a.keys[i] == b.keys[j]) most[i + 1][j + 1] + 1 else maxOf(most[i + 1][j], most[i][j + 1])
        }
        val out = ArrayList<Pair<Int, Int>>()
        var i = 0
        var j = 0
        while (i < n && j < m) when {
            a.keys[i] == b.keys[j] -> out += i++ to j++
            most[i + 1][j] >= most[i][j + 1] -> i++
            else -> j++
        }
        return out
    }

    // ---- which lines

    /** The lines of [cut], and the times of single words from wherever they are known. */
    private fun best(cut: Cut, seconds: Int?, words: Sheet?): List<LyricLine> {
        val sheet = cut.sheets.firstOrNull { s -> s.sung.any { it.words.isNotEmpty() } }
            ?: cut.sheets.firstOrNull { s -> seconds != null && s.length?.let { abs(it - seconds) <= SAME_LENGTH } == true }
            ?: cut.first
        if (words == null || sheet.record === words.record || sheet.sung.any { it.words.isNotEmpty() }) return sheet.lines
        return onto(words, sheet) ?: sheet.lines
    }

    /** Takes [words] over to the times of [sheet], where the song may begin later or have a break in it. */
    private fun onto(words: Sheet, sheet: Sheet): List<LyricLine>? {
        val both = align(words, sheet)
        if (both.size < FEWEST || both.size * 2 < words.sung.size) return null
        val apart = both.map { (w, s) -> sheet.sung[s].timeMs - words.sung[w].timeMs }
        val all = apart.sorted()[apart.size / 2]
        return words.sung.mapIndexed { i, line ->
            val near = both.indices.sortedBy { abs(both[it].first - i) }.take(3).map { apart[it] }.sorted()
            val here = near[near.size / 2]
            line.later(if (abs(here - all) <= 800L) all else here)
        }.filter { it.timeMs >= 0L }.sortedBy { it.timeMs }
    }

    private fun LyricLine.later(ms: Long) =
        if (ms == 0L) this else copy(timeMs = timeMs + ms, words = words.map { it.copy(timeMs = it.timeMs + ms, endMs = it.endMs + ms) })
}
