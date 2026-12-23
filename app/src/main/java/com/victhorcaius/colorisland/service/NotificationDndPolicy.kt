/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.util.runCatchingLogged
import com.victhorcaius.colorisland.util.toIslandMode

internal object NotificationDndPolicy {
    private const val TAG = "ColorIslandNotificationListener"

    /**
     * Do Not Disturb / a mode would silence [sbn]. What the user let through in the system settings (starred
     * callers, alarms, ...) is not blocked
     */
    fun isBlocked(
        service: NotificationListenerService,
        settings: ColorIslandSettings,
        sbn: StatusBarNotification,
        rankingMap: RankingMap? = null,
        filterOverride: Int? = null,
        capturedRanking: CapturedNotificationRanking? = null
    ): Boolean {
        val filter = filterOverride ?: runCatchingLogged(TAG, "Failed to get interruption filter") {
            service.currentInterruptionFilter
        }?.takeIf { it != NotificationListenerService.INTERRUPTION_FILTER_UNKNOWN }
            ?: runCatchingLogged(TAG, "Failed to get interruption filter from NotificationManager") {
                (service.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                    ?.currentInterruptionFilter
            } ?: NotificationListenerService.INTERRUPTION_FILTER_ALL

        if (filter == NotificationListenerService.INTERRUPTION_FILTER_ALL
            || filter == NotificationListenerService.INTERRUPTION_FILTER_UNKNOWN) {
            return false
        }

        val notification = sbn.notification ?: return true
        val mode = notification.toIslandMode(sbn)

        if (mode == IslandMode.Music || mode == IslandMode.Hotspot || mode == IslandMode.ScreenRecording
            || mode == IslandMode.AudioRecording) {
            return false
        }

        if (capturedRanking != null) {
            return !capturedRanking.matchesInterruptionFilter
        }
        val rMap = rankingMap ?: runCatchingLogged(TAG, "Failed to get current ranking") { service.currentRanking }
        if (rMap != null) {
            val ranking = NotificationListenerService.Ranking()
            if (rMap.getRanking(sbn.key, ranking)) {
                return !ranking.matchesInterruptionFilter()
            }
        }

        if (filter == NotificationListenerService.INTERRUPTION_FILTER_NONE) {
            return true
        }

        if (filter == NotificationListenerService.INTERRUPTION_FILTER_ALARMS) {
            return notification.category != Notification.CATEGORY_ALARM &&
                mode != IslandMode.Timer &&
                mode != IslandMode.Stopwatch
        }

        return true
    }
}

/** What the system says about a notification at the moment it arrives. */
internal data class CapturedNotificationRanking(val importance: Int, val matchesInterruptionFilter: Boolean) {
    companion object {
        fun of(key: String, vararg maps: NotificationListenerService.RankingMap?): CapturedNotificationRanking? {
            val ranking = NotificationListenerService.Ranking()
            if (maps.none { it?.getRanking(key, ranking) == true }) return null
            return CapturedNotificationRanking(ranking.channel?.importance ?: ranking.importance, ranking.matchesInterruptionFilter())
        }
    }
}
