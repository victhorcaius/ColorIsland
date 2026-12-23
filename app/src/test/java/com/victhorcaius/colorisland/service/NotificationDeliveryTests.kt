/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandTimings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRemovalRulesTest {





}

class PostedNotificationRulesTest {
    private fun sound(
        initial: Boolean = false,
        removed: Boolean = true,
        new: Boolean = true,
        mode: IslandMode = IslandMode.Notification,
        islandOnly: Boolean = false,
        recording: Boolean = false
    ) = PostedNotificationRules.shouldPlayIslandSound(initial, removed, new, mode, islandOnly, recording)

    @Test
    fun notificationSoundPolicy() {
        assertTrue(sound())

        assertFalse(sound(removed = false))

        assertFalse(sound(new = false))
        assertFalse(sound(initial = true))

        assertFalse(sound(mode = IslandMode.Music))
        assertTrue(sound(mode = IslandMode.Music, islandOnly = true))
        assertTrue(sound(mode = IslandMode.IncomingCall, islandOnly = true))

        assertFalse(sound(mode = IslandMode.DownloadUpload, islandOnly = true))
        assertFalse(sound(recording = true))
        assertFalse(sound(mode = IslandMode.ScreenRecording, islandOnly = true, recording = true))

        // Updated message alert on an existing chat key still sounds when not FLAG_ONLY_ALERT_ONCE
        assertTrue(
            PostedNotificationRules.shouldPlayIslandSound(
                isInitialSync = false,
                removedFromShade = true,
                isNewNotif = false,
                mode = IslandMode.Notification,
                shouldIslandOnly = true,
                isRecordingEvent = false,
                updatedAlert = true
            )
        )
    }

    @Test
    fun updatedAlertRuleRespectsOnlyAlertOnceAndReposts() {
        assertTrue(
            PostedNotificationRules.isUpdatedAlert(
                existingTimeMillis = 100L, existingTitle = "Alice", existingText = "Hi",
                newTimeMillis = 200L, newTitle = "Alice", newText = "How are you?",
                onlyAlertOnce = false, repostOfShownPost = false
            )
        )
        assertFalse(
            PostedNotificationRules.isUpdatedAlert(
                existingTimeMillis = 100L, existingTitle = "Alice", existingText = "Hi",
                newTimeMillis = 200L, newTitle = "Alice", newText = "How are you?",
                onlyAlertOnce = true, repostOfShownPost = false
            )
        )
        assertFalse(
            PostedNotificationRules.isUpdatedAlert(
                existingTimeMillis = 100L, existingTitle = "Alice", existingText = "Hi",
                newTimeMillis = 200L, newTitle = "Alice", newText = "How are you?",
                onlyAlertOnce = false, repostOfShownPost = true
            )
        )
        assertFalse(
            PostedNotificationRules.isUpdatedAlert(
                existingTimeMillis = 100L, existingTitle = "Alice", existingText = "Hi",
                newTimeMillis = 100L, newTitle = "Alice", newText = "Hi",
                onlyAlertOnce = false, repostOfShownPost = false
            )
        )
    }

    @Test fun musicReplacementPerApp() {
        assertTrue(PostedNotificationRules.isReplacedMusicCard(IslandMode.Music, "p", "old", "p", "new"))
        assertFalse(PostedNotificationRules.isReplacedMusicCard(IslandMode.Music, "p", "new", "p", "new"))
        assertFalse(PostedNotificationRules.isReplacedMusicCard(IslandMode.Music, "q", "old", "p", "new"))
        assertFalse(PostedNotificationRules.isReplacedMusicCard(IslandMode.Notification, "p", "old", "p", "new"))
    }

    @Test
    fun transferEndStates() {
        assertTrue(PostedNotificationRules.isTransferDone(true, false, 0, 0))
        assertTrue(PostedNotificationRules.isTransferDone(false, true, 0, 0))
        assertTrue(PostedNotificationRules.isTransferDone(false, false, 100, 100))
        assertTrue(PostedNotificationRules.isTransferDone(false, false, 120, 100))
        assertFalse(PostedNotificationRules.isTransferDone(false, false, 40, 100))
        assertFalse(PostedNotificationRules.isTransferDone(false, false, 0, 0))
        assertFalse(PostedNotificationRules.isTransferDone(false, false, 5, 0))
    }


    @Test fun lingerFailedImportedNormal() {
        assertEquals(IslandTimings.TRANSFER_FAILED_MS, PostedNotificationRules.transferLingerMs(true, true))
        assertEquals(IslandTimings.TRANSFER_FAILED_MS, PostedNotificationRules.transferLingerMs(true, false))
        assertEquals(IslandTimings.TRANSFER_DONE_IMPORTED_MS, PostedNotificationRules.transferLingerMs(false, true))
        assertEquals(IslandTimings.TRANSFER_DONE_MS, PostedNotificationRules.transferLingerMs(false, false))
    }

    @Test fun timerDoneWhenShadeStopped() {
        assertTrue(PostedNotificationRules.isTimerDone(true, null))
        assertTrue(PostedNotificationRules.isTimerDone(true, 0L))
        assertFalse(PostedNotificationRules.isTimerDone(true, 3_000L))
        assertFalse(PostedNotificationRules.isTimerDone(false, null))
        assertFalse(PostedNotificationRules.isTimerDone(false, 0L))
    }
}

class SuppressedKeysTest {
    private var now = 1_000L








}

class NotificationSoundRulesTest {

}
