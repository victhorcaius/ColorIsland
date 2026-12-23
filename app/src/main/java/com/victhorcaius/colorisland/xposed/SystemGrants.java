/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.UserHandle;
import android.provider.Settings;

import de.robv.android.xposed.XposedHelpers;

/** In the system server: gives the island what its setup would otherwise ask a root shell for. */
final class SystemGrants {
    /** Operations without a permission dialog of their own; one the phone does not know is skipped. */
    private static final String[] OPS = {
            "android:access_restricted_settings", "android:system_alert_window", "android:write_settings",
            "android:get_usage_stats", "android:run_in_background", "android:run_any_in_background",
            "android:receive_sensitive_notifications"
    };

    private SystemGrants() {
    }

    private interface Step {
        void run() throws Throwable;
    }

    /** The caller has cleared the calling identity. Returns how many of the steps that count went wrong. */
    static int all(Context context, int uid) {
        String app = LinkContract.APP;
        PackageManager packages = context.getPackageManager();
        AppOpsManager ops = context.getSystemService(AppOpsManager.class);
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        for (String op : OPS) {
            quietly(() -> XposedHelpers.callMethod(ops, "setMode", op, uid, app, AppOpsManager.MODE_ALLOWED));
        }
        try {
            PackageInfo info = packages.getPackageInfo(app, PackageManager.GET_PERMISSIONS);
            UserHandle user = UserHandle.getUserHandleForUid(uid);
            if (info.requestedPermissions != null) {
                for (String permission : info.requestedPermissions) {
                    // Those that are not for granting at run time say so and stay as they are
                    quietly(() -> XposedHelpers.callMethod(
                            packages, "grantRuntimePermission", app, permission, user));
                }
            }
        } catch (Throwable error) {
            IslandHook.log("permissions not listed", error);
        }
        int failed = 0;
        ComponentName overlay = new ComponentName(app, LinkContract.OVERLAY_SERVICE);
        failed += step("accessibility", () -> {
            ContentResolver resolver = context.getContentResolver();
            String list = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (!IslandGuard.contains(list, overlay)) {
                Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                        IslandGuard.with(list, overlay));
            }
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        });
        ComponentName listener = new ComponentName(app, LinkContract.LISTENER_SERVICE);
        failed += step("notification listener", () -> XposedHelpers.callMethod(
                notifications, "setNotificationListenerAccessGranted", listener, true));
        failed += step("do not disturb", () -> XposedHelpers.callMethod(
                notifications, "setNotificationPolicyAccessGranted", app, true));
        failed += step("battery", () -> XposedHelpers.callMethod(
                context.getSystemService("power_exemption"), "addToPermanentAllowList", app));
        return failed;
    }

    /** Taken and given again, which makes the system let go of the listener and bind it anew. */
    static int renewListener(Context context) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        ComponentName listener = new ComponentName(LinkContract.APP, LinkContract.LISTENER_SERVICE);
        return step("notification listener", () -> {
            XposedHelpers.callMethod(notifications, "setNotificationListenerAccessGranted", listener, false);
            Thread.sleep(300L);
            XposedHelpers.callMethod(notifications, "setNotificationListenerAccessGranted", listener, true);
        });
    }

    private static int step(String name, Step step) {
        try {
            step.run();
            return 0;
        } catch (Throwable error) {
            IslandHook.log("not granted: " + name, error);
            return 1;
        }
    }

    private static void quietly(Step step) {
        try {
            step.run();
        } catch (Throwable ignored) {
            // not on this phone, or not for granting
        }
    }
}
