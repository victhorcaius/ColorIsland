/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Everything the island needs to be allowed. All of it is granted together and the app opens only with all of it. */
enum class IslandGrant {
    Accessibility, NotificationAccess, Overlay, Notifications, Battery, Bluetooth, WifiName, Usage, DoNotDisturb,
    SystemSettings;

    fun granted(context: Context): Boolean = quietly(false) {
        when (this) {
            Accessibility -> context.isOverlayAccessibilityServiceEnabled()
            NotificationAccess -> isListenerEnabled(context)
            Overlay -> Settings.canDrawOverlays(context)
            Notifications -> context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            Battery -> context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName)
            Bluetooth -> context.has(Manifest.permission.BLUETOOTH_CONNECT)
            WifiName -> context.has(Manifest.permission.ACCESS_FINE_LOCATION)
            Usage -> context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            ) == AppOpsManager.MODE_ALLOWED
            DoNotDisturb -> context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
            SystemSettings -> Settings.System.canWrite(context)
        }
    }

    private fun isListenerEnabled(context: Context): Boolean {
        val expected = ComponentName(context.packageName, AppComponents.LISTENER_SERVICE)
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        return enabled?.split(':')?.any { ComponentName.unflattenFromString(it) == expected } == true
    }

    private fun Context.has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}

/** Grants the island its permissions, with root or through the module in the system server. */
object IslandGrants {
    private const val TAG = "IslandGrants"
    private const val SETTLE_MS = 250L
    private const val SETTLE_TRIES = 8

    fun missing(context: Context): List<IslandGrant> = IslandGrant.entries.filterNot { it.granted(context) }

    /** Whether something can grant them now. */
    fun possible(): Boolean = RootShell.report.value.state == RootShell.State.Ready || ModuleLink.status.value.server

    /** Grants everything and returns what is still missing afterwards. */
    suspend fun grantAll(context: Context): List<IslandGrant> = withContext(Dispatchers.IO) {
        if (RootAccess.hasPermission()) {
            // One after another in one shell: a step this phone does not know must not stop the others
            RootAccess.runShellForOutput(commands(context).joinToString("; ") + "; true")
                .onFailure { AppLogRecorder.w(TAG, "grants through root failed", it) }
        }
        var missing = settled(context)
        if (missing.isNotEmpty() && ModuleLink.grantAll()) missing = settled(context)
        if (missing.isNotEmpty()) AppLogRecorder.w(TAG, "still missing: $missing")
        missing
    }

    /** Some grants show a moment later. */
    private suspend fun settled(context: Context): List<IslandGrant> {
        repeat(SETTLE_TRIES) {
            if (missing(context).isEmpty()) return emptyList()
            delay(SETTLE_MS)
        }
        return missing(context)
    }

    private fun commands(context: Context): List<String> {
        val pkg = context.packageName
        val overlay = "$pkg/${AppComponents.OVERLAY_SERVICE}"
        val listener = "$pkg/${AppComponents.LISTENER_SERVICE}"
        val services = quietly {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.orEmpty()
        return shellCommands(pkg, listener, mergeColonSeparated(services, overlay))
    }

    internal fun shellCommands(pkg: String, listener: String, accessibilityServices: String): List<String> = listOf(
        // Accessibility and notification access cannot be switched on while this is still restricted
        "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
        "appops set $pkg SYSTEM_ALERT_WINDOW allow",
        "appops set $pkg WRITE_SETTINGS allow",
        "appops set $pkg GET_USAGE_STATS allow",
        "appops set $pkg POST_NOTIFICATION allow",
        "appops set $pkg RUN_IN_BACKGROUND allow",
        "appops set $pkg RUN_ANY_IN_BACKGROUND allow",
        "appops set $pkg RECEIVE_SENSITIVE_NOTIFICATIONS allow",
        "pm grant $pkg android.permission.POST_NOTIFICATIONS",
        "pm grant $pkg android.permission.BLUETOOTH_CONNECT",
        "pm grant $pkg android.permission.ACCESS_COARSE_LOCATION",
        "pm grant $pkg android.permission.ACCESS_FINE_LOCATION",
        "pm grant $pkg android.permission.RECEIVE_SENSITIVE_NOTIFICATIONS",
        "pm grant $pkg android.permission.WRITE_SECURE_SETTINGS",
        "settings put secure enabled_accessibility_services ${shellQuote(accessibilityServices)}",
        "settings put secure accessibility_enabled 1",
        "cmd notification allow_listener $listener",
        "cmd notification allow_dnd $pkg",
        "am set-standby-bucket $pkg active",
        "dumpsys deviceidle whitelist +$pkg"
    )

    internal fun mergeColonSeparated(currentList: String, newEntry: String): String {
        val entries = currentList.split(':').filter { it.isNotBlank() && it != "null" }
        return (if (newEntry in entries) entries else entries + newEntry).joinToString(":")
    }
}
