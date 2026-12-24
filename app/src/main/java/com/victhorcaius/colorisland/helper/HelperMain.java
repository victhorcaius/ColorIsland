/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.helper;

import android.os.Binder;
import android.os.IBinder;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * A small program of the app that runs with the rights of the debugging shell, started once through wireless debugging
 * ({@link com.victhorcaius.colorisland.adb.ShellLink}). It stays when the Wi-Fi goes, does what the app asks for, and nobody
 * else: whoever talks to it has to know the secret it was started with. It ends with the phone, or when the app is removed.
 */
public final class HelperMain {
    static final int MAGIC = 0x43494831;
    static final int RUN = 1;
    static final int HOLD = 2;
    static final int QUIT = 3;
    static final int LAST_WILL = 4;

    /** What {@link #HOLD} takes: flags for the status bar (StatusBarManager.DISABLE_...) and one of our own. */
    static final int NO_POPUPS = 1;

    private static final String NAME = "colorisland_helper";
    private static final int WATCH_MS = 1_800_000;
    private static final int SOON_MS = 5_000;
    private static final int SURE_MS = 20_000;
    private static final int GIVE_BACK_MS = 2_500;
    private static final int GREETING_MS = 4_000;

    /** Rings when the app has ended. */
    private static final Object BELL = new Object();

    private static byte[] secret;
    private static volatile String lastWill = "";
    private static int version;

    private HelperMain() {
    }

    public static void main(String[] args) {
        try {
            int port = Integer.parseInt(args[0]);
            secret = bytes(args[1]);
            version = Integer.parseInt(args[2]);
            String packageName = args[3];
            endOthers();
            ServerSocket door = new ServerSocket();
            door.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 16);
            Thread watch = new Thread(() -> watch(packageName), "watch");
            watch.setDaemon(true);
            watch.start();
            while (true) {
                Socket visitor = door.accept();
                new Thread(() -> serve(visitor), "visitor").start();
            }
        } catch (Throwable e) {
            System.err.println(NAME + ": " + e);
            System.exit(1);
        }
    }

    // ---- who is there

    /** Both sides show that they know the secret, without saying it. */
    private static void serve(Socket visitor) {
        try (Socket socket = visitor) {
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(GREETING_MS);
            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            byte[] mine = new byte[32];
            new SecureRandom().nextBytes(mine);
            out.writeInt(MAGIC);
            out.write(mine);
            out.flush();
            byte[] theirs = new byte[32];
            byte[] proof = new byte[32];
            in.readFully(theirs);
            in.readFully(proof);
            if (!MessageDigest.isEqual(proof, proof(secret, "app", mine, theirs))) return;
            out.write(proof(secret, "helper", theirs, mine));
            out.writeInt(version);
            out.flush();
            socket.setSoTimeout(0);
            int wish = in.read();
            if (wish == RUN) run(in, out);
            else if (wish == HOLD) hold(in);
            else if (wish == LAST_WILL) lastWill = text(in);
            else if (wish == QUIT) {
                lastWill = text(in);
                leave();
            }
        } catch (Throwable e) {
            // The app has gone, or it was somebody else
        }
    }

    static byte[] proof(byte[] secret, String who, byte[] first, byte[] second) throws java.security.GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        mac.update(who.getBytes(StandardCharsets.UTF_8));
        mac.update(first);
        return mac.doFinal(second);
    }

    private static String text(DataInputStream in) throws IOException {
        byte[] text = new byte[in.readInt()];
        in.readFully(text);
        return new String(text, StandardCharsets.UTF_8);
    }

    // ---- one command

    private static void run(DataInputStream in, DataOutputStream out) throws Exception {
        int most = in.readInt();
        Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", text(in)});
        process.getOutputStream().close();
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        Thread drain = new Thread(() -> copy(process.getErrorStream(), errors, 64 * 1024), "errors");
        drain.start();
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        boolean over = copy(process.getInputStream(), said, most);
        int exit = process.waitFor();
        drain.join(1_000);
        out.writeInt(exit);
        out.writeBoolean(over);
        byte[] data = said.toByteArray();
        out.writeInt(data.length);
        out.write(data);
        byte[] wrong = errors.toByteArray();
        out.writeInt(wrong.length);
        out.write(wrong);
        out.flush();
    }

    /** Reads to the end, keeps {@code most} at most. True when there was more. */
    private static boolean copy(InputStream from, ByteArrayOutputStream to, int most) {
        byte[] buffer = new byte[16 * 1024];
        boolean over = false;
        try (InputStream stream = from) {
            int n;
            while ((n = stream.read(buffer)) >= 0) {
                int room = most - to.size();
                if (n > room) over = true;
                to.write(buffer, 0, Math.min(n, Math.max(room, 0)));
            }
        } catch (IOException e) {
            // What came is what there is
        }
        return over;
    }

    // ---- what holds for as long as the app is there

    private static void hold(DataInputStream in) {
        IBinder token = new Binder();
        int before = 0;
        try {
            while (true) {
                int flags = in.readInt();
                int bar = flags & ~NO_POPUPS;
                if (bar != (before & ~NO_POPUPS)) Bar.disable(bar, token);
                if ((flags & NO_POPUPS) != 0) Popups.stop();
                else if ((before & NO_POPUPS) != 0) Popups.giveBackSoon();
                before = flags;
            }
        } catch (IOException e) {
            // The app has ended, by itself or not: the phone gets everything back
            if ((before & ~NO_POPUPS) != 0) Bar.disable(0, token);
            Popups.giveBackSoon();
            synchronized (BELL) {
                BELL.notifyAll();
            }
        }
    }

    /** Icons in the status bar go and come back at once, and Android itself gives them back when this program ends. */
    private static final class Bar {
        private static Object service;
        private static Method disable;

        static synchronized void disable(int what, IBinder token) {
            try {
                if (service == null) {
                    IBinder binder = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "statusbar");
                    service = Class.forName("com.android.internal.statusbar.IStatusBarService$Stub").getMethod("asInterface", IBinder.class).invoke(null, binder);
                    disable = Class.forName("com.android.internal.statusbar.IStatusBarService").getMethod("disable", int.class, IBinder.class, String.class);
                }
                disable.invoke(service, what, token, "com.android.shell");
            } catch (Throwable e) {
                service = null;
            }
        }
    }

    /**
     * The phone's own pop-ups. A setting and not the flag of the status bar, since that one takes their sound away as well.
     * A setting stays, so it is given back as soon as nobody asks for it any more.
     */
    private static final class Popups {
        private static final String KEY = "heads_up_notifications_enabled";
        private static boolean off;
        private static int turn;

        static synchronized void stop() {
            turn++;
            if (off) return;
            // Switched off by the user already: then it is not ours to give back
            if ("0".equals(sh("settings get global " + KEY).trim())) return;
            sh("settings put global " + KEY + " 0");
            off = true;
        }

        static synchronized void giveBack() {
            turn++;
            if (!off) return;
            sh("settings put global " + KEY + " 1");
            off = false;
        }

        static synchronized void giveBackSoon() {
            if (!off) return;
            int mine = ++turn;
            Thread later = new Thread(() -> {
                sleep(GIVE_BACK_MS);
                synchronized (Popups.class) {
                    if (turn == mine) giveBack();
                }
            }, "give back");
            later.start();
        }
    }

    // ---- when to go

    /**
     * After an update the app starts its new helper itself; when it has been removed nobody needs one. That can only have
     * happened when the app has ended, so there is a look then, and otherwise hardly ever.
     */
    private static void watch(String packageName) {
        while (true) {
            synchronized (BELL) {
                try {
                    BELL.wait(WATCH_MS);
                } catch (InterruptedException e) {
                    return;
                }
            }
            sleep(SOON_MS);
            if (there(packageName)) continue;
            // Not in the middle of an update, either
            sleep(SURE_MS);
            if (!there(packageName)) leave();
        }
    }

    private static boolean there(String packageName) {
        return sh("pm path " + packageName).contains("package:");
    }

    /** Puts the phone back the way it was. The last step can end the shell itself, so it does not wait for an answer. */
    private static void leave() {
        Popups.giveBack();
        if (!lastWill.isEmpty()) sh(lastWill);
        System.exit(0);
    }

    /** One at a time: an older one would hold on to what it was told. */
    private static void endOthers() {
        File[] all = new File("/proc").listFiles();
        if (all == null) return;
        int own = android.os.Process.myPid();
        for (File one : all) {
            int pid;
            try {
                pid = Integer.parseInt(one.getName());
            } catch (NumberFormatException e) {
                continue;
            }
            if (pid == own) continue;
            try (FileInputStream in = new FileInputStream(new File(one, "cmdline"))) {
                byte[] start = new byte[NAME.length()];
                if (in.read(start) == start.length && NAME.equals(new String(start, StandardCharsets.UTF_8))) android.os.Process.killProcess(pid);
            } catch (IOException e) {
                // Not ours to read, so not ours
            }
        }
    }

    // ---- small things

    private static String sh(String command) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", command + " 2>/dev/null"});
            ByteArrayOutputStream said = new ByteArrayOutputStream();
            copy(process.getInputStream(), said, 64 * 1024);
            process.waitFor();
            return said.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static byte[] bytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        return out;
    }
}
