/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.xposed;

import com.victhorcaius.colorisland.BuildConfig;

/** What the island's own process and the hooks inside system UI and the system server say to each other. */
public final class LinkContract {
    public static final String APP = BuildConfig.APPLICATION_ID;
    public static final String SYSTEM_UI = "com.android.systemui";
    /**
     * Raised whenever the hooks change. They read it when they load, so an app updated since then sees that they are older
     * than itself and need a restart; an update of the app alone needs none.
     */
    public static final int VERSION = 6;
    public static final String OVERLAY_SERVICE = "com.victhorcaius.colorisland.service.ColorIslandOverlayService";

    public static final String LISTENER_SERVICE =
            "com.victhorcaius.colorisland.service.ColorIslandNotificationListenerService";

    /** App to system UI or to the system server: here is my binder. */
    public static final String ACTION_HELLO = APP + ".link.HELLO";
    /** System UI to app: I have just started, say hello again. */
    public static final String ACTION_READY = APP + ".link.READY";
    public static final String EXTRA_LINK = "link";
    public static final String KEY_BINDER = "binder";

    /**
     * System UI to app: its binder, the FEATURE_ bits it can do on this phone, the version of the app it was loaded from,
     * and where ColorOS says the camera hole is.
     */
    public static final int TX_WELCOME = 1;
    /** App to system UI: left and right edge of the island on screen (px); left >= right means nothing is covered. */
    public static final int TX_COVER = 2;
    /** App to system UI: RULE_ bits, then the packages whose notifications system UI keeps popping up. */
    public static final int TX_RULES = 3;

    /** System server to app: its binder. */
    public static final int TX_SERVER = 4;
    /** App to system server: give the app every permission it asks for. Answers how many steps went wrong. */
    public static final int TX_GRANT = 5;

    /** App to system server: restart the phone. */
    public static final int TX_REBOOT = 7;
    /** App to system UI: start system UI anew. */
    public static final int TX_RESTART_UI = 8;

    /** System UI to app: an UNLOCK_ event, sent the moment system UI itself hears of it. */
    public static final int TX_UNLOCK = 6;

    /** System UI to app: a notification, its importance, whether it may be heard now, whether it was there before. */
    public static final int TX_POSTED = 9;
    /** System UI to app: the key of a notification that is gone, and why. */
    public static final int TX_REMOVED = 10;
    /** App to system UI: take the notification with this key away. */
    public static final int TX_CANCEL = 11;
    /** App to system server: take the right to read notifications away and give it again, so the listener is bound anew. */
    public static final int TX_RENEW_LISTENER = 12;

    /** System UI to app: 1 while the status bar is on the screen, also when it was only swiped in for a moment. */
    public static final int TX_BAR = 13;
    /** App to system UI: 1 while a status bar that was swiped in has to stay. */
    public static final int TX_HOLD_BAR = 14;

    /** App to system server: its binder, then 1 to keep the other apps from hearing of its accessibility service. Answers 1 when done. */
    public static final int TX_QUIET = 15;
    /** System server to app: the package of the app that has just come to the front, while TX_QUIET is on. */
    public static final int TX_FRONT = 16;

    /** Tag of the app's own sample notification, the only one of its own it shows on the island. */
    public static final String DEMO_TAG = "colorisland_demo";
    /** Where ColorOS writes down the exact place of the camera hole. */
    public static final String HOLE_PROPERTY = "ro.oplus.display.screenhole.positon";

    /** The phone looks for a face: only happens while face unlock is set up and switched on. */
    public static final int UNLOCK_FACE_START = 1;
    public static final int UNLOCK_FACE_MATCH = 2;
    public static final int UNLOCK_FACE_FAIL = 3;
    public static final int UNLOCK_FACE_STOP = 4;
    public static final int UNLOCK_FINGER_MATCH = 5;
    public static final int UNLOCK_FINGER_FAIL = 6;

    public static final int RULE_HIDE_ICONS = 1;
    public static final int RULE_BLOCK_POPUPS = 1 << 1;
    public static final int RULE_KEEP_ALIVE = 1 << 2;
    /** ColorOS's own live alerts and capsule stay switched off. */
    public static final int RULE_STOCK_OFF = 1 << 3;

    /** The app's own listener is not bound: pass every notification on. */
    public static final int RULE_RELAY = 1 << 4;

    public static final int FEATURE_ICONS = 1;
    public static final int FEATURE_POPUPS = 1 << 1;
    public static final int FEATURE_STOCK = 1 << 2;
    public static final int FEATURE_UNLOCK = 1 << 3;
    public static final int FEATURE_RELAY = 1 << 4;
    public static final int FEATURE_BAR = 1 << 5;

    /** Settings.Global, 1 while the island must stay on: read by the hook in the system server. */
    public static final String GUARD = "colorisland_guard";
    /** Settings.Global, 1 while ColorOS's own island is switched off: also read when system UI starts. */
    public static final String STOCK_OFF = "colorisland_stock_off";

    private LinkContract() {
    }
}
