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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeTest {
    private fun sung(k: Karaoke, i: Int) = k.parts[i] as Karaoke.Sung

    @Test
    fun `words follow each other through their line`() {
        val k = Karaoke.of(
            listOf(LyricLine(1_000, "mot hai ba bon"), LyricLine(3_000, "nam sau bay tam"), LyricLine(5_000, "chin muoi"), LyricLine(7_000, "xong"))
        )!!
        for (part in k.parts) {
            val line = part as Karaoke.Sung
            assertEquals(line.start, line.words.first().timeMs)
            for ((a, b) in line.words.zipWithNext()) assertTrue(a.endMs <= b.timeMs && a.timeMs < a.endMs)
            assertEquals(line.end, line.words.last().endMs)
        }
        assertTrue("a line is over before the next one begins", sung(k, 0).end <= 3_000)
        assertEquals(-1, sung(k, 0).wordAt(999))
        assertEquals(0, sung(k, 0).wordAt(1_000))
        assertEquals(3, sung(k, 0).wordAt(2_990))
        assertEquals("hai", sung(k, 0).let { it.text.substring(it.words[1].from, it.until(1)).trim() })
        assertEquals("nothing before the first line", -1, k.at(500))
        assertEquals(1, k.at(4_999))
        assertEquals("nor long after the last one", -1, k.at(60_000))
    }

    @Test
    fun `where nobody sings there are pauses`() {
        val k = Karaoke.of(listOf(LyricLine(5_000, "mot hai ba"), LyricLine(6_500, ""), LyricLine(20_000, "bon nam"), LyricLine(23_000, "sau bay")))!!
        assertEquals(listOf(true, false, true, false, false), k.parts.map { it is Karaoke.Pause })
        assertEquals(0L, k.parts[0].start)
        assertEquals(5_000L, k.parts[0].end)
        assertEquals("the last words may be read first", true, k.parts[2].start > sung(k, 1).end)
        assertEquals(3, k.nextLine(1))
        assertEquals(-1, k.nextLine(4))
        assertNull(Karaoke.of(emptyList()))
        assertNull(Karaoke.of(listOf(LyricLine(0, ""))))
    }

    @Test
    fun `every sign of a language without gaps is a word`() {
        val line = sung(Karaoke.of(listOf(LyricLine(0, "夜空，中最 bright")))!!, 0)
        assertEquals(listOf("夜", "空，", "中", "最", "bright"), line.words.indices.map { line.text.substring(line.words[it].from, line.until(it)).trim() })
        assertEquals(listOf(1, 1, 2, 1, 3), listOf("người", "love", "yellow", "123".take(1), "beautiful").map(Karaoke::syllables))
    }

    @Test
    fun `lines with word times keep them`() {
        val line = LrcParser.parse("[00:10.00]<00:10.00>One <00:10.50>two <00:11.20>three <00:12.00>").single()
        assertEquals("One two three", line.text)
        assertEquals(listOf(LyricWord(0, 10_000, 10_500), LyricWord(4, 10_500, 11_200), LyricWord(8, 11_200, 12_000)), line.words)
        assertEquals(line.words, sung(Karaoke.of(listOf(line))!!, 1).words)
        assertTrue("times that go backwards count for nothing", LrcParser.parse("[00:10.00]<00:10.00>One <00:09.00>two").single().words.isEmpty())
    }

    private fun answer(level: String = "word", artist: String = "Some Singer", seconds: Int = 200) = """{"track":{"title":"Some Song","artist":"$artist","duration":$seconds},
        "meta":{"level":"$level"},"lines":[{"text":"One two","start":1000,"end":2000,"words":[{"text":"One ","start":1000,"end":1400},{"text":"two","start":1500,"end":2000}]},
        {"text":"","start":2500,"end":2500,"words":[]}]}"""

    @Test
    fun `word times count only for the same recording`() {
        fun parse(answer: String, seconds: Int? = 201) = WordLyrics.parse(answer, "Some Singer - Some Song (Official Video)", "SomeSingerVEVO", seconds)
        assertEquals(listOf(LyricWord(0, 1_000, 1_400), LyricWord(4, 1_500, 2_000)), parse(answer())!!.first().words)
        assertNull("a film with an intro is longer", parse(answer(), 220))
        assertNull(parse(answer(), null))
        assertNull(parse(answer(level = "line")))
        assertNull(parse(answer(artist = "Nobody Else")))
        assertNull(parse("no json"))
    }

    @Test
    fun `the file of LRCLIB is read`() {
        val file = "version: '1.0'\nmetadata:\n  title: T\n  artist: A\nlines:\n- text: It's fine\n  start_ms: 1000\n  end_ms: 3000\n  words:\n  - text: 'It''s '\n    start_ms: 1000\n" +
            "    end_ms: 1500\n  - text: fine\n    start_ms: 1600\n- text: again\n  start_ms: 4000\n  words:\n  - text: again\n    start_ms: 4000\n    end_ms: 4500\nplain: |\n  text: no\n"
        val lines = WordLyrics.ofFile(JSONObject().put("hasWordSync", true).put("lyricsfile", file))
        assertNotNull(lines)
        assertEquals(listOf("It's fine", "again"), lines!!.map { it.text })
        assertEquals(listOf(LyricWord(0, 1_000, 1_500), LyricWord(5, 1_600, 2_200)), lines[0].words)
        assertEquals(4_000L, lines[1].timeMs)
        val deeper = "lines:\n  - text: Hello world\n    start_ms: 1000\n    words:\n      - text: 'Hello '\n        start_ms: 1000\n      - text: world\n        start_ms: 1500\n"
        assertEquals("Hello world", WordLyrics.ofFile(JSONObject().put("hasWordSync", true).put("lyricsfile", deeper))!!.single().text)
        assertNull(WordLyrics.ofFile(JSONObject().put("hasWordSync", false).put("lyricsfile", file)))
    }

    @Test
    fun `song and singer are told apart`() {
        assertEquals("Đường Về" to "Ca Sĩ M TP", SongGuess.pairs("Ca Sĩ M-TP | Đường Về | Official MV", "Ca Sĩ M-TP Official").single())
        assertEquals("Đường Về" to "Ca Sĩ", SongGuess.pairs("Đường Về", "Ca Sĩ - Topic").single())
        assertEquals(listOf("Song" to "Singer", "Singer" to "Song"), SongGuess.pairs("Singer - Song", "Some Label"))
        assertTrue(SongGuess.pairs("Official MV", "x").isEmpty())
    }
}
