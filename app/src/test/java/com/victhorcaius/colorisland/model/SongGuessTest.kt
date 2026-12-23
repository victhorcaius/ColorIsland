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
import org.junit.Assert.assertNull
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

    private fun pick(title: String, channel: String, seconds: Int?, vararg records: JSONObject) =
        SongGuess.pick(JSONArray(records.toList()).toString(), title, channel, seconds)?.first()?.text

    @Test
    fun `name, singer and length have to fit`() {
        val title = "CA SĨ MTP | ĐƯỜNG VỀ NHÀ | OFFICIAL MUSIC VIDEO"
        val short = record("Đường Về Nhà", "Ca Sĩ M-TP", 200.0)
        val film = record("Duong Ve Nha", "Ca Si MTP", 277.0)
        assertEquals("the one as long as the film", "Duong Ve Nha 277.0", pick(title, "Ca Sĩ MTP Official", 276, short, film))
        assertNull("words at the wrong time are worse than none", pick(title, "Ca Sĩ MTP Official", 240, short, film))
        assertNull("another singer", pick(title, "Ca Sĩ MTP Official", 270, record("Đường Về Nhà", "Người Khác", 277.0)))
        assertEquals("nobody says who sings, but it lasts just as long", "Đường Về Nhà 277.0", pick("Đường về nhà (lyrics)", "Loa Phường", 276, record("Đường Về Nhà", "Ca Sĩ", 277.0)))
        assertNull("one word is too little for that", pick("Đường (lyrics)", "Loa Phường", 276, record("Đường", "Ca Sĩ", 277.0)))
        assertNull("another song", pick(title, "Ca Sĩ MTP Official", 277, record("Đường Ra Biển Lớn", "Ca Sĩ MTP", 277.0)))
        assertNull("no times", pick(title, "Ca Sĩ MTP Official", 277, record("Đường Về Nhà", "Ca Sĩ MTP", 277.0, null)))
        assertNull(SongGuess.pick("not json", title, "x", 1))
    }
}
