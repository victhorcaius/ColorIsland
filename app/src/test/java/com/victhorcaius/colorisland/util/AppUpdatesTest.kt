/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatesTest {
    @Test
    fun `versions are compared as numbers`() {
        val sorted = listOf("v1.10", "1.9.1", "v1.9", "1.3", "v1.2")
        assertEquals(sorted, sorted.shuffled().sortedWith { a, b -> AppUpdates.compareVersions(b, a) })
        assertEquals(0, AppUpdates.compareVersions("v1.3", "1.3.0"))
        assertTrue(AppUpdates.Release("1.4", null, 0).isNewerThan("1.3"))
        assertFalse(AppUpdates.Release("1.3", null, 0).isNewerThan("1.3"))
        assertFalse("never back", AppUpdates.Release("1.2", null, 0).isNewerThan("1.3"))
    }

    @Test
    fun `a release and its file`() {
        val release = AppUpdates.releaseOf(
            """{"tag_name":"v1.4","assets":[{"name":"source.zip","browser_download_url":"x","size":1},
               {"name":"ColorIsland-1.4.apk","browser_download_url":"y","size":7},
               {"name":"ColorIsland-noroot-1.4.apk","browser_download_url":"https://github.com/a/b/releases/download/v1.4/ColorIsland-noroot-1.4.apk","size":42}]}"""
        )
        assertEquals("1.4", release.version)
        assertEquals("the file of this edition", "https://github.com/a/b/releases/download/v1.4/ColorIsland-noroot-1.4.apk", release.apk)
        assertEquals(42L, release.size)
        assertNull(AppUpdates.releaseOf("""{"tag_name":"v1.4"}""").apk)
    }

    @Test
    fun `the newest tag is found among all kinds of tags`() {
        fun tag(name: String) = """{"name":"$name","commit":{"sha":"s-$name"}}"""
        val tags = AppUpdates.tagsOf("[${listOf("v1.9", "test", "v1.10", "v1.2").joinToString { tag(it) }}]")
        assertEquals(listOf("v1.10", "v1.9", "v1.2"), tags.map { it.name })
        assertEquals("s-v1.10", tags.first().sha)
    }

    @Test
    fun `a commit message becomes a title and points`() {
        val change = AppUpdates.changeOf(
            "ColorIsland 1.3\n\n- Swipe left or right, and back\n  to the same one\n- English\n\nCo-authored-by: Somebody <a@b>\n"
        )
        assertEquals("ColorIsland 1.3", change.title)
        assertEquals(listOf("Swipe left or right, and back to the same one", "English"), change.lines)
        assertEquals(emptyList<String>(), AppUpdates.changeOf("One line").lines)
    }

    @Test
    fun `the newest commit comes first and merges are left out`() {
        fun commit(text: String, parents: Int) =
            """{"parents":[${List(parents) { "{}" }.joinToString()}],"commit":{"message":"$text","committer":{"date":"2026-12-23T11:00:00Z"}}}"""
        val changes = AppUpdates.changesOf("v1.3", JSONArray("[${commit("a", 1)},${commit("Merge b", 2)},${commit("c", 1)}]"))
        assertEquals("1.3", changes.version)
        assertEquals("2026-12-23", changes.date)
        assertEquals(listOf("c", "a"), changes.list.map { it.title })
    }

    @Test
    fun `the install command survives the end of the app`() {
        val command = AppUpdates.installCommand("/data/user/0/x/cache/update/ColorIsland.apk", "x/x.MainActivity")
        assertTrue(command.indexOf("cgroup.procs") < command.indexOf("pm install"))
        assertTrue(command.indexOf("pm install") < command.indexOf("am start"))
        assertEquals("one quoted script", 2, command.count { it == '\'' })
    }
}
