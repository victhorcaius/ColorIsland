/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import android.media.AudioDeviceInfo
import com.victhorcaius.colorisland.data.ColorIslandNotificationRepository
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import io.mockk.every
import io.mockk.mockk
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkPaletteTest {
    private fun argb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun fill(count: Int, colour: Int) = IntArray(count) { colour }

    @Test
    fun artworkHue() {
        val tint = ArtworkPalette.dominantTint(fill(100, argb(220, 30, 40)))
        assertNotNull(tint)
        val redHue = tint!!.hue
        assertTrue("hue was $redHue", redHue < 15f || redHue > 345f)
        assertTrue(tint.saturation > 0.6f)

        val pixels = fill(40, argb(230, 20, 60)) + fill(40, argb(230, 20, 10)) + fill(20, argb(30, 80, 220))
        val wrappedHue = ArtworkPalette.dominantTint(pixels)!!.hue
        assertTrue("hue was $wrappedHue", wrappedHue < 20f || wrappedHue > 340f)

        assertNull(ArtworkPalette.dominantTint(IntArray(0)))

        val vivid = ArtworkPalette.dominantTint(fill(100, argb(120, 230, 40)))!!
        val dark = ArtworkPalette.dominantTint(fill(100, argb(70, 35, 25)))!!
        assertTrue("vivid ${vivid.chroma} dark ${dark.chroma}", vivid.chroma > dark.chroma + 20f)
        assertEquals(134f, vivid.labHue, 25f)
    }

    @Test
    fun artworkTintSelection() {
        val dominantPixels = fill(70, argb(30, 60, 220)) + fill(30, argb(220, 30, 40))
        val tint = ArtworkPalette.dominantTint(dominantPixels)!!
        assertEquals(230f, tint.hue, 15f)

        val patchPixels = fill(95, argb(40, 200, 60)) + fill(5, argb(255, 0, 0))
        assertEquals(125f, ArtworkPalette.dominantTint(patchPixels)!!.hue, 15f)

        val neutralPixels = fill(40, argb(0, 0, 0)) + fill(40, argb(255, 255, 255)) + fill(40, argb(128, 128, 128))
        assertNull(ArtworkPalette.dominantTint(neutralPixels))

        val darkPixels = fill(90, argb(10, 0, 0)) + fill(10, argb(30, 90, 220))
        // 10 % of the picture is blue, the rest is too dark to carry a colour: blue wins
        assertEquals(220f, ArtworkPalette.dominantTint(darkPixels)!!.hue, 15f)

        val transparentPixels = fill(100, argb(255, 0, 0, a = 0))
        assertNull(ArtworkPalette.dominantTint(transparentPixels))
    }
}

class AudioRecordingRulesTest {
    @Test
    fun audioRecordingNeedsRecorder() {
        assertTrue(OemDeviceRules.isAudioRecording("com.google.android.apps.recorder", "Recorder"))
        assertTrue(OemDeviceRules.isAudioRecording("com.sec.android.app.voicenote", "Voice Recorder"))
        assertTrue(OemDeviceRules.isAudioRecording("com.miui.soundrecorder", "Recording"))
        assertTrue(OemDeviceRules.isAudioRecording("com.some.app", "Voice recording in progress"))
        assertFalse(OemDeviceRules.isAudioRecording("com.sec.android.app.screenrecorder", "Recording screen"))
        assertFalse(OemDeviceRules.isAudioRecording("com.miui.screenrecorder", "Screen Recorder"))
        assertFalse(OemDeviceRules.isAudioRecording("com.vivo.videocapture", "Video capture"))
        assertFalse(OemDeviceRules.isAudioRecording("com.some.app", "Screen recording, voice recorder on"))
        assertFalse(OemDeviceRules.isAudioRecording("com.whatsapp", "New message"))
        assertFalse(OemDeviceRules.isAudioRecording("com.google.android.deskclock", "Timer"))
    }


}

class LabColorTest {
    private fun hex(rgb: FloatArray): String =
        "#%02x%02x%02x".format(Math.round(rgb[0] * 255f), Math.round(rgb[1] * 255f), Math.round(rgb[2] * 255f))

    private fun assertClose(expected: String, actual: FloatArray, tol: Int = 2) {
        for (i in 0..2) {
            val e = expected.substring(1 + 2 * i, 3 + 2 * i).toInt(16)
            val a = Math.round(actual[i] * 255f)
            assertTrue("$expected vs ${hex(actual)}", abs(e - a) <= tol)
        }
    }

    @Test
    fun paletteConversion() {
        // reference values from the notification shade: (chroma, hue) of the container at lightness 90
        assertClose("#c2e8ff", LabColor.lchToSrgb(90.0, 16.9, 244.0))
        assertClose("#a0f880", LabColor.lchToSrgb(90.0, 68.6, 134.0))
        assertClose("#dae5e1", LabColor.lchToSrgb(90.0, 4.5, 171.0))

        for (hue in listOf(0.0, 60.0, 134.0, 200.0, 280.0)) {
            val highChromaRgb = LabColor.lchToSrgb(90.0, 130.0, hue)
            assertEquals("hue $hue", 90.0, LabColor.lightnessOf(highChromaRgb), 1.5)
        }

        val lab = LabColor.fromSrgb(0xA0, 0xF8, 0x80)
        val roundTripRgb = LabColor.lchToSrgb(lab[0], LabColor.chromaOf(lab[1], lab[2]), LabColor.hueOf(lab[1], lab[2]))
        assertClose("#a0f880", roundTripRgb, 1)
    }

    @Test
    fun greyHasNoChroma() {
        val lab = LabColor.fromSrgb(128, 128, 128)
        assertTrue(LabColor.chromaOf(lab[1], lab[2]) < 0.5)
    }
}

class MediaArtCoverTest {

}

class MediaArtTest {

    private fun music(title: String, text: String = "Artist") = IslandNotification(
        key = "music", packageName = "pkg.music", appName = "Music", title = title, text = text,
        mode = IslandMode.Music, timeMillis = 1L, mediaIsPlaying = true
    )

}

class MediaCardPatchTest {
    private fun card(title: String = "Old song", text: String = "Old artist") = IslandNotification(
        key = "music", packageName = "com.player", appName = "Player", title = title, text = text,
        timeMillis = 1L, mode = IslandMode.Music, mediaPositionMs = 5_000L, mediaDurationMs = 200_000L, mediaIsPlaying = true
    )

    private fun snap(title: String? = "New song", artist: String? = "New artist", playing: Boolean = true) =
        MediaSnapshot("com.player", title, artist, null, 180_000L, 0L, playing)

    @Test
    fun mediaPatchFields() {
        val trackOut = MediaCardPatch.apply(card(), snap())
        assertEquals("New song", trackOut.title)
        assertEquals("New artist", trackOut.text)
        assertEquals(180_000L, trackOut.mediaDurationMs)
        assertEquals(0L, trackOut.mediaPositionMs)

        val missingArtistOut = MediaCardPatch.apply(card(), snap(artist = null))
        assertEquals("New song", missingArtistOut.title)
        assertEquals("", missingArtistOut.text)

        val playbackOut = MediaCardPatch.apply(card(title = "Same", text = "Same artist"), snap(title = "Same", artist = null, playing = false))
        assertEquals("Same", playbackOut.title)
        assertEquals("Same artist", playbackOut.text)
        assertFalse(playbackOut.mediaIsPlaying)

        val repo = ColorIslandNotificationRepository()
        repo.postNotification(card())
        repo.updateNotification("music") { MediaCardPatch.apply(it, snap()) }
        assertEquals("New song", repo.notifications.value.single().title)
        repo.updateNotification("missing") { it.copy(title = "x") }
        assertEquals(1, repo.notifications.value.size)
    }

    @Test
    fun `a song that goes on as expected is no news, a jump is`() {
        val at = card(title = "Same", text = "By").copy(mediaPositionMs = 10_000L, mediaPositionAt = 100_000L, mediaDurationMs = 180_000L)
        fun told(position: Long, time: Long, playing: Boolean = true) =
            MediaSnapshot("com.player", "Same", "By", null, 180_000L, position, playing, positionAt = time)
        assertEquals(at, MediaCardPatch.apply(at, told(40_100L, 130_000L)))
        val jumped = MediaCardPatch.apply(at, told(90_000L, 130_000L))
        assertEquals(90_000L, jumped.mediaPositionMs)
        assertEquals(130_000L, jumped.mediaPositionAt)
        assertEquals(130_000L, MediaCardPatch.apply(at, told(40_000L, 130_000L, playing = false)).mediaPositionAt)
    }

    @Test
    fun `while the player loads the song stands still`() {
        fun state(code: Int, speed: Float) = mockk<android.media.session.PlaybackState>().also {
            every { it.state } returns code
            every { it.playbackSpeed } returns speed
        }
        assertEquals(1.25f, songSpeed(state(android.media.session.PlaybackState.STATE_PLAYING, 1.25f)))
        assertEquals(0f, songSpeed(state(android.media.session.PlaybackState.STATE_BUFFERING, 1f)))
        assertEquals(0f, songSpeed(null))
        val loading = card(title = "Same", text = "By").copy(mediaPositionMs = 5_000L, mediaPositionAt = 100_000L, mediaSpeed = 0f, mediaIsPlaying = true)
        val playing = MediaCardPatch.apply(loading, MediaSnapshot("com.player", "Same", "By", null, null, 5_000L, true, positionAt = 103_000L))
        assertEquals("it begins only now", 103_000L, playing.mediaPositionAt)
    }

    @Test
    fun onlyPackageMusicTargeted() {
        val s = snap()
        assertTrue(MediaCardPatch.appliesTo(card(), s))
        assertFalse(MediaCardPatch.appliesTo(card().copy(packageName = "other"), s))
        assertFalse(MediaCardPatch.appliesTo(card().copy(mode = IslandMode.Notification), s))
    }

    @Test
    fun noChangeKeepsSameList() {
        val repo = ColorIslandNotificationRepository()
        repo.postNotification(card())
        val before = repo.notifications.value
        repo.updateNotification("music") { it }
        assertSame(before, repo.notifications.value)
        assertNull(repo.notifications.value.single().largeIcon)
    }

    @Test
    fun mediaSessionFallbackRulesRespectStateAndDismissal() {
        val playingSnap = MediaSnapshot("com.sec.android.app.music", "Song A", "Artist", null, 180_000L, 1_000L, isPlaying = true)
        assertTrue(
            MediaSessionFallbackRules.shouldCreateFallbackCard(
                snapshot = playingSnap,
                existingNotifications = emptyList(),
                dismissedTitle = null,
                ownPackage = "com.victhorcaius.colorisland",
                serviceEnabled = true,
                musicDisabledEverywhere = false,
                disabledPackages = emptySet()
            )
        )
        // Dormant / paused sessions without an existing card must not spawn cards
        assertFalse(
            MediaSessionFallbackRules.shouldCreateFallbackCard(
                snapshot = playingSnap.copy(isPlaying = false),
                existingNotifications = emptyList(),
                dismissedTitle = null,
                ownPackage = "com.victhorcaius.colorisland",
                serviceEnabled = true,
                musicDisabledEverywhere = false,
                disabledPackages = emptySet()
            )
        )
        // Do not recreate if a notification-backed Music card already exists for that package
        assertFalse(
            MediaSessionFallbackRules.shouldCreateFallbackCard(
                snapshot = playingSnap,
                existingNotifications = listOf(card().copy(packageName = "com.sec.android.app.music")),
                dismissedTitle = null,
                ownPackage = "com.victhorcaius.colorisland",
                serviceEnabled = true,
                musicDisabledEverywhere = false,
                disabledPackages = emptySet()
            )
        )
        // Do not respawn dismissed song, but allow next song
        assertFalse(
            MediaSessionFallbackRules.shouldCreateFallbackCard(
                snapshot = playingSnap,
                existingNotifications = emptyList(),
                dismissedTitle = "Song A",
                ownPackage = "com.victhorcaius.colorisland",
                serviceEnabled = true,
                musicDisabledEverywhere = false,
                disabledPackages = emptySet()
            )
        )
        assertTrue(
            MediaSessionFallbackRules.shouldCreateFallbackCard(
                snapshot = playingSnap.copy(title = "Song B"),
                existingNotifications = emptyList(),
                dismissedTitle = "Song A",
                ownPackage = "com.victhorcaius.colorisland",
                serviceEnabled = true,
                musicDisabledEverywhere = false,
                disabledPackages = emptySet()
            )
        )

        val sessionCard = card().copy(
            key = MediaSessionFallbackRules.sessionCardKey("com.sec.android.app.music"),
            packageName = "com.sec.android.app.music"
        )
        assertFalse(MediaSessionFallbackRules.shouldRemoveSessionCard(sessionCard, playingSnap.copy(isPlaying = false, isSessionInactive = false)))
        assertTrue(MediaSessionFallbackRules.shouldRemoveSessionCard(sessionCard, playingSnap.copy(isPlaying = false, isSessionInactive = true)))
        assertFalse(MediaSessionFallbackRules.shouldRemoveSessionCard(card().copy(packageName = "com.sec.android.app.music"), playingSnap.copy(isPlaying = false, isSessionInactive = true)))
    }
}

class MediaOutputSwitcherTest {


}

class MediaOutputTest {







    private val dump = """
        MediaRouter2ServiceImpl
          MediaRoute2Info{ id=route-desktop, name=DESKTOP-K005R01, features=[], type=REMOTE_COMPUTER }
          MediaRoute2Info{ id=route-phone, name=Phone speaker, features=[], type=BUILTIN_SPEAKER }
          RoutingSessionInfo{ sessionId=s1, clientPackageName=com.spotify.music, selectedRoutes={route-desktop} }
          RoutingSessionInfo{ sessionId=s2, clientPackageName=com.other, selectedRoutes={route-phone} }
    """.trimIndent()


    private val spotifyRoute = "com.spotify.music/com.spotify.connect.mediarouteproviderapi.SpotifyMediaRouteProviderService"
}

class MediaTransportDetectorTest {
    @Test
    fun transportPlayersVsDownloads() {
        assertTrue(MediaTransportDetector.hasTransportButtons(listOf("Previous", "Pause", "Next", "Stop")))
        assertFalse(MediaTransportDetector.hasTransportButtons(listOf("Pause", "Cancel")))
        assertFalse(MediaTransportDetector.hasTransportButtons(emptyList()))
    }

}
