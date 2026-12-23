/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongGuessTest {
    private fun first(title: String, channel: String) = SongGuess.searches(title, channel).first()

    @Test
    fun `the name of a video is searched without what is not the song`() {
        assertEquals("SINGER M TP SONG OF TOMORROW", first("SINGER M-TP | SONG OF TOMORROW | OFFICIAL MUSIC VIDEO", "Singer M-TP Official"))
        assertEquals("Nobody Some Song", first("Nobody - Some Song (Official Lyric Video) [4K]", "NobodyVEVO"))
        assertEquals("Mưa Rơi Ca Sĩ", first("Mưa Rơi (ft. Ai Đó) #nhacmoi", "Ca Sĩ Official"))
        assertEquals("Mưa Rơi Cha Cha Remix Ca Sĩ", first("Mưa Rơi (Cha Cha Remix)", "Ca Sĩ - Topic"))
        assertTrue(SongGuess.searches("OFFICIAL MV", "Kênh nhạc").isEmpty())
        assertTrue(SongGuess.searches("A | B | C | D - E", "F").size <= 4)
    }

    @Test
    fun `what is a video and what is a song`() {
        for (video in listOf("A | B", "A - B", "B (Official Video)", "B MV", "B #shorts")) assertTrue(video, SongGuess.isVideo(video))
        for (song in listOf("Đường Về Nhà", "Mưa (Remix)", "Ha-ha", "Movie")) assertTrue(song, !SongGuess.isVideo(song))
    }

    @Test
    fun `the channel becomes a name`() {
        assertEquals("Taylor Example", SongGuess.singer("TaylorExampleVEVO"))
        assertEquals("Ca Sĩ", SongGuess.singer("Ca Sĩ Official Channel"))
        assertEquals("nothing else is left", "Music", SongGuess.singer("Music"))
    }

    private fun record(song: String, singer: String, seconds: Double, words: String? = "[00:01.00] $song $seconds") =
        JSONObject().put("trackName", song).put("artistName", singer).put("duration", seconds).put("syncedLyrics", words ?: JSONObject.NULL)

    private fun found(title: String, channel: String, seconds: Int?, vararg records: JSONObject) =
        SongGuess.records(JSONArray(records.toList()).toString(), title, channel, seconds).map { it.lines.first().text }

    @Test
    fun `name and singer have to fit, whatever the length`() {
        val title = "CA SĨ MTP | ĐƯỜNG VỀ NHÀ | OFFICIAL MUSIC VIDEO"
        val short = record("Đường Về Nhà", "Ca Sĩ M-TP", 200.0)
        val film = record("Duong Ve Nha", "Ca Si MTP", 277.0)
        assertEquals(listOf("Đường Về Nhà 200.0", "Duong Ve Nha 277.0"), found(title, "Ca Sĩ MTP Official", 276, short, film))
        assertEquals("a single record is an answer, too", 1, SongGuess.records(short.toString(), title, "Ca Sĩ MTP", 200).size)
        assertEquals("another singer", emptyList<String>(), found(title, "Ca Sĩ MTP Official", 270, record("Đường Về Nhà", "Người Khác", 277.0)))
        assertEquals("nobody says who sings, but it lasts just as long", 1, found("Đường về nhà (lyrics)", "Loa Phường", 276, record("Đường Về Nhà", "Ca Sĩ", 277.0)).size)
        assertEquals("one word is too little for that", 0, found("Đường (lyrics)", "Loa Phường", 276, record("Đường", "Ca Sĩ", 277.0)).size)
        assertEquals("another song", 0, found(title, "Ca Sĩ MTP Official", 277, record("Đường Ra Biển Lớn", "Ca Sĩ MTP", 277.0)).size)
        assertEquals("no times", 0, found(title, "Ca Sĩ MTP Official", 277, record("Đường Về Nhà", "Ca Sĩ MTP", 277.0, null)).size)
        assertEquals("a remix is sung at other times", listOf("Đường Về Nhà 200.0"), found(title, "Ca Sĩ MTP", 277, record("Đường Về Nhà (Remix)", "Ca Sĩ MTP", 277.0), short))
        assertEquals(0, SongGuess.records("not json", title, "x", 1).size)
    }
}
