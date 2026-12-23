/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.SystemClock;
import android.os.UserManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Lives in system UI, which is always there: brings the island's overlay service back when a cleaner, a crash or a
 * settings change took it away. Only the switch inside the app ends that ([setOn] false).
 */
final class IslandGuard {
    private static final long SETTLE_MS = 400L;
    private static final long AFTER_BOOT_MS = 12_000L;
    private static final long REENABLE_GAP_MS = 700L;
    private static final long REENABLE_MIN_MS = 3_000L;
    /** The app sees to it itself first. */
    private static final long ALIVE_MS = 20_000L;
    /** Waits before each try at a service that is switched on but not running, the last one repeats. */
    private static final long[] RETRY_MS = {6_000L, 20_000L, 60_000L, 300_000L, 900_000L};

    private final Context context;
    private final Handler handler;
    private final ComponentName service = new ComponentName(LinkContract.APP, LinkContract.OVERLAY_SERVICE);
    /** The app is gone from the phone. */
    private final Runnable uninstalled;
    private final Runnable check = this::check;
    private final Runnable recheck = () -> schedule(0L);
    private int tries;
    private boolean watching;
    private long quietUntil;
    private long addedAt = -REENABLE_MIN_MS;

    IslandGuard(Context context, Handler handler, Runnable uninstalled) {
        this.context = context;
        this.handler = handler;
        this.uninstalled = uninstalled;
    }

    void start() {
        try {
            context.getContentResolver().registerContentObserver(
                    Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false,
                    new ContentObserver(handler) {
                        @Override
                        public void onChange(boolean self) {
                            schedule(SETTLE_MS);
                        }
                    });
            watching = true;
            IntentFilter unlocked = new IntentFilter(Intent.ACTION_USER_UNLOCKED);
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    schedule(AFTER_BOOT_MS);
                }
            }, unlocked, null, handler);
        } catch (Throwable error) {
            IslandHook.log("guard could not start", error);
        }
        schedule(SystemClock.elapsedRealtime() < 120_000L ? AFTER_BOOT_MS * 2 : RETRY_MS[0]);
    }

    /** The app said whether it wants to be kept running. */
    void setOn(boolean on) {
        if (on() == on) return;
        try {
            Settings.Global.putInt(context.getContentResolver(), LinkContract.GUARD, on ? 1 : 0);
        } catch (Throwable error) {
            IslandHook.log("guard flag not written", error);
        }
    }

    /** The app's process is there. That may be its other half only, so whether the island is bound is looked at a little later. */
    void alive() {
        tries = 0;
        quietUntil = 0L;
        handler.removeCallbacks(recheck);
        schedule(ALIVE_MS);
    }

    /** The app's process ended. */
    void lost() {
        tries = 0;
        quietUntil = 0L;
        schedule(RETRY_MS[0] / 2);
    }

    private void schedule(long delayMs) {
        handler.removeCallbacks(check);
        handler.postDelayed(check, delayMs);
    }

    private boolean on() {
        return Settings.Global.getInt(context.getContentResolver(), LinkContract.GUARD, 0) == 1;
    }

    private void check() {
        try {
            UserManager users = context.getSystemService(UserManager.class);
            // before the first unlock the app cannot run, ACTION_USER_UNLOCKED comes back here
            if (users != null && !users.isUserUnlocked()) return;
            if (!installed()) {
                uninstalled.run();
                return;
            }
            if (!watching || !on()) return;
            ContentResolver resolver = context.getContentResolver();
            String enabled = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            long now = SystemClock.elapsedRealtime();
            if (!contains(enabled, service)) {
                // somebody who keeps on removing it does not get a race out of this
                if (now - addedAt < REENABLE_MIN_MS) {
                    schedule(REENABLE_MIN_MS);
                    return;
                }
                addedAt = now;
                write(resolver, with(enabled, service));
                IslandHook.log("overlay service switched on again");
                next();
                return;
            }
            if (running()) {
                tries = 0;
                return;
            }
            // Being bound: the wait that is running looks again
            if (now < quietUntil) return;
            if (tries > 0) {
                // Switched on but not bound: off and on again makes the system bind it anew
                write(resolver, without(enabled, service));
                handler.postDelayed(() -> {
                    try {
                        String list = Settings.Secure.getString(
                                resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
                        if (on() && !contains(list, service)) write(resolver, with(list, service));
                    } catch (Throwable error) {
                        IslandHook.log("overlay service not switched on", error);
                    }
                }, REENABLE_GAP_MS);
                IslandHook.log("overlay service started again, try " + tries);
            }
            next();
        } catch (Throwable error) {
            IslandHook.log("guard check failed", error);
        }
    }

    private void next() {
        long wait = RETRY_MS[Math.min(tries, RETRY_MS.length - 1)];
        tries++;
        quietUntil = SystemClock.elapsedRealtime() + wait;
        // later than the observer's own answer to the write above
        handler.removeCallbacks(recheck);
        handler.postDelayed(recheck, wait + 50L);
    }

    private boolean installed() {
        try {
            context.getPackageManager().getServiceInfo(service, PackageManager.MATCH_DISABLED_COMPONENTS);
            return true;
        } catch (PackageManager.NameNotFoundException gone) {
            return false;
        }
    }

    /** Whether the accessibility manager has the overlay service bound now. */
    private boolean running() {
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        if (manager == null) return true;
        List<AccessibilityServiceInfo> bound =
                manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        for (AccessibilityServiceInfo info : bound) {
            ResolveInfo resolve = info.getResolveInfo();
            if (resolve != null && resolve.serviceInfo != null
                    && service.getPackageName().equals(resolve.serviceInfo.packageName)
                    && service.getClassName().equals(resolve.serviceInfo.name)) return true;
        }
        return false;
    }

    private static void write(ContentResolver resolver, String list) {
        Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list);
        if (!TextUtils.isEmpty(list)) Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1);
    }

    static List<String> entries(String list) {
        List<String> out = new ArrayList<>();
        if (list == null) return out;
        for (String entry : list.split(":")) {
            if (!entry.trim().isEmpty() && !"null".equals(entry.trim())) out.add(entry.trim());
        }
        return out;
    }

    static boolean contains(String list, ComponentName service) {
        for (String entry : entries(list)) {
            if (service.equals(ComponentName.unflattenFromString(entry))) return true;
        }
        return false;
    }

    static String with(String list, ComponentName service) {
        List<String> out = entries(without(list, service));
        out.add(service.flattenToString());
        return TextUtils.join(":", out);
    }

    static String without(String list, ComponentName service) {
        List<String> out = new ArrayList<>();
        for (String entry : entries(list)) {
            if (!service.equals(ComponentName.unflattenFromString(entry))) out.add(entry);
        }
        return TextUtils.join(":", out);
    }
}
