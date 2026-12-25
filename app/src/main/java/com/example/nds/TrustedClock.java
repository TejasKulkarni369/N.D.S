package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/**
 * N.D.S's own clock. Everything that must not be reset by changing the phone's date
 * (Focus end, the daily Emergency Bypass, the weekly Emergency Exits) reads time from here.
 *
 * It follows the phone's clock for small corrections (drift, network time), but a big manual
 * change (date moved by more than 2 minutes while "Automatic date & time" is OFF) is ignored:
 * time keeps running from the phone's own timer, which the person cannot change.
 * After a restart time never goes back.
 */
public class TrustedClock {

    // what the clock reads from the phone (replaced by a fake in tests)
    interface Env {
        long wall();       // the date and time the person can change
        long elapsed();    // time since the phone started: cannot be changed
        int boot();        // how many times the phone has started
        boolean autoTime();
    }

    private static Env env = null;

    static synchronized void useEnv(Env e) {
        env = e;
        loaded = false;
        tampered = false;
    }

    private static Env env(Context c) {
        if (env == null) {
            final Context app = c.getApplicationContext();
            env = new Env() {
                @Override
                public long wall() {
                    return System.currentTimeMillis();
                }

                @Override
                public long elapsed() {
                    return SystemClock.elapsedRealtime();
                }

                @Override
                public int boot() {
                    return Settings.Global.getInt(app.getContentResolver(),
                            Settings.Global.BOOT_COUNT, 0);
                }

                @Override
                public boolean autoTime() {
                    return Settings.Global.getInt(app.getContentResolver(),
                            Settings.Global.AUTO_TIME, 0) == 1;
                }
            };
        }
        return env;
    }

    private static final long TOLERANCE_MS = 120_000;   // a change bigger than this is "a jump"
    private static final long SAVE_EVERY_MS = 60_000;

    private static boolean loaded = false;
    private static long anchorWall, anchorElapsed, lastTrusted, lastSaved;
    private static int anchorBoot = -1;
    private static boolean tampered = false;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("trusted_clock", Context.MODE_PRIVATE);
    }

    private static void anchor(SharedPreferences p, long wall, long elapsed, int boot) {
        anchorWall = wall;
        anchorElapsed = elapsed;
        anchorBoot = boot;
        p.edit().putLong("aw", wall).putLong("ae", elapsed).putInt("ab", boot).apply();
    }

    /** The trusted time in milliseconds (like System.currentTimeMillis, but not changeable). */
    public static synchronized long now(Context c) {
        Env e = env(c);
        SharedPreferences p = sp(c);
        if (!loaded) {
            anchorWall = p.getLong("aw", 0);
            anchorElapsed = p.getLong("ae", 0);
            anchorBoot = p.getInt("ab", -1);
            lastTrusted = p.getLong("lt", 0);
            loaded = true;
        }

        long wall = e.wall();
        long el = e.elapsed();
        int boot = e.boot();
        long trusted;

        if (anchorWall == 0 || anchorBoot != boot || el < anchorElapsed) {
            // first run, or the phone restarted: start from the phone's clock, never before
            // the last time we knew
            trusted = Math.max(wall, lastTrusted);
            anchor(p, trusted, el, boot);
            tampered = false;
        } else {
            trusted = anchorWall + (el - anchorElapsed);
            long drift = wall - trusted;
            if (Math.abs(drift) <= TOLERANCE_MS) {          // normal: follow small corrections
                tampered = false;
                if (e.autoTime() && Math.abs(drift) > 2000) {
                    trusted = wall;
                    anchor(p, wall, el, boot);
                }
            } else if (e.autoTime()) {                       // the network moved the clock: believe it
                tampered = false;
                trusted = wall;
                anchor(p, wall, el, boot);
            } else {                                          // changed by hand: ignored
                tampered = true;
            }
        }

        lastTrusted = trusted;
        if (trusted - lastSaved >= SAVE_EVERY_MS) {
            p.edit().putLong("lt", trusted).apply();
            lastSaved = trusted;
        }
        return trusted;
    }

    /** True while the phone's date and time were changed by hand and N.D.S is ignoring that. */
    public static synchronized boolean tampered() {
        return tampered;
    }

    private static LocalDate date(Context c) {
        return Instant.ofEpochMilli(now(c)).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    // "2026-11-28": changes at the real midnight, not when the date is changed
    public static String today(Context c) {
        return date(c).toString();
    }

    // the Monday of this week
    public static String weekKey(Context c) {
        return date(c).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
    }
}
