/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** LSPosed entry point (assets/xposed_init): the same APK is the app and the module. */
public final class IslandHook implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam param) {
        try {
            if ("android".equals(param.packageName)) {
                SystemServerHook.install(param.classLoader);
            } else if (LinkContract.SYSTEM_UI.equals(param.packageName)
                    && LinkContract.SYSTEM_UI.equals(param.processName)) {
                new SystemUiHook(param.classLoader).install();
            }
        } catch (Throwable error) {
            log("install failed in " + param.packageName, error);
        }
    }

    static void log(String message) {
        XposedBridge.log("[ColorIsland] " + message);
    }

    static void log(String message, Throwable error) {
        XposedBridge.log("[ColorIsland] " + message);
        XposedBridge.log(error);
    }
}
