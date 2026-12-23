/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.content.Context
import android.provider.Settings
import android.service.notification.StatusBarNotification
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.NotificationFilter
import com.victhorcaius.colorisland.util.StaleCardSweep
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.runCatchingLogged
import com.victhorcaius.colorisland.util.toIslandMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Which active notifications the island picks up from the shade, by mode. */
internal object ShadeSyncRules {
    /** Waits between the passes that catch up on what the first one missed after a connect. */
    val INITIAL_RESYNC_DELAYS_MS = longArrayOf(1_500L, 3_500L)
}

/** What the sync needs from the listener service: the shade, the live settings and the three things it does to a card. */
internal interface ShadeSyncHost {
    fun readActive(): Array<StatusBarNotification>?

    /** The settings the listener works with; the sync refreshes them from the repository on a full pass. */
    var settings: ColorIslandSettings

    fun overlayReady(): Boolean
    fun accessibilityEnabled(): Boolean
    fun alreadyShown(sbn: StatusBarNotification): Boolean
    fun dropCard(key: String)
    fun post(sbn: StatusBarNotification, settings: ColorIslandSettings)
}

/**
 * Brings the island in line with the notifications in the system shade: the sync after the listener connects or the
 * island turns on, its later passes, the 2 import commands and the sweep of cards whose notification is gone.
 * It reads the shade and decides what to post; posting, hiding the system copy and dropping a card go through the
 * [ShadeSyncHost] the listener service implements, so the service keeps the listener lifecycle and the jobs.
 */
internal class NotificationShadeSync(
    private val context: Context,
    private val repository: ColorIslandSettingsRepository,
    private val notificationRepository: INotificationRepository,
    private val admission: NotificationAdmission,
    private val host: ShadeSyncHost
) {
    private val packageName: String get() = context.packageName

    suspend fun initialSync(trigger: String, onlyMissing: Boolean) {
        val settings = repository.settings.first()
        host.settings = settings
        if (!settings.enabled) {
            AppLogRecorder.i("ListenerLifecycle", "initial sync ($trigger) skipped: the island is switched off")
            return
        }

        val overlayReady = host.overlayReady()
        AppLogRecorder.i(
            "ListenerLifecycle",
            "initial sync ($trigger): overlayReady=$overlayReady (accessibilityService=${host.accessibilityEnabled()}, canDrawOverlays=${Settings.canDrawOverlays(context)})" +
                " shadeCount=${quietly { host.readActive()?.size }}"
        )
        val active = runCatchingLogged(TAG, "Failed to get active notifications") {
            host.readActive()?.toList()
        }?.filter { it.packageName != packageName }
            ?.filterNot { admission.shouldSuppress(it) }
            ?.filter { sbn ->
                !onlyMissing || notificationRepository.notifications.value.none { it.key == sbn.key }
            }
            ?.sortedBy { it.postTime }
            .orEmpty()

        active.forEach { sbn ->
            val mode = sbn.notification.toIslandMode(sbn)
            // What is going on now belongs on the island; messages from before are no news any more
            if (!NotificationModeRules.isPersistent(mode)) {
                return@forEach
            }
            host.post(sbn, settings)
        }
        sweepStaleCards()
        for (waitMs in ShadeSyncRules.INITIAL_RESYNC_DELAYS_MS) {
            delay(waitMs)
            resyncMissingPersistentCards()
        }
    }

    private fun resyncMissingPersistentCards() {
        val settings = host.settings
        if (!settings.enabled) return
        val stored = notificationRepository.notifications.value.mapTo(HashSet()) { it.key }
        val missing = runCatchingLogged(TAG, "Failed to get active notifications for the startup re-sync") {
            host.readActive()?.toList()
        }.orEmpty()
            .filter { it.packageName != packageName && it.key !in stored }
            .filterNot { admission.shouldSuppress(it) }
            .filter { sbn ->
                val mode = sbn.notification.toIslandMode(sbn)
                NotificationModeRules.isPersistent(mode)
            }
            .sortedBy { it.postTime }
        if (missing.isEmpty()) return
        AppLogRecorder.i(
            "ListenerLifecycle",
            "startup re-sync imported ${missing.size} card(s) the first pass missed: ${missing.map { it.key }}"
        )
        missing.forEach { host.post(it, settings) }
    }

    private fun sweepStaleCards() {
        val activeKeys = runCatchingLogged(TAG, "Stale card sweep could not read the shade") {
            host.readActive()?.mapTo(HashSet()) { it.key }
        } ?: return // the shade could not be read: drop nothing
        val stale = StaleCardSweep.keysToDrop(notificationRepository.notifications.value, activeKeys)
        stale.forEach { key ->
            host.dropCard(key)
            notificationRepository.removeNotification(key)
        }
        if (stale.isNotEmpty()) {
            AppLogRecorder.i("ListenerLifecycle", "stale card sweep dropped ${stale.size}: $stale")
        }
    }

    private companion object {
        const val TAG = "ColorIslandNotificationListener"
    }
}
