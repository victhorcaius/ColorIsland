/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.content.Context;
import android.provider.Settings;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

import java.lang.reflect.Constructor;

/**
 * ColorOS draws its own capsule and live alerts with a plugin of system UI. This takes the plugin out the way ColorOS
 * itself does when the feature is not available, and puts it back when the island is switched off or uninstalled.
 * No setting of the phone is changed for it: a system UI that starts without the module has its island as always.
 * Notifications that ColorOS had replaced with a live alert then come to the shade, and so to the island.
 */
final class StockIsland {
    private static final String MANAGER = "com.oplus.systemui.statusbar.seeding.SeedlingPluginManager";

    private final ClassLoader loader;
    private volatile Object manager;
    private volatile Boolean off;
    /** ColorOS did ask for the plugin, so there is something to put back. */
    private boolean wanted;
    /** What this system UI was last told, null until then. */
    private Boolean told;

    StockIsland(ClassLoader loader) {
        this.loader = loader;
    }

    boolean hook() {
        Class<?> type = XposedHelpers.findClassIfExists(MANAGER, loader);
        if (type == null) return false;
        XposedHelpers.findField(type, "isAdd");
        XposedHelpers.findField(type, "pluginManager");
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            XposedBridge.hookMethod(constructor, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    manager = param.thisObject;
                }
            });
        }
        XposedHelpers.findAndHookMethod(type, "init", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                manager = param.thisObject;
                wanted = true;
                if (isOff((Context) XposedHelpers.getObjectField(param.thisObject, "context"))) param.setResult(null);
            }
        });
        return true;
    }

    private boolean isOff(Context context) {
        Boolean known = off;
        if (known == null) {
            known = false;
            try {
                known = Settings.Global.getInt(context.getContentResolver(), LinkContract.STOCK_OFF, 0) == 1;
            } catch (Throwable error) {
                IslandHook.log("stock island flag not read", error);
            }
            off = known;
        }
        return known;
    }

    /** Main thread. Told the same again it does nothing. */
    void setOff(Context context, boolean wantOff) {
        if (told != null && told == wantOff) return;
        told = wantOff;
        try {
            if (isOff(context) != wantOff) {
                off = wantOff;
                Settings.Global.putInt(context.getContentResolver(), LinkContract.STOCK_OFF, wantOff ? 1 : 0);
                IslandHook.log("stock island " + (wantOff ? "off" : "on"));
            }
            apply(wantOff);
        } catch (Throwable error) {
            IslandHook.log("stock island not switched", error);
        }
    }

    private void apply(boolean wantOff) {
        Object target = manager;
        if (target == null) return;
        boolean added = XposedHelpers.getBooleanField(target, "isAdd");
        if (wantOff && added) {
            Object plugins = XposedHelpers.getObjectField(target, "pluginManager");
            XposedHelpers.callMethod(plugins, "removePluginListener", target);
            XposedHelpers.setBooleanField(target, "isAdd", false);
            wanted = true;
        } else if (!wantOff && !added && wanted) {
            XposedHelpers.callMethod(target, "init");
        }
    }
}
