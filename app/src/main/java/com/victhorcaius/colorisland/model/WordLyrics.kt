/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

import org.json.JSONObject

/** Lyrics that say when each word is sung. */
object WordLyrics {
    class Piece(val text: String, val from: Long, val until: Long?)

    /** Null when the times make no sense: then only the line counts. */
    fun line(pieces: List<Piece>, timeMs: Long): LyricLine? {
        val text = StringBuilder()
        val words = ArrayList<LyricWord>()
        for ((i, piece) in pieces.withIndex()) {
            val said = piece.text.replace(GAPS, " ").let { if (text.isEmpty() || text.endsWith(" ")) it.trimStart() else it }
            if (said.isBlank()) {
                if (said.isNotEmpty() && text.isNotEmpty()) text.append(' ')
                continue
            }
            if (piece.from < (words.lastOrNull()?.timeMs ?: 0L)) return null
            val end = piece.until?.takeIf { it > piece.from } ?: pieces.getOrNull(i + 1)?.from ?: (piece.from + HELD_MS)
            words += LyricWord(text.length + said.indexOfFirst { !it.isWhitespace() }, piece.from.coerceAtLeast(0L), end.coerceAtLeast(piece.from))
            text.append(said)
        }
        if (words.isEmpty()) return null
        return LyricLine(timeMs, text.toString().trimEnd(), words)
    }

    /** The answer of lrcmux.dev, if it is for this song and this recording of it. */
    fun parse(answer: String, title: String, channel: String, seconds: Int?): List<LyricLine>? {
        val all = runCatching { JSONObject(answer) }.getOrNull() ?: return null
        if (all.optJSONObject("meta")?.optString("level") != "word") return null
        val track = all.optJSONObject("track") ?: return null
        val length = track.optInt("duration")
        // Another cut of the song is sung at other times
        if (seconds == null || length <= 0 || kotlin.math.abs(length - seconds) > MAX_OFF_SEC) return null
        if (!SongGuess.fits(track.optString("title"), track.optString("artist"), title, channel)) return null
        val lines = all.optJSONArray("lines") ?: return null
        val out = ArrayList<LyricLine>()
        for (i in 0 until lines.length()) {
            val one = lines.optJSONObject(i) ?: continue
            val at = one.optLong("start", -1L)
            if (at < 0L) continue
            val words = one.optJSONArray("words")
            val pieces = (0 until (words?.length() ?: 0)).mapNotNull { words?.optJSONObject(it) }
                .map { Piece(it.optString("text"), it.optLong("start"), it.optLong("end")) }
            out += line(pieces, at) ?: LyricLine(at, one.optString("text").trim())
        }
        return out.takeIf { list -> list.any { it.words.isNotEmpty() } }
    }

    /** LRCLIB keeps word times in a file of its own, a simple kind of YAML. */
    fun ofFile(record: JSONObject): List<LyricLine>? {
        if (!record.optBoolean("hasWordSync", false)) return null
        val out = ArrayList<LyricLine>()
        var at: Long? = null
        var words = ArrayList<Array<Any?>>()
        var inWords = false
        var inLines = false
        var deep = 0
        fun done() {
            at?.let { time -> line(words.mapNotNull { w -> (w[1] as Long?)?.let { Piece(w[0] as String, it, w[2] as Long?) } }, time)?.let(out::add) }
            at = null
            words = ArrayList()
            inWords = false
        }
        for (raw in record.optString("lyricsfile").lineSequence()) {
            if (raw.isBlank()) continue
            val indent = raw.length - raw.trimStart().length
            var said = raw.trim()
            if (indent == 0 && !said.startsWith("-")) {
                done()
                inLines = said == "lines:"
                continue
            }
            if (!inLines) continue
            if (said.startsWith("- ")) {
                said = said.substring(2).trim()
                if (inWords && indent > deep) words.add(arrayOf("", null, null)) else {
                    done()
                    deep = indent
                }
            }
            val key = said.substringBefore(':').trim()
            val value = said.substringAfter(':', "").trim()
            when {
                key == "words" -> inWords = true
                inWords && words.isNotEmpty() -> when (key) {
                    "text" -> words.last()[0] = plain(value)
                    "start_ms" -> words.last()[1] = value.toLongOrNull()
                    "end_ms" -> words.last()[2] = value.toLongOrNull()
                }
                key == "start_ms" -> at = value.toLongOrNull()
            }
        }
        done()
        return out.takeIf { it.isNotEmpty() }
    }

    private fun plain(value: String): String = when {
        value.length > 1 && value.startsWith("'") && value.endsWith("'") -> value.substring(1, value.length - 1).replace("''", "'")
        value.length > 1 && value.startsWith('"') && value.endsWith('"') -> value.substring(1, value.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
        else -> value
    }

    private val GAPS = Regex("""\s+""")
    private const val HELD_MS = 600L
    private const val MAX_OFF_SEC = 3
}
