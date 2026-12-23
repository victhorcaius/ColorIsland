/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lengths and times are those of real records on LRCLIB, as they were in December 2026. The words are not. */
class LyricTimingTest {
    private var ids = 0L

    /** A song of thirty lines, first and last one at these seconds. */
    private fun record(length: Float, first: Float, last: Float, weight: Int = 1, lines: Int = 30, words: Boolean = false, text: (Int) -> String = { "this is line $it" }) =
        LyricRecord(ids++, length, List(lines) { i ->
            val at = ((first + (last - first) * i / (lines - 1)) * 1000).toLong()
            val said = text(i)
            LyricLine(at, said, if (words) listOf(LyricWord(0, at, at + 300), LyricWord(5, at + 300, at + 900)) else emptyList())
        }, weight)

    private fun choose(seconds: Int?, title: String, vararg records: LyricRecord, words: LyricRecord? = null) =
        LyricTiming.choose(records.toList().shuffled(kotlin.random.Random(7)), words, seconds, title)!!

    private val SongWords.first get() = lines.first().timeMs / 1000f

    @Test
    fun `the times of the album under the length of the video are found out`() {
        // "Chúng Ta Của Tương Lai"
        val all = arrayOf(
            record(250f, 27.56f, 241.81f), record(199f, 27.56f, 241.81f), record(277f, 50.81f, 265.06f), record(277f, 27.56f, 241.81f), record(250f, 27.56f, 241.81f)
        )
        choose(277, "SINGER | SONG | OFFICIAL MUSIC VIDEO", *all).let {
            assertEquals(Trust.Sure, it.trust)
            assertEquals("the video, not the album", 50.81f, it.first, 0.01f)
        }
        assertEquals(27.56f, choose(250, "SONG", *all).first, 0.01f)
        // "Blinding Lights"
        val lights = arrayOf(
            record(203f, 14.15f, 191.09f), record(200f, 13.48f, 190.22f), record(203f, 14.15f, 191.09f), record(263f, 14.15f, 191.09f),
            record(263f, 35.96f, 216.87f), record(204f, 14.91f, 191.1f)
        )
        assertEquals(35.96f, choose(263, "Song (Official Video)", *lights).first, 0.01f)
        assertEquals(14.15f, choose(202, "Song (Official Audio)", *lights).first, 0.8f)
        // "Despacito": the times of the video under the length of the album end after the song does
        val hit = arrayOf(record(282f, 28.22f, 247f), record(229f, 28.22f, 247f), record(228.4f, 19.13f, 224.77f))
        assertEquals(28.22f, choose(282, "Song ft. Other", *hit).first, 0.01f)
        assertEquals(19.13f, choose(229, "Song", *hit).first, 0.01f)
    }

    @Test
    fun `without the times of the video the kind of video decides`() {
        // Nobody has handed in the video by itself, only the album under its length
        val all = arrayOf(record(250f, 27.56f, 241.81f), record(277f, 27.56f, 241.81f), record(250f, 27.56f, 241.81f))
        choose(277, "SINGER | SONG | OFFICIAL MV", *all).let {
            assertEquals(Trust.Guess, it.trust)
            assertEquals("the story comes first; it is 50.81 really", 50f, it.first, 1.5f)
        }
        choose(258, "SONG (Lyric Video)", *all).let {
            assertEquals(Trust.Guess, it.trust)
            assertEquals(27.56f, it.first, 0.01f)
        }
        assertEquals("anywhere", Trust.Open, choose(330, "SONG | OFFICIAL MV", *all).trust)
        assertEquals("cut short", Trust.Open, choose(180, "SONG", *all).trust)
        assertEquals("no length", Trust.Guess, choose(null, "SONG", *all).trust)
        assertNull(LyricTiming.choose(emptyList(), null, 200, "x"))
        assertNull("a scrap is no song", LyricTiming.choose(listOf(record(200f, 1f, 2f, lines = 2)), null, 200, "x"))
    }

    @Test
    fun `word times move over to the video`() {
        val words = record(250f, 27.0f, 241.25f, weight = 3, words = true)
        val video = record(277f, 50.81f, 265.06f)
        choose(277, "SONG | OFFICIAL MV", video, words = words).let {
            assertEquals(Trust.Sure, it.trust)
            assertEquals(50.81f, it.first, 0.01f)
            assertEquals("each word has its time", listOf(50_810L, 51_110L), it.lines.first().words.map { w -> w.timeMs })
        }
        choose(250, "SONG", record(250f, 27.56f, 241.81f), words = words).let { assertTrue(it.trust == Trust.Sure && it.lines[3].words.isNotEmpty()) }
        assertEquals("alone they do as well", Trust.Sure, choose(251, "SONG", words = words).trust)
        val other = record(277f, 50.81f, 265.06f) { "something else $it" }
        assertTrue("other words are not taken for these", choose(277, "SONG", other, words = words).lines.first().text.startsWith("something"))
    }

    @Test
    fun `a break in the middle of the video is followed`() {
        val words = record(200f, 10f, 184f, weight = 3, words = true)
        val album = record(200f, 10f, 184f)
        val lines = album.lines.mapIndexed { i, l -> l.copy(timeMs = l.timeMs + if (i < 15) 5_000L else 25_000L) }
        val video = LyricRecord(ids++, 230f, lines)
        val found = choose(230, "SONG | MV", video, words = words)
        assertEquals(lines.map { it.timeMs }, found.lines.map { it.timeMs })
        assertTrue(found.lines.all { it.words.isNotEmpty() })
    }

    @Test
    fun `how much later a video begins`() {
        assertEquals(0f, LyricTiming.shift(5f, "Song (Official Audio)", "x")!!, 0f)
        assertEquals(0f, LyricTiming.shift(5f, "Song", "Singer - Topic")!!, 0f)
        assertTrue(LyricTiming.shift(12f, "Song M/V", "x")!! in 7f..11f)
        assertEquals(0f, LyricTiming.shift(-5f, "Song", "x")!!, 0f)
        assertNull(LyricTiming.shift(60f, "Song M/V", "x"))
    }
}
