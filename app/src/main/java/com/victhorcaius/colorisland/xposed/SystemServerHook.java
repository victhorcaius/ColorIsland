/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.PowerManager;
import android.os.Process;
import android.os.RemoteException;
import android.provider.Settings;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * In the system server:
 * - the app can ask for its own permissions here, so its setup also works where no root shell opens;
 * - a task cleaner or the settings page cannot force-stop the island while it is switched on in
 * its own app. Installing an update and uninstalling go other ways and are not touched, and a shell (adb, root) may
 * still stop it.
 */
final class SystemServerHook {
    private static final String AMS = "com.android.server.am.ActivityManagerService";
    /** The reason the activity manager writes down when somebody asked for the stop through its public call. */
    private static final String ASKED_REASON = "from pid";

    private static volatile Context context;

    private SystemServerHook() {
    }

    static void install(ClassLoader loader) {
        Class<?> ams = XposedHelpers.findClassIfExists(AMS, loader);
        if (ams == null) return;
        XposedBridge.hookAllMethods(ams, "systemReady", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    listen((Context) XposedHelpers.getObjectField(param.thisObject, "mContext"));
                } catch (Throwable error) {
                    IslandHook.log("system server: link not opened", error);
                }
            }
        });
        int hooked = 0;
        for (Method method : ams.getDeclaredMethods()) {
            Class<?>[] types = method.getParameterTypes();
            if (!method.getName().startsWith("forceStopPackage") || Modifier.isAbstract(method.getModifiers())
                    || types.length < 2 || types[0] != String.class) continue;
            boolean inner = method.getName().endsWith("Locked");
            Class<?> returns = method.getReturnType();
            if (returns != void.class && returns != boolean.class) continue;
            XposedBridge.hookMethod(method, new StopGuard(inner, returns == boolean.class ? Boolean.FALSE : null));
            hooked++;
        }
        int starts = 0;
        try {
            starts = StartPass.install(loader);
        } catch (Throwable error) {
            IslandHook.log("start checks not hooked", error);
        }
        try {
            QuietAccess.install(loader);
        } catch (Throwable error) {
            IslandHook.log("accessibility not hooked", error);
        }
        IslandHook.log("system server: guarding " + hooked + " stop calls, " + starts + " start checks");
    }

    // ---- the link

    private static boolean listening;

    private static void listen(Context system) {
        if (listening || system == null) return;
        listening = true;
        context = system;
        system.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                Bundle bundle = intent.getBundleExtra(LinkContract.EXTRA_LINK);
                IBinder app = bundle == null ? null : bundle.getBinder(LinkContract.KEY_BINDER);
                if (app == null) return;
                Parcel data = Parcel.obtain();
                try {
                    // Anybody can send the broadcast: what the link does is decided by the caller's uid
                    data.writeStrongBinder(LINK);
                    app.transact(LinkContract.TX_SERVER, data, null, IBinder.FLAG_ONEWAY);
                } catch (RemoteException gone) {
                    IslandHook.log("app went away while connecting");
                } finally {
                    data.recycle();
                }
            }
        }, new IntentFilter(LinkContract.ACTION_HELLO), Context.RECEIVER_EXPORTED);
    }

    private static final Binder LINK = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code != LinkContract.TX_GRANT && code != LinkContract.TX_REBOOT
                    && code != LinkContract.TX_RENEW_LISTENER && code != LinkContract.TX_QUIET) {
                return super.onTransact(code, data, reply, flags);
            }
            int caller = Binder.getCallingUid();
            Context system = context;
            long identity = Binder.clearCallingIdentity();
            int failed = -1;
            try {
                if (system == null || caller != appUid(system)) return true;
                if (code == LinkContract.TX_REBOOT) {
                    system.getSystemService(PowerManager.class).reboot(null);
                    return true;
                }
                if (code == LinkContract.TX_QUIET) {
                    QuietAccess.know(uidOf(system, LinkContract.SYSTEM_UI), caller);
                    IBinder app = data.readStrongBinder();
                    boolean done = QuietAccess.set(app, data.readInt() != 0);
                    if (reply != null) reply.writeInt(done ? 1 : 0);
                    return true;
                }
                failed = code == LinkContract.TX_RENEW_LISTENER
                        ? SystemGrants.renewListener(system) : SystemGrants.all(system, caller);
            } finally {
                Binder.restoreCallingIdentity(identity);
            }
            if (reply != null) reply.writeInt(failed);
            return true;
        }
    };

    private static int appUid(Context system) {
        return uidOf(system, LinkContract.APP);
    }

    private static int uidOf(Context system, String name) {
        try {
            return system.getPackageManager().getPackageUid(name, 0);
        } catch (PackageManager.NameNotFoundException gone) {
            return -1;
        }
    }

    // ---- no force stop

    private static final class StopGuard extends XC_MethodHook {
        private final boolean inner;
        private final Object refusal;

        StopGuard(boolean inner, Object refusal) {
            this.inner = inner;
            this.refusal = refusal;
        }

        @Override
        protected void beforeHookedMethod(MethodHookParam param) {
            if (!LinkContract.APP.equals(param.args[0])) return;
            // The inner calls also serve updates, uninstalls and queries: only a stop somebody asked for is refused
            if (inner && !asked(param.args)) return;
            int caller = Binder.getCallingUid();
            if (caller == Process.ROOT_UID || caller == Process.SHELL_UID || !guarded(param.thisObject)) return;
            param.setResult(refusal);
            IslandHook.log("kept running, stop asked by uid " + caller);
        }
    }

    static boolean asked(Object[] args) {
        for (int i = 1; i < args.length; i++) {
            if (args[i] instanceof String && ((String) args[i]).startsWith(ASKED_REASON)) return true;
        }
        return false;
    }

    private static boolean guarded(Object ams) {
        long identity = Binder.clearCallingIdentity();
        try {
            Context known = context;
            if (known == null) {
                known = (Context) XposedHelpers.getObjectField(ams, "mContext");
                context = known;
            }
            return known != null && Settings.Global.getInt(known.getContentResolver(), LinkContract.GUARD, 0) == 1;
        } catch (Throwable error) {
            return false;
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }
}
