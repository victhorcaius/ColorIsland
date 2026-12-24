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
import android.app.Activity
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Everything the island needs to be allowed. All of it is granted together, or one by one by hand. */
enum class IslandGrant {
    Accessibility, NotificationAccess, Overlay, Notifications, Battery, Bluetooth, WifiName, Usage, DoNotDisturb,
    SystemSettings;

    /** Without these there is no island; the others only make it complete. */
    val needed: Boolean get() = this == Accessibility || this == NotificationAccess || this == Overlay

    fun granted(context: Context): Boolean = quietly(false) {
        when (this) {
            Accessibility -> context.isOverlayAccessibilityServiceEnabled()
            NotificationAccess -> isListenerEnabled(context)
            Overlay -> Settings.canDrawOverlays(context)
            Notifications -> context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            Battery -> context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName)
            Bluetooth -> Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.has(Manifest.permission.BLUETOOTH_CONNECT)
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

/** Grants the island its permissions through the debugging shell. */
object IslandGrants {
    private const val TAG = "IslandGrants"
    private const val SETTLE_MS = 250L
    private const val SETTLE_TRIES = 8

    fun missing(context: Context): List<IslandGrant> = IslandGrant.entries.filterNot { it.granted(context) }

    /** Whether something can grant them now. */
    fun possible(): Boolean = ShellAccess.hasPermission()

    /** Grants everything and returns what is still missing afterwards. */
    suspend fun grantAll(context: Context): List<IslandGrant> = withContext(Dispatchers.IO) {
        if (ShellAccess.hasPermission()) {
            // One after another in one shell: a step this phone does not know must not stop the others
            ShellAccess.runShellForOutput(commands(context).joinToString("; ") + "; true")
                .onFailure { AppLogRecorder.w(TAG, "grants through the shell failed", it) }
        }
        val missing = settled(context)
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

    /** The page of the phone's settings where [grant] can be given by hand. */
    fun open(activity: Activity, grant: IslandGrant) {
        val own = Uri.fromParts("package", activity.packageName, null)
        val listener = ComponentName(activity.packageName, AppComponents.LISTENER_SERVICE)
        when (grant) {
            IslandGrant.Bluetooth -> return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ask(activity, Manifest.permission.BLUETOOTH_CONNECT) else Unit
            IslandGrant.WifiName -> return ask(activity, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            else -> Unit
        }
        val pages = when (grant) {
            IslandGrant.Accessibility -> listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            IslandGrant.NotificationAccess -> listOf(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener.flattenToString()),
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            )
            IslandGrant.Overlay -> listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, own))
            IslandGrant.Notifications -> listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
            IslandGrant.Battery -> listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, own), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            )
            IslandGrant.Usage -> listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, own), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            IslandGrant.DoNotDisturb -> listOf(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            IslandGrant.SystemSettings -> listOf(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, own))
            IslandGrant.Bluetooth, IslandGrant.WifiName -> emptyList()
        } + Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own)
        pages.firstOrNull { page -> quietly(false) { activity.startActivity(page); true } }
    }

    private fun ask(activity: Activity, vararg permissions: String) = activity.requestPermissions(permissions, 1)

    /** Android 13 and later lock accessibility and notification access for an app that did not come from a store. */
    fun openAppPage(activity: Activity) {
        quietly { activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))) }
    }
}
