/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import android.app.Application;
import android.app.Instrumentation;
import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.provider.Settings;
import android.os.Process;
import android.os.PatternMatcher;
import android.os.RemoteException;
import android.service.notification.StatusBarNotification;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * In system UI of ColorOS 14 and later:
 * - the status bar parts behind the island are hidden with the dispatcher ColorOS hides them with for its own capsule,
 *   so the clock, the notification icons and the status icons answer the way they do there;
 * - notifications do not pop up by themselves while the island shows them, they still go to the shade;
 * - ColorOS's own capsule and live alerts are off while the island is on ({@link StockIsland});
 * - the island hears of a face or fingerprint that unlocks the phone ({@link UnlockEvents});
 * - the overlay service is brought back when something stopped it ({@link IslandGuard}).
 * Hidden icons and pop-ups end the moment the app's process does; ColorOS's island comes back when the island is
 * switched off in its app or uninstalled.
 */
final class SystemUiHook {
    private static final String DISPATCHER = "com.oplus.systemui.statusbar.seeding.HiddenIconDispatcherImpl";
    private static final String BAR_LOCATION = "com.android.systemui.statusbar.phone.StatusBarLocation";
    private static final String INTERRUPTION = "com.android.systemui.statusbar.notification.interruption.";
    private static final String DECIDER = INTERRUPTION + "VisualInterruptionDecisionProviderImpl";
    private static final String OLD_DECIDER = INTERRUPTION + "NotificationInterruptStateProviderImpl";

    /** Edges that moved less than this do not make the status bar look again until they have come to rest. */
    private static final int STEP_PX = 14;
    private static final long REST_MS = 60L;
    /** Only the left and right edge of an area count, but an area without a height counts as empty. */
    private static final int AREA_HEIGHT_PX = 100;

    private final ClassLoader loader;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Link link = new Link();

    private final StockIsland stockIsland;
    private final UnlockEvents unlockEvents;
    private final NotificationRelay relay;
    private final BarEvents barEvents;
    private Context context;
    private IslandGuard guard;
    private int features;

    // ---- icons, main thread
    private volatile Object dispatcher;
    private Method setAreas;
    private final List<Object> bars = new ArrayList<>();
    /** What ColorOS itself wants hidden, by bar. */
    private final Map<Object, List<Rect>> stock = new HashMap<>();
    private boolean applying;
    private int askedLeft;
    private int askedRight;
    private int shownLeft;
    private int shownRight;
    private final Runnable settle = () -> show(true);

    // ---- pop-ups
    private Constructor<?> decision;
    private Constructor<?> loggable;
    private volatile int rules;
    private volatile Set<String> popping = Collections.emptySet();

    SystemUiHook(ClassLoader loader) {
        this.loader = loader;
        this.stockIsland = new StockIsland(loader);
        this.unlockEvents = new UnlockEvents(loader, this::tellUnlock);
        this.relay = new NotificationRelay(loader);
        this.barEvents = new BarEvents(loader, this::tellBar);
    }

    void install() {
        try {
            if (hookIcons()) features |= LinkContract.FEATURE_ICONS;
        } catch (Throwable error) {
            IslandHook.log("status bar icons not hooked", error);
        }
        try {
            if (hookPopups()) features |= LinkContract.FEATURE_POPUPS;
        } catch (Throwable error) {
            IslandHook.log("pop-ups not hooked", error);
        }
        try {
            if (stockIsland.hook()) features |= LinkContract.FEATURE_STOCK;
        } catch (Throwable error) {
            IslandHook.log("stock island not hooked", error);
        }
        try {
            if (unlockEvents.hook()) features |= LinkContract.FEATURE_UNLOCK;
        } catch (Throwable error) {
            IslandHook.log("unlock events not hooked", error);
        }
        try {
            if (relay.hook()) features |= LinkContract.FEATURE_RELAY;
        } catch (Throwable error) {
            IslandHook.log("notifications not hooked", error);
        }
        try {
            if (barEvents.hook()) features |= LinkContract.FEATURE_BAR;
        } catch (Throwable error) {
            IslandHook.log("status bar not hooked", error);
        }
        XposedHelpers.findAndHookMethod(Instrumentation.class, "callApplicationOnCreate", Application.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (context == null) main.post(() -> start((Application) param.args[0]));
                    }
                });
        IslandHook.log("system UI: features " + features);
    }

    private void start(Application app) {
        if (context != null) return;
        context = app;
        try {
            IntentFilter hello = new IntentFilter(LinkContract.ACTION_HELLO);
            app.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    welcome(intent);
                }
            }, hello, null, main, Context.RECEIVER_EXPORTED);
            IntentFilter removed = new IntentFilter(Intent.ACTION_PACKAGE_FULLY_REMOVED);
            removed.addDataScheme("package");
            removed.addDataSchemeSpecificPart(LinkContract.APP, PatternMatcher.PATTERN_LITERAL);
            app.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    uninstalled();
                }
            }, removed, null, main);
            app.sendBroadcast(new Intent(LinkContract.ACTION_READY).setPackage(LinkContract.APP)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND));
        } catch (Throwable error) {
            IslandHook.log("link not opened", error);
        }
        guard = new IslandGuard(app, main, this::uninstalled);
        guard.start();
    }

    // ---- the link

    private volatile IBinder peer;
    private final IBinder.DeathRecipient peerGone = () -> main.post(this::peerLost);

    private void welcome(Intent intent) {
        Bundle bundle = intent.getBundleExtra(LinkContract.EXTRA_LINK);
        IBinder app = bundle == null ? null : bundle.getBinder(LinkContract.KEY_BINDER);
        if (app == null) return;
        Parcel data = Parcel.obtain();
        try {
            // Anybody can send the broadcast: what the link accepts is decided by the caller's uid, in onTransact
            data.writeStrongBinder(link);
            data.writeInt(features);
            data.writeInt(LinkContract.VERSION);
            data.writeString(hole());
            app.transact(LinkContract.TX_WELCOME, data, null, IBinder.FLAG_ONEWAY);
        } catch (RemoteException gone) {
            IslandHook.log("app went away while connecting");
        } finally {
            data.recycle();
        }
    }

    private static String hole() {
        try {
            Class<?> properties = XposedHelpers.findClass("android.os.SystemProperties", null);
            return (String) XposedHelpers.callStaticMethod(properties, "get", LinkContract.HOLE_PROPERTY, "");
        } catch (Throwable error) {
            return "";
        }
    }

    /** The app is gone from the phone: everything is as if it had never been there, without waiting for a restart. */
    private void uninstalled() {
        peer = null;
        rules = 0;
        popping = Collections.emptySet();
        relay.set(null, false);
        cover(0, 0);
        barEvents.hold(false);
        stockIsland.setOff(context, false);
        guard.setOn(false);
        for (String flag : new String[] {LinkContract.GUARD, LinkContract.STOCK_OFF}) {
            try {
                context.getContentResolver().call(Settings.Global.CONTENT_URI, "DELETE_global", flag, null);
            } catch (Throwable error) {
                IslandHook.log("flag not removed", error);
            }
        }
        IslandHook.log("app uninstalled, everything put back");
    }

    private void tellUnlock(int event) {
        tell(LinkContract.TX_UNLOCK, event);
    }

    private void tellBar(boolean shown) {
        tell(LinkContract.TX_BAR, shown ? 1 : 0);
    }

    /** Any thread. Oneway, so that neither the lock screen nor the status bar ever waits for the island. */
    private void tell(int code, int value) {
        IBinder app = peer;
        if (app == null) return;
        Parcel data = Parcel.obtain();
        try {
            data.writeInt(value);
            app.transact(code, data, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable gone) {
            IslandHook.log("event " + code + " not sent");
        } finally {
            data.recycle();
        }
    }

    private void peerLost() {
        peer = null;
        rules = 0;
        popping = Collections.emptySet();
        relay.set(null, false);
        cover(0, 0);
        barEvents.hold(false);
        if (guard != null) guard.lost();
    }

    /** True when it is a new one, which knows nothing yet. */
    private boolean setPeer(IBinder binder) {
        if (binder == null || binder.equals(peer)) return false;
        if (peer != null) {
            try {
                peer.unlinkToDeath(peerGone, 0);
            } catch (Throwable ignored) {
                // it had died already
            }
        }
        try {
            binder.linkToDeath(peerGone, 0);
            peer = binder;
            if (guard != null) guard.alive();
            return true;
        } catch (RemoteException gone) {
            peerLost();
            return false;
        }
    }

    private final class Link extends Binder {
        private volatile int appUid = -1;

        private boolean isApp(int uid) {
            if (uid == appUid) return true;
            Context known = context;
            if (known == null) return false;
            long identity = Binder.clearCallingIdentity();
            try {
                appUid = known.getPackageManager().getPackageUid(LinkContract.APP, 0);
            } catch (PackageManager.NameNotFoundException gone) {
                appUid = -1;
            } finally {
                Binder.restoreCallingIdentity(identity);
            }
            return uid == appUid;
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code != LinkContract.TX_COVER && code != LinkContract.TX_RULES && code != LinkContract.TX_RESTART_UI
                    && code != LinkContract.TX_CANCEL && code != LinkContract.TX_HOLD_BAR) {
                return super.onTransact(code, data, reply, flags);
            }
            if (!isApp(Binder.getCallingUid())) return true;
            if (code == LinkContract.TX_RESTART_UI) {
                // The system starts it again at once
                main.postDelayed(() -> Process.killProcess(Process.myPid()), 150L);
                return true;
            }
            if (code == LinkContract.TX_CANCEL) {
                String key = data.readString();
                main.post(() -> relay.cancel(key));
                return true;
            }
            if (code == LinkContract.TX_HOLD_BAR) {
                boolean on = data.readInt() != 0;
                main.post(() -> barEvents.hold(on));
                return true;
            }
            if (code == LinkContract.TX_COVER) {
                int left = data.readInt();
                int right = data.readInt();
                main.post(() -> cover(left, right));
            } else {
                IBinder app = data.readStrongBinder();
                int newRules = data.readInt();
                String[] packages = data.createStringArray();
                Set<String> set = new HashSet<>();
                if (packages != null) Collections.addAll(set, packages);
                popping = set;
                rules = newRules;
                main.post(() -> {
                    if (setPeer(app) && (features & LinkContract.FEATURE_BAR) != 0) tellBar(barEvents.shown());
                    relay.set(app, (newRules & LinkContract.RULE_RELAY) != 0);
                    show(true);
                    if (guard != null) guard.setOn((newRules & LinkContract.RULE_KEEP_ALIVE) != 0);
                    if (context != null) {
                        stockIsland.setOff(context, (newRules & LinkContract.RULE_STOCK_OFF) != 0);
                    }
                });
            }
            return true;
        }
    }

    // ---- status bar icons behind the island

    private boolean hookIcons() {
        Class<?> type = XposedHelpers.findClassIfExists(DISPATCHER, loader);
        Class<?> location = XposedHelpers.findClassIfExists(BAR_LOCATION, loader);
        if (type == null || location == null) return false;
        setAreas = XposedHelpers.findMethodExact(type, "setHiddenIconAreas", location, List.class);
        for (Object bar : (Object[]) XposedHelpers.callStaticMethod(location, "values")) {
            String name = bar.toString();
            if ("HOME".equals(name) || "KEYGUARD".equals(name)) bars.add(bar);
        }
        XposedBridge.hookAllConstructors(type, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                dispatcher = param.thisObject;
            }
        });
        XposedBridge.hookMethod(setAreas, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                synchronized (stock) {
                    if (!applying) stock.put(param.args[0], copy((List<?>) param.args[1]));
                    param.args[1] = areas(param.args[0]);
                }
            }
        });
        return !bars.isEmpty();
    }

    private static List<Rect> copy(List<?> from) {
        List<Rect> out = new ArrayList<>();
        if (from != null) {
            for (Object area : from) if (area instanceof Rect) out.add(new Rect((Rect) area));
        }
        return out;
    }

    /** ColorOS's own areas for [bar] and the island's. */
    private List<Rect> areas(Object bar) {
        List<Rect> own = stock.get(bar);
        List<Rect> out = own == null ? new ArrayList<>() : copy(own);
        if (shownRight > shownLeft) out.add(new Rect(shownLeft, 0, shownRight, AREA_HEIGHT_PX));
        if (out.isEmpty()) out.add(new Rect());
        return out;
    }

    private void cover(int left, int right) {
        askedLeft = left;
        askedRight = right;
        show(false);
    }

    private void show(boolean atRest) {
        boolean on = (rules & LinkContract.RULE_HIDE_ICONS) != 0 && askedRight > askedLeft;
        int left = on ? askedLeft : 0;
        int right = on ? askedRight : 0;
        main.removeCallbacks(settle);
        if (left == shownLeft && right == shownRight) return;
        boolean same = right > left == shownRight > shownLeft;
        boolean small = Math.abs(left - shownLeft) < STEP_PX && Math.abs(right - shownRight) < STEP_PX;
        if (same && small && !atRest) {
            main.postDelayed(settle, REST_MS);
            return;
        }
        Object target = dispatcher;
        if (target == null) return;
        synchronized (stock) {
            shownLeft = left;
            shownRight = right;
        }
        for (Object bar : bars) {
            try {
                synchronized (stock) {
                    applying = true;
                }
                setAreas.invoke(target, bar, new ArrayList<Rect>());
            } catch (Throwable error) {
                IslandHook.log("icons not updated", error);
            } finally {
                synchronized (stock) {
                    applying = false;
                }
            }
        }
    }

    // ---- pop-ups

    private boolean hookPopups() throws NoSuchMethodException {
        boolean hooked = false;
        Class<?> decider = XposedHelpers.findClassIfExists(DECIDER, loader);
        if (decider != null) {
            Class<?> decisionType = XposedHelpers.findClass(DECIDER + "$DecisionImpl", loader);
            decision = decisionType.getDeclaredConstructor(boolean.class, String.class);
            decision.setAccessible(true);
            Class<?> loggableType = XposedHelpers.findClassIfExists(DECIDER + "$LoggableDecision", loader);
            if (loggableType != null) {
                for (Constructor<?> constructor : loggableType.getDeclaredConstructors()) {
                    Class<?>[] types = constructor.getParameterTypes();
                    if (types.length == 3 && types[0] == decisionType) loggable = constructor;
                }
            }
            if (loggable != null) {
                loggable.setAccessible(true);
                // Only the decision to pop up over a screen in use; the always-on display keeps its own
                hooked = !XposedBridge.hookAllMethods(decider, "makeLoggablePeekDecision", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!shownByIsland(param.args[0])) return;
                        Object refused = refusal(true);
                        if (refused != null) param.setResult(refused);
                    }
                }).isEmpty();
            }
            if (!hooked) {
                XC_MethodHook refuse = new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!shownByIsland(param.args[0])) return;
                        Object refused = refusal(false);
                        if (refused != null) param.setResult(refused);
                    }
                };
                hooked = !XposedBridge.hookAllMethods(decider, "makeAndLogHeadsUpDecision", refuse).isEmpty();
                XposedBridge.hookAllMethods(decider, "makeUnloggedHeadsUpDecision", refuse);
            }
        }
        Class<?> old = XposedHelpers.findClassIfExists(OLD_DECIDER, loader);
        if (old != null) {
            hooked |= !XposedBridge.hookAllMethods(old, "checkHeadsUp", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (shownByIsland(param.args[0])) param.setResult(Boolean.FALSE);
                }
            }).isEmpty();
        }
        return hooked;
    }

    private Object refusal(boolean asLoggable) {
        try {
            Object no = decision.newInstance(false, "shown by ColorIsland");
            return asLoggable ? loggable.newInstance(no, null, null) : no;
        } catch (Throwable error) {
            IslandHook.log("pop-up not refused", error);
            return null;
        }
    }

    /** Whether the island shows the notification of [entry] so that system UI need not pop it up. */
    private boolean shownByIsland(Object entry) {
        if ((rules & LinkContract.RULE_BLOCK_POPUPS) == 0 || entry == null) return false;
        try {
            Object sbn = XposedHelpers.callMethod(entry, "getSbn");
            if (!(sbn instanceof StatusBarNotification)) return false;
            StatusBarNotification posted = (StatusBarNotification) sbn;
            if (popping.contains(posted.getPackageName())) return false;
            Notification notification = posted.getNotification();
            // A ringing call or alarm brings a screen of its own along: that one must never get lost
            return notification != null && notification.fullScreenIntent == null;
        } catch (Throwable error) {
            return false;
        }
    }
}
