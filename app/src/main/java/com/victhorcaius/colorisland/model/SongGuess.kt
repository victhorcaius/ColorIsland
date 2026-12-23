/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

import java.text.Normalizer
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Finds the song behind the name of a video. That is seldom only the song: "SINGER | SONG | OFFICIAL MUSIC VIDEO", posted by
 * "Singer Official". What does not belong to it is left out, and what comes back from the search has to fit name, singer and
 * length.
 */
object SongGuess {
    /** Off by more than this the words would come at the wrong time. */
    private const val MAX_OFF_SEC = 10
    private const val MAX_TRIES = 4

    private val BRACKETS = Regex("""[\[(【「『{]([^\])】」』}]*)[\])】」』}]""")
    private val TAGS = Regex("""#\S+""")
    private val BETWEEN = Regex("""\s*[|｜•·]\s*|\s+[-–—~/]+\s+|\s*//\s*""")
    private val GUEST = Regex("""(?<!\p{L})(?:ft|feat|featuring|prod|produced)(?!\p{L})\.?.*$""", RegexOption.IGNORE_CASE)

    /** What says something about the video and nothing about the song. */
    private val NOISE = Regex(
        """(?<!\p{L})(?:official|music\s+video|lyrics?\s+video|video\s+lyrics?|video\s+clip|lyrics?|audio|visuali[sz]er|video|m\s*/\s*v|mv|""" +
            """full\s+hd|hd|hq|4k|1080p|60fps|teaser|trailer|out\s+now|explicit|remaster(?:ed)?(?:\s+\d{4})?|chính\s+thức)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )
    private val CHANNEL = Regex(
        """(?<!\p{L})(?:official|channel|music|entertainment|records?|topic|tv|nhạc|kênh|vevo)(?!\p{L})""", RegexOption.IGNORE_CASE
    )
    private val NOT_WORDS = Regex("""[^\p{L}\p{N}]+""")
    private val MARKS = Regex("""\p{M}+""")

    /** "Singer - Song (Official Video)" and the like: more than the name of a song. */
    fun isVideo(title: String): Boolean = BETWEEN.containsMatchIn(title) || TAGS.containsMatchIn(title) || NOISE.containsMatchIn(title)

    /** What to search for, the best guess first. */
    fun searches(title: String, channel: String): List<String> {
        val singer = singer(channel)
        val parts = parts(title)
        if (parts.isEmpty()) return emptyList()
        val named = words(singer)
        fun isSinger(part: String) = named.isNotEmpty() && words(part).let { it.isNotEmpty() && it.count(named::contains) * 2 > it.size }
        val songs = parts.filterNot(::isSinger).ifEmpty { parts }
        val told = parts.any(::isSinger)
        return buildList {
            // "Singer - Song" says it all, else the channel is the best guess at who sings
            add((parts.take(2) + if (told || parts.size > 1) emptyList() else listOf(singer)).joinToString(" "))
            for (song in songs.take(2)) add("$song $singer")
            add(songs.first())
        }.map { words(it, folded = false).joinToString(" ") }.filter { it.length > 1 }.distinct().take(MAX_TRIES)
    }

    /** Song and singer apart from each other, the best guess first. */
    fun pairs(title: String, channel: String): List<Pair<String, String>> {
        val singer = singer(channel)
        val parts = parts(title)
        val named = words(singer)
        val his = parts.firstOrNull { part -> named.isNotEmpty() && words(part).let { it.count(named::contains) * 2 > it.size } }
        val songs = parts.filter { it != his }.ifEmpty { parts }
        return when {
            songs.isEmpty() -> emptyList()
            his != null || songs.size == 1 -> listOf(songs[0] to (his ?: singer))
            // "Singer - Song" is usual, the other way round happens
            else -> listOf(songs[1] to songs[0], songs[0] to songs[1])
        }.map { (song, by) -> words(song, folded = false).joinToString(" ") to words(by, folded = false).joinToString(" ") }
            .filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
    }

    /** Whether [song] by [singer] is what a video or a player calls [title], from [channel]. */
    fun fits(song: String, singer: String, title: String, channel: String): Boolean {
        val said = words("$title ${singer(channel)}")
        val run = said.joinToString("")
        return share(strip(song), said, run) >= 0.75f && share(singer, said, run) >= 0.5f
    }

    /** The timed words of whichever answer fits best, null when none does. */
    fun pick(answer: String, title: String, channel: String, seconds: Int?): List<LyricLine>? {
        val list = runCatching { JSONArray(answer) }.getOrNull() ?: return null
        val said = words("$title ${singer(channel)}")
        val run = said.joinToString("")
        var best: JSONObject? = null
        var most = 0f
        for (i in 0 until list.length()) {
            val one = list.optJSONObject(i) ?: continue
            if (one.optString("syncedLyrics").isNullOrBlank() || one.optString("syncedLyrics") == "null") continue
            val exact = one.optBoolean("hasWordSync", false)
            val length = one.optDouble("duration", 0.0)
            val off = if (seconds != null && length > 0.0) abs(length.toInt() - seconds) else 6
            if (off > MAX_OFF_SEC) continue
            val song = share(strip(one.optString("trackName")), said, run)
            val singer = share(one.optString("artistName"), said, run)
            // Nobody says who sings, but a name of several words that lasts just as long is no accident
            val same = song == 1f && seconds != null && off <= 2 && words(strip(one.optString("trackName"))).size > 2
            if (song < 0.75f || (singer < 0.5f && !same)) continue
            // Of two that fit, the longer name is the one that was meant
            val fit = 40f * song + 20f * singer - 3f * off + words(strip(one.optString("trackName"))).size.coerceAtMost(8) +
                if (exact) 4 else 0
            if (best == null || fit > most) {
                best = one
                most = fit
            }
        }
        return best?.let { WordLyrics.ofFile(it) ?: LrcParser.parse(it.optString("syncedLyrics")) }?.takeIf { it.isNotEmpty() }
    }

    private fun parts(title: String): List<String> {
        val bare = strip(title.replace(TAGS, " "))
        return bare.split(BETWEEN).map { it.replace(GUEST, " ").replace(NOISE, " ").trim() }.filter { words(it).isNotEmpty() }
    }

    /** Without brackets that only say what kind of video it is or who else sings. */
    private fun strip(name: String): String = name.replace(BRACKETS) { found ->
        val inside = found.groupValues[1]
        val left = words(inside.replace(GUEST, " ").replace(NOISE, " "))
        if (left.isEmpty() || NOISE.containsMatchIn(inside) || GUEST.containsMatchIn(inside)) " " else " $inside "
    }

    /** "TaylorSwiftVEVO", "Singer Official", "Singer - Topic" */
    internal fun singer(channel: String): String {
        var name = channel.trim()
        if (name.endsWith("VEVO")) name = name.removeSuffix("VEVO").replace(Regex("(?<=\\p{Ll})(?=\\p{Lu})"), " ")
        return name.replace(CHANNEL, " ").split(NOT_WORDS).filter { it.isNotBlank() }.joinToString(" ").ifBlank { channel.trim() }
    }

    /** How much of [name] is in what was said, with or without the gaps: "MTP" is "M-TP". */
    private fun share(name: String, said: List<String>, run: String): Float {
        val wanted = words(name)
        if (wanted.isEmpty()) return 0f
        if (wanted.joinToString("").let { it.length > 3 && it in run }) return 1f
        return wanted.count { it in said } / wanted.size.toFloat()
    }

    private fun words(text: String, folded: Boolean = true): List<String> =
        (if (folded) fold(text) else text).split(NOT_WORDS).filter { it.isNotBlank() }

    /** Titles are written with and without accents, in capitals and not. */
    internal fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "").replace('đ', 'd')
}
