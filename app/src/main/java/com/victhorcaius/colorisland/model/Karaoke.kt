/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

import kotlin.math.max
import kotlin.math.min

/** A word of a line: where it begins in the text, and when it is sung. */
data class LyricWord(val from: Int, val timeMs: Long, val endMs: Long)

/**
 * The words of a song as they are sung. Most lyrics only say when a line begins; how long its words take is worked out from
 * how fast this song is sung elsewhere. Lines that bring times for each word keep them.
 */
class Karaoke(lines: List<LyricLine>) {
    sealed interface Part {
        val start: Long
        val end: Long
    }

    /** It stays until the next part begins, but has been sung by [end]. */
    data class Sung(val text: String, val words: List<LyricWord>, override val start: Long, override val end: Long) : Part {
        /** The word that is sung at [ms], or the last one before; -1 before the first. */
        fun wordAt(ms: Long): Int {
            var at = -1
            for (i in words.indices) if (words[i].timeMs <= ms) at = i else break
            return at
        }

        /** Where word [i] ends in the text. */
        fun until(i: Int): Int = words.getOrNull(i + 1)?.from ?: text.length
    }

    /** Nobody sings for a while. */
    data class Pause(override val start: Long, override val end: Long) : Part

    val parts: List<Part>

    init {
        val heard = lines.filter { it.text.isNotBlank() }
        val pace = pace(lines)
        val out = ArrayList<Part>()
        var quietFrom = 0L
        for (line in heard) {
            val next = lines.firstOrNull { it.timeMs > line.timeMs }?.timeMs
            val sung = sung(line, next, pace)
            if (sung.start - quietFrom >= if (out.isEmpty()) INTRO_MS else BREAK_MS) {
                out += Pause(if (out.isEmpty()) 0L else quietFrom + LINGER_MS, sung.start)
            }
            out += sung
            quietFrom = max(quietFrom, sung.end)
        }
        parts = out
    }

    /** What is on at [ms], -1 for nothing: before the first line, and a moment after the last one. */
    fun at(ms: Long): Int {
        var low = 0
        var high = parts.lastIndex
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (parts[mid].start <= ms) {
                found = mid
                low = mid + 1
            } else high = mid - 1
        }
        return if (found == parts.lastIndex && found >= 0 && ms > parts[found].end + LAST_MS) -1 else found
    }

    /** The line that follows part [index]. */
    fun nextLine(index: Int): Int = (index + 1..parts.lastIndex).firstOrNull { parts[it] is Sung } ?: -1

    companion object {
        /** Shorter ones are only a breath. */
        const val INTRO_MS = 3_000L
        const val BREAK_MS = 7_000L
        private const val LINGER_MS = 700L
        private const val LAST_MS = 2_500L

        private const val USUAL_PACE = 290f
        private const val SHORTEST_MS = 350L
        private const val WHOLE = 0.94f

        fun of(lines: List<LyricLine>?): Karaoke? = lines?.takeIf { it.isNotEmpty() }?.let(::Karaoke)?.takeIf { it.parts.isNotEmpty() }

        /** Milliseconds for a syllable, from the lines that follow each other without a rest. */
        private fun pace(lines: List<LyricLine>): Float {
            val seen = ArrayList<Float>()
            for (i in 0 until lines.lastIndex) {
                val gap = lines[i + 1].timeMs - lines[i].timeMs
                val size = tokens(lines[i].text).sumOf { syllables(it.text) }
                if (size >= 3 && gap in 400L..9_000L) seen += gap / size.toFloat()
            }
            if (seen.size < 4) return USUAL_PACE
            seen.sort()
            return seen[seen.size / 2].coerceIn(120f, 560f)
        }

        private fun sung(line: LyricLine, next: Long?, pace: Float): Sung {
            if (line.words.isNotEmpty()) {
                val last = line.words.last()
                return Sung(line.text, line.words, line.timeMs, min(last.endMs, next ?: Long.MAX_VALUE).coerceAtLeast(last.timeMs))
            }
            val tokens = tokens(line.text)
            val size = tokens.sumOf { syllables(it.text) }
            val likely = (size * pace * 1.12f).toLong()
            val room = next?.let { ((it - line.timeMs) * WHOLE).toLong() } ?: likely
            val length = min(room, likely).coerceAtLeast(min(SHORTEST_MS, max(room, 1L)))
            // The last word is held, a comma is a breath
            val weights = tokens.mapIndexed { i, t -> syllables(t.text) + 0.3f + if (i == tokens.lastIndex) 0.6f else t.rest }
            val whole = weights.sum()
            var gone = 0f
            val words = tokens.mapIndexed { i, t ->
                val from = line.timeMs + (length * gone / whole).toLong()
                val held = weights[i] - if (i == tokens.lastIndex) 0f else t.rest
                gone += weights[i]
                LyricWord(t.from, from, line.timeMs + (length * (gone - weights[i] + held) / whole).toLong())
            }
            return Sung(line.text, words, line.timeMs, line.timeMs + length)
        }

        private class Token(val from: Int, val text: String) {
            val rest: Float get() = when (text.lastOrNull()) {
                ',', ';', '、', '，' -> 0.35f
                '.', '!', '?', '…', '。', '！', '？' -> 0.6f
                else -> 0f
            }
        }

        /** Words between gaps; Chinese and Japanese have none, there each sign is one. */
        private fun tokens(text: String): List<Token> {
            val out = ArrayList<Token>()
            var i = 0
            while (i < text.length) {
                if (text[i].isWhitespace()) {
                    i++
                    continue
                }
                val from = i
                if (text[i].alone) {
                    i++
                    while (i < text.length && !text[i].isLetterOrDigit() && !text[i].isWhitespace()) i++
                } else while (i < text.length && !text[i].isWhitespace() && !text[i].alone) i++
                out += Token(from, text.substring(from, i))
            }
            return out
        }

        private val Char.alone: Boolean
            get() = isLetter() && Character.UnicodeScript.of(code).let {
                it == Character.UnicodeScript.HAN || it == Character.UnicodeScript.HIRAGANA || it == Character.UnicodeScript.KATAKANA
            }

        internal fun syllables(word: String): Int {
            val plain = SongGuess.fold(word)
            var groups = 0
            var inside = false
            for (c in plain) {
                val vowel = c in "aeiouy"
                if (vowel && !inside) groups++
                inside = vowel
            }
            // "love" is one
            if (groups > 1 && plain.endsWith("e") && !plain.endsWith("le")) groups--
            if (groups == 0) groups = plain.count { it.isDigit() || it.code > 0x2E80 }
            return groups.coerceAtLeast(1)
        }
    }
}
