/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * What really happens when the phone is unlocked, from the part of system UI that decides about it: whether it looks for
 * a face at all, and whether a face or a finger was the one that matched. Nothing is guessed from the screen or a log.
 */
final class UnlockEvents {
    private static final String MONITOR = "com.android.keyguard.KeyguardUpdateMonitor";
    private static final String OPLUS_MONITOR = "com.oplus.keyguard.OplusKeyguardUpdateMonitorExImpl";
    private static final String OPLUS_FACE = "com.oplus.systemui.biometrics.face.KeyguardFaceUnlockHelper";
    private static final String PROMPT = "com.android.systemui.biometrics.AuthController";
    /** BiometricAuthenticator.TYPE_ values of a prompt inside an app. */
    private static final int TYPE_FINGERPRINT = 1 << 1;
    private static final int TYPE_FACE = 1 << 3;

    interface Listener {
        void onUnlock(int event);
    }

    private final ClassLoader loader;
    private final Listener listener;
    private volatile Object monitor;

    UnlockEvents(ClassLoader loader, Listener listener) {
        this.loader = loader;
        this.listener = listener;
    }

    boolean hook() {
        Class<?> type = XposedHelpers.findClassIfExists(MONITOR, loader);
        if (type == null) return false;
        XposedBridge.hookAllConstructors(type, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                monitor = param.thisObject;
            }
        });
        int matches = on(type, "handleFaceAuthenticated", LinkContract.UNLOCK_FACE_MATCH)
                + on(type, "handleFingerprintAuthenticated", LinkContract.UNLOCK_FINGER_MATCH);
        on(type, "handleFaceAuthFailed", LinkContract.UNLOCK_FACE_FAIL);
        on(type, "cancelFaceAuth", LinkContract.UNLOCK_FACE_STOP);
        Class<?> oplus = XposedHelpers.findClassIfExists(OPLUS_MONITOR, loader);
        on(oplus, "handleFaceError", LinkContract.UNLOCK_FACE_STOP);
        on(oplus, "updateFaceAuthStateWithRunning", LinkContract.UNLOCK_FACE_START);
        on(oplus, "onFingerprintFingerAuthenticationFailed", LinkContract.UNLOCK_FINGER_FAIL);
        on(XposedHelpers.findClassIfExists(OPLUS_FACE, loader), "startFaceAuth", LinkContract.UNLOCK_FACE_START);
        Class<?> prompt = XposedHelpers.findClassIfExists(PROMPT, loader);
        if (prompt != null) {
            XposedBridge.hookAllMethods(prompt, "onBiometricAuthenticated", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length == 0 || !(param.args[0] instanceof Integer)) return;
                    int modality = (Integer) param.args[0];
                    if (modality == TYPE_FINGERPRINT) listener.onUnlock(LinkContract.UNLOCK_FINGER_MATCH);
                    if (modality == TYPE_FACE) listener.onUnlock(LinkContract.UNLOCK_FACE_MATCH);
                }
            });
        }
        return matches > 0;
    }

    private int on(Class<?> type, String method, int event) {
        if (type == null) return 0;
        return XposedBridge.hookAllMethods(type, method, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (event == LinkContract.UNLOCK_FACE_START && !faceInUse()) return;
                listener.onUnlock(event);
            }
        }).size();
    }

    /** Set up and switched on: some phones run the camera for other reasons too. */
    private boolean faceInUse() {
        Object known = monitor;
        if (known == null) return true;
        try {
            return Boolean.TRUE.equals(XposedHelpers.callMethod(known, "isFaceEnabledAndEnrolled"));
        } catch (Throwable error) {
            return true;
        }
    }
}
