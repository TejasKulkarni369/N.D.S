package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

/** Persistent in-Focus study/work countdown timer (separate from the main Focus lock-in duration). */
public class FocusTimerStore {

    public static final int MODE_STOPWATCH = 0;
    public static final int MODE_TIMER = 1;
    private static final long DEFAULT_MS = 25 * 60_000L;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("focus_timer", Context.MODE_PRIVATE);
    }

    public static int mode(Context c) {
        return sp(c).getInt("mode", MODE_STOPWATCH);
    }

    public static void setMode(Context c, int mode) {
        sp(c).edit().putInt("mode", mode).apply();
    }

    public static long durationMs(Context c) {
        long d = sp(c).getLong("dur", DEFAULT_MS);
        return d > 0 ? d : DEFAULT_MS;
    }

    public static void setDuration(Context c, long ms) {
        long clamped = Math.max(1000L, Math.min(24 * 3600_000L, ms));
        sp(c).edit()
                .putLong("dur", clamped)
                .putLong("rem", clamped)
                .putLong("endEl", 0L)
                .putBoolean("done", false)
                .apply();
    }

    public static boolean isRunning(Context c) {
        return sp(c).getLong("endEl", 0L) != 0L;
    }

    public static long remainingMs(Context c) {
        SharedPreferences p = sp(c);
        long endEl = p.getLong("endEl", 0L);
        if (endEl == 0L) {
            return p.getLong("rem", durationMs(c));
        }
        long left = endEl - SystemClock.elapsedRealtime();
        if (left <= 0L) {
            p.edit().putLong("rem", 0L).putLong("endEl", 0L).putBoolean("done", true).apply();
            return 0L;
        }
        return left;
    }

    public static void start(Context c) {
        long rem = remainingMs(c);
        if (rem <= 0L) rem = durationMs(c);
        sp(c).edit()
                .putLong("endEl", SystemClock.elapsedRealtime() + rem)
                .putBoolean("done", false)
                .apply();
    }

    public static void pause(Context c) {
        long rem = remainingMs(c);
        sp(c).edit().putLong("rem", rem).putLong("endEl", 0L).apply();
    }

    public static void reset(Context c) {
        long dur = durationMs(c);
        sp(c).edit().putLong("rem", dur).putLong("endEl", 0L).putBoolean("done", false).apply();
    }

    public static boolean consumeFinished(Context c) {
        SharedPreferences p = sp(c);
        if (p.getBoolean("done", false)) {
            p.edit().putBoolean("done", false).apply();
            return true;
        }
        return false;
    }
}
