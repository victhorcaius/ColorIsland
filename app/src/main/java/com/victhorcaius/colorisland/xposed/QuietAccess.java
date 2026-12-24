/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.content.ComponentName;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteCallbackList;
import android.os.RemoteException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * The island needs an accessibility service for its window alone. But as long as any such service runs, Android tells every
 * app on the phone that accessibility is on, and each of them then describes its whole screen again and again for somebody
 * who does not listen. Here the apps are told that it is off, for as long as the island's service is the only one.
 *
 * System UI and the island itself still hear the truth. As the other apps no longer say which window is whose, the app in
 * front is told from here instead ({@link LinkContract#TX_FRONT}), the moment it changes.
 */
final class QuietAccess {
    private static final String MANAGER = "com.android.server.accessibility.AccessibilityManagerService";
    private static final String STATE = "com.android.server.accessibility.AccessibilityUserState";
    private static final String TASKS = "com.android.server.wm.ActivityTaskManagerService";
    /** AccessibilityManager.STATE_FLAG_ACCESSIBILITY_ENABLED */
    private static final int ENABLED = 1;

    private static volatile boolean quiet;
    private static volatile IBinder app;
    private static volatile Object manager;
    private static volatile String front;
    /** What the state would be without all this. */
    private static volatile int honest;
    private static boolean complete;

    private QuietAccess() {
    }

    static void install(ClassLoader loader) {
        Class<?> managers = XposedHelpers.findClassIfExists(MANAGER, loader);
        Class<?> states = XposedHelpers.findClassIfExists(STATE, loader);
        Class<?> tasks = XposedHelpers.findClassIfExists(TASKS, loader);
        if (managers == null || states == null || tasks == null) return;
        XposedBridge.hookAllConstructors(managers, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                manager = param.thisObject;
            }
        });
        int fronts = XposedBridge.hookAllMethods(tasks, "setLastResumedActivityUncheckLocked", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    tellFront((String) XposedHelpers.getObjectField(param.args[0], "packageName"));
                } catch (Throwable error) {
                    lost("app in front not read", error);
                }
            }
        }).size();
        int sends = XposedBridge.hookAllMethods(managers, "sendStateToAllClients", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!quiet) return;
                try {
                    tellTheTruth(param.thisObject, (Integer) param.args[1]);
                } catch (Throwable error) {
                    lost("state not sent", error);
                }
            }
        }).size();
        int reads = XposedBridge.hookAllMethods(states, "getClientStateLocked", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object result = param.getResult();
                if (!(result instanceof Integer)) return;
                honest = (Integer) result;
                // An automation tool of Android itself is listening
                if (!quiet || param.args.length > 0 && Boolean.TRUE.equals(param.args[0])) return;
                try {
                    if (onlyIsland(param.thisObject) && !hearsTheTruth(Binder.getCallingUid())) {
                        param.setResult(honest & ~ENABLED);
                    }
                } catch (Throwable error) {
                    lost("accessibility state not read", error);
                }
            }
        }).size();
        complete = fronts > 0 && sends > 0 && reads > 0;
        IslandHook.log("system server: quiet accessibility " + (complete ? "possible" : "not possible"));
    }

    /** The app asks for it, or no longer wants it. False when this phone cannot do it. */
    static boolean set(IBinder link, boolean on) {
        if (on && (!complete || manager == null || link == null)) return false;
        app = on ? link : null;
        if (on) {
            try {
                link.linkToDeath(() -> {
                    // Whoever has taken its place since then is not meant
                    if (app != link) return;
                    app = null;
                    quiet = false;
                    refresh();
                }, 0);
            } catch (RemoteException gone) {
                app = null;
                return false;
            }
        }
        if (quiet != on) {
            quiet = on;
            refresh();
        }
        if (on && front != null) send(front);
        return true;
    }

    /** Something here is not as expected: back to how Android does it. */
    private static void lost(String what, Throwable error) {
        complete = false;
        quiet = false;
        IslandHook.log(what + ", accessibility is told as usual again", error);
    }

    private static void refresh() {
        Object now = manager;
        if (now == null) return;
        long identity = Binder.clearCallingIdentity();
        try {
            synchronized (XposedHelpers.getObjectField(now, "mLock")) {
                XposedHelpers.callMethod(
                        now, "scheduleUpdateClientsIfNeededLocked", XposedHelpers.callMethod(now, "getCurrentUserStateLocked"));
            }
        } catch (Throwable error) {
            IslandHook.log("apps not told about accessibility", error);
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }

    private static boolean onlyIsland(Object state) {
        List<Object> services = new ArrayList<>((Collection<?>) XposedHelpers.getObjectField(state, "mBoundServices"));
        for (Object service : services) {
            if (!isIsland((ComponentName) XposedHelpers.callMethod(service, "getComponentName"))) return false;
        }
        for (Object binding : (Collection<?>) XposedHelpers.getObjectField(state, "mBindingServices")) {
            if (!isIsland((ComponentName) binding)) return false;
        }
        return true;
    }

    private static boolean isIsland(ComponentName service) {
        return service != null && LinkContract.APP.equals(service.getPackageName());
    }

    // ---- who hears the truth

    private static volatile int systemUi = -1;
    private static volatile int island = -1;

    static void know(int systemUiUid, int islandUid) {
        systemUi = systemUiUid;
        island = islandUid;
    }

    private static boolean hearsTheTruth(int uid) {
        return uid >= 0 && (uid == systemUi || uid == island);
    }

    /** After everybody was told that it is off: not so for those who need it. */
    private static void tellTheTruth(Object manager, int user) {
        tellTheTruth((RemoteCallbackList<?>) XposedHelpers.getObjectField(manager, "mGlobalClients"));
        Object state = XposedHelpers.callMethod(manager, "getUserState", user);
        tellTheTruth((RemoteCallbackList<?>) XposedHelpers.getObjectField(state, "mUserClients"));
    }

    private static void tellTheTruth(RemoteCallbackList<?> clients) {
        for (int i = clients.getRegisteredCallbackCount() - 1; i >= 0; i--) {
            Object client = clients.getRegisteredCallbackCookie(i);
            if (client == null || !hearsTheTruth(XposedHelpers.getIntField(client, "mUid"))) continue;
            XposedHelpers.callMethod(XposedHelpers.getObjectField(client, "mCallback"), "setState", honest);
        }
    }

    // ---- the app in front

    private static void tellFront(String name) {
        if (name == null || name.equals(front)) return;
        front = name;
        if (quiet) send(name);
    }

    /** Oneway: the window manager holds its lock here. */
    private static void send(String name) {
        IBinder to = app;
        if (to == null) return;
        Parcel data = Parcel.obtain();
        try {
            data.writeString(name);
            to.transact(LinkContract.TX_FRONT, data, null, IBinder.FLAG_ONEWAY);
        } catch (RemoteException gone) {
            app = null;
        } finally {
            data.recycle();
        }
    }
}
