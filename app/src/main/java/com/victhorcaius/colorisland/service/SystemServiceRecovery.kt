/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.runCatchingLogged

/** Reconnects system-managed services after Android clears the package's force-stopped state. */
object SystemServiceRecovery {
    fun requestRecovery(context: Context) {
        try {
            val appContext = context.applicationContext
            requestNotificationListenerRebind(appContext)

            OverlayCare.look(asked = true)
        } catch (e: Exception) {
            AppLogRecorder.e(TAG, "System-service recovery failed", e)
        }
    }

    private fun requestNotificationListenerRebind(context: Context) {
        if (!isNotificationListenerPermissionGranted(context) ||
            ColorIslandNotificationListenerService.isSystemConnected
        ) return

        runCatchingLogged(TAG, "Notification-listener rebind failed") {
            NotificationListenerService.requestRebind(
                ComponentName(context, ColorIslandNotificationListenerService::class.java)
            )
        }
    }

    private fun isNotificationListenerPermissionGranted(context: Context): Boolean {
        val expected = ComponentName(context, ColorIslandNotificationListenerService::class.java)
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return enabledListeners.split(':').any {
            ComponentName.unflattenFromString(it) == expected
        }
    }

    private const val TAG = "SystemServiceRecovery"
}
