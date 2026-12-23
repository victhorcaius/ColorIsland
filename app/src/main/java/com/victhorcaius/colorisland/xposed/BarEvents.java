/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.os.Handler;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Whether the status bar is on the screen, told the moment system UI hears of it, and the wish that a bar that was swiped
 * in stays while the island is in use. Both matter on a screen that lies on its side, in a game or a video.
 */
final class BarEvents {
    private static final String QUEUE = "com.android.systemui.statusbar.CommandQueue";
    private static final String MODE = "com.android.systemui.statusbar.data.repository.StatusBarModePerDisplayRepositoryImpl";
    private static final String AUTO_HIDE = "com.android.systemui.statusbar.phone.AutoHideController";
    /** WindowInsets.Type.statusBars() */
    private static final int STATUS_BARS = 1;
    /** Where the wanted bars stand among the arguments of onSystemBarAttributesChanged. */
    private static final int WANTED_ARGUMENT = 5;
    private static final long HIDE_AFTER_MS = 1_200L;

    interface Listener {
        void onBar(boolean shown);
    }

    private final ClassLoader loader;
    private final Listener listener;
    private final List<WeakReference<Object>> hiders = new ArrayList<>();
    private final Set<Class<?>> hooked = new HashSet<>();

    /** The app in front wants a status bar. */
    private boolean wanted = true;
    /** The user has swiped it in for a moment. */
    private boolean swipedIn;
    private volatile boolean held;

    BarEvents(ClassLoader loader, Listener listener) {
        this.loader = loader;
        this.listener = listener;
    }

    boolean hook() {
        Class<?> queue = XposedHelpers.findClassIfExists(QUEUE, loader);
        if (queue == null) return false;
        int hooks = XposedBridge.hookAllMethods(queue, "showTransient", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (aboutStatusBar(param.args)) set(null, true);
            }
        }).size();
        hooks += XposedBridge.hookAllMethods(queue, "abortTransient", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (aboutStatusBar(param.args)) set(null, false);
            }
        }).size();
        hooks += XposedBridge.hookAllMethods(queue, "onSystemBarAttributesChanged", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object[] args = param.args;
                if (args.length <= WANTED_ARGUMENT || !Integer.valueOf(0).equals(args[0])
                        || !(args[WANTED_ARGUMENT] instanceof Integer)) return;
                set(((Integer) args[WANTED_ARGUMENT] & STATUS_BARS) != 0, null);
            }
        }).size();
        // A bar that leaves because its time is over is not told through the queue: system UI ends that by itself
        Class<?> mode = XposedHelpers.findClassIfExists(MODE, loader);
        if (mode != null) for (Method method : mode.getDeclaredMethods()) {
            if (method.getParameterCount() != 0 || !method.getName().startsWith("clearTransient")) continue;
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    set(null, false);
                }
            });
        }
        try {
            hookHiding();
        } catch (Throwable error) {
            IslandHook.log("status bar cannot be held", error);
        }
        return hooks >= 3;
    }

    private static boolean aboutStatusBar(Object[] args) {
        return args.length >= 2 && Integer.valueOf(0).equals(args[0]) && args[1] instanceof Integer
                && ((Integer) args[1] & STATUS_BARS) != 0;
    }

    private void set(Boolean nowWanted, Boolean nowSwipedIn) {
        boolean shown;
        synchronized (this) {
            boolean before = wanted || swipedIn;
            if (nowWanted != null) wanted = nowWanted;
            if (nowSwipedIn != null) swipedIn = nowSwipedIn;
            shown = wanted || swipedIn;
            if (shown == before) return;
        }
        listener.onBar(shown);
    }

    synchronized boolean shown() {
        return wanted || swipedIn;
    }

    // ---- staying

    private void hookHiding() {
        Class<?> type = XposedHelpers.findClassIfExists(AUTO_HIDE, loader);
        if (type == null) return;
        XposedBridge.hookAllConstructors(type, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object hide = XposedHelpers.getObjectField(param.thisObject, "mAutoHide");
                synchronized (hiders) {
                    hiders.add(new WeakReference<>(param.thisObject));
                    if (!hooked.add(hide.getClass())) return;
                }
                XposedBridge.hookAllMethods(hide.getClass(), "run", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam run) {
                        if (!isHide(run.thisObject)) return;
                        if (held) run.setResult(null); else set(null, false);
                    }
                });
            }
        });
    }

    /** The same class serves other small jobs of the controller, those go on. */
    private boolean isHide(Object job) {
        for (Object hider : alive()) if (XposedHelpers.getObjectField(hider, "mAutoHide") == job) return true;
        return false;
    }

    private List<Object> alive() {
        List<Object> out = new ArrayList<>();
        synchronized (hiders) {
            for (WeakReference<Object> reference : hiders) {
                Object hider = reference.get();
                if (hider != null) out.add(hider);
            }
        }
        return out;
    }

    /** Main thread. Let go, the bar leaves by itself a moment later, as it would have. */
    void hold(boolean on) {
        if (held == on) return;
        held = on;
        for (Object hider : alive()) {
            try {
                Handler handler = (Handler) XposedHelpers.getObjectField(hider, "mHandler");
                Runnable hide = (Runnable) XposedHelpers.getObjectField(hider, "mAutoHide");
                handler.removeCallbacks(hide);
                if (!on) handler.postDelayed(hide, HIDE_AFTER_MS);
            } catch (Throwable error) {
                IslandHook.log("status bar not held", error);
            }
        }
    }
}
