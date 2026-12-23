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
import android.content.Intent;
import android.content.pm.ApplicationInfo;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * ColorOS keeps an app that is not on its auto-launch list from being started by the system, and with it the listener and
 * the overlay of this app. For this one app the answer is always "let it start"; every other app is judged as before.
 */
final class StartPass {
    private static final String[] MANAGERS = {
            "com.android.server.am.OplusAppStartupManager", "com.android.server.am.OplusAutoStartManager"
    };
    private static final String ASKS = "shouldPrevent";

    private StartPass() {
    }

    static int install(ClassLoader loader) {
        int hooked = 0;
        for (String name : MANAGERS) {
            Class<?> type = XposedHelpers.findClassIfExists(name, loader);
            if (type == null) continue;
            for (Method method : type.getDeclaredMethods()) {
                if (method.getReturnType() != boolean.class || !method.getName().startsWith(ASKS)
                        || Modifier.isAbstract(method.getModifiers())) continue;
                try {
                    XposedBridge.hookMethod(method, PASS);
                    hooked++;
                } catch (Throwable error) {
                    IslandHook.log("start check not hooked: " + method.getName(), error);
                }
            }
        }
        return hooked;
    }

    private static final XC_MethodHook PASS = new XC_MethodHook() {
        @Override
        protected void afterHookedMethod(MethodHookParam param) {
            if (Boolean.TRUE.equals(param.getResult()) && aboutUs(param.args)) param.setResult(Boolean.FALSE);
        }
    };

    static boolean aboutUs(Object[] args) {
        if (args == null) return false;
        for (Object arg : args) if (LinkContract.APP.equals(packageOf(arg))) return true;
        return false;
    }

    private static String packageOf(Object arg) {
        if (arg == null) return null;
        if (arg instanceof String) return (String) arg;
        if (arg instanceof ComponentName) return ((ComponentName) arg).getPackageName();
        if (arg instanceof ApplicationInfo) return ((ApplicationInfo) arg).packageName;
        if (arg instanceof Intent) {
            ComponentName target = ((Intent) arg).getComponent();
            return target != null ? target.getPackageName() : ((Intent) arg).getPackage();
        }
        // The system's own records of a service or a process
        String type = arg.getClass().getName();
        if (!type.startsWith("com.android.server.am.")) return null;
        try {
            if (type.endsWith("ServiceRecord")) return (String) XposedHelpers.getObjectField(arg, "packageName");
            if (type.endsWith("ProcessRecord")) return ((ApplicationInfo) XposedHelpers.getObjectField(arg, "info")).packageName;
        } catch (Throwable ignored) {
            // named differently on this phone
        }
        return null;
    }
}
