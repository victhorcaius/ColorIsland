/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.app.NotificationManager;
import android.os.IBinder;
import android.os.Parcel;
import android.service.notification.NotificationListenerService;
import android.service.notification.NotificationListenerService.Ranking;
import android.service.notification.NotificationListenerService.RankingMap;
import android.service.notification.StatusBarNotification;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * System UI always hears of every notification. While the system does not bind the app's own listener, this hands them on
 * to the app, so the island never goes without. It changes nothing about them and does nothing while it is not asked to.
 */
final class NotificationRelay {
    private static final String LISTENER = "com.android.systemui.statusbar.NotificationListener";

    private final ClassLoader loader;
    private final ExecutorService line = Executors.newSingleThreadExecutor();
    private volatile NotificationListenerService listener;
    private volatile IBinder app;
    private volatile boolean on;

    NotificationRelay(ClassLoader loader) {
        this.loader = loader;
    }

    boolean hook() {
        Class<?> type = XposedHelpers.findClassIfExists(LISTENER, loader);
        if (type == null || !NotificationListenerService.class.isAssignableFrom(type)) return false;
        XposedBridge.hookAllConstructors(type, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                listener = (NotificationListenerService) param.thisObject;
            }
        });
        XposedHelpers.findAndHookMethod(type, "onNotificationPosted", StatusBarNotification.class, RankingMap.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        listener = (NotificationListenerService) param.thisObject;
                        if (on) post((StatusBarNotification) param.args[0], (RankingMap) param.args[1], false);
                    }
                });
        XposedHelpers.findAndHookMethod(type, "onNotificationRemoved", StatusBarNotification.class, RankingMap.class,
                int.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (on) removed((StatusBarNotification) param.args[0], (Integer) param.args[2]);
                    }
                });
        return true;
    }

    /** Main thread. */
    void set(IBinder to, boolean wanted) {
        boolean fresh = wanted && (!on || to != app);
        app = to;
        on = wanted && to != null;
        if (!fresh || !on) return;
        NotificationListenerService known = listener;
        if (known == null) return;
        try {
            StatusBarNotification[] all = known.getActiveNotifications();
            if (all == null) return;
            RankingMap ranking = known.getCurrentRanking();
            for (StatusBarNotification one : all) post(one, ranking, true);
        } catch (Throwable error) {
            IslandHook.log("notifications in the shade not passed on", error);
        }
    }

    void cancel(String key) {
        NotificationListenerService known = listener;
        if (known == null || key == null) return;
        try {
            known.cancelNotification(key);
        } catch (Throwable error) {
            IslandHook.log("notification not cancelled", error);
        }
    }

    private void post(StatusBarNotification sbn, RankingMap map, boolean old) {
        if (sbn == null || LinkContract.APP.equals(sbn.getPackageName()) && !LinkContract.DEMO_TAG.equals(sbn.getTag())) return;
        int importance = NotificationManager.IMPORTANCE_DEFAULT;
        boolean allowed = true;
        Ranking ranking = new Ranking();
        if (map != null && map.getRanking(sbn.getKey(), ranking)) {
            importance = ranking.getImportance();
            allowed = ranking.matchesInterruptionFilter();
        }
        int level = importance;
        boolean loud = allowed;
        line.execute(() -> {
            if (hand(sbn, level, loud, old, false)) return;
            // Too much in it for one parcel: once more without the pictures
            try {
                hand((StatusBarNotification) XposedHelpers.callMethod(sbn, "cloneLight"), level, loud, old, true);
            } catch (Throwable error) {
                IslandHook.log("notification not passed on", error);
            }
        });
    }

    private boolean hand(StatusBarNotification sbn, int importance, boolean loud, boolean old, boolean last) {
        return tell(LinkContract.TX_POSTED, last, data -> {
            sbn.writeToParcel(data, 0);
            data.writeInt(importance);
            data.writeInt(loud ? 1 : 0);
            data.writeInt(old ? 1 : 0);
        });
    }

    private void removed(StatusBarNotification sbn, int reason) {
        if (sbn == null) return;
        line.execute(() -> tell(LinkContract.TX_REMOVED, true, data -> {
            data.writeString(sbn.getKey());
            data.writeInt(reason);
        }));
    }

    private interface Writer {
        void write(Parcel data);
    }

    /** Off the main thread and oneway: the shade never waits for the island. */
    private boolean tell(int code, boolean last, Writer writer) {
        IBinder to = app;
        if (to == null) return true;
        Parcel data = Parcel.obtain();
        try {
            writer.write(data);
            return to.transact(code, data, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable error) {
            if (last) IslandHook.log("notification not passed on: " + error);
            return false;
        } finally {
            data.recycle();
        }
    }
}
