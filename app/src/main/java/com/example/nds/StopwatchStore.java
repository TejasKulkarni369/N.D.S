package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

public class StopwatchStore {

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("stopwatch", Context.MODE_PRIVATE);
    }

    // total time counted so far, in milliseconds
    public static long elapsedMs(Context c) {
        SharedPreferences sp = sp(c);
        long acc = sp.getLong("acc", 0);
        long since = sp.getLong("sinceEl", 0);
        if (since == 0) return acc;
        long now = SystemClock.elapsedRealtime();
        return (now < since) ? acc : acc + (now - since);
    }

    public static boolean isRunning(Context c) {
        return sp(c).getLong("sinceEl", 0) != 0;
    }

    public static void start(Context c) {
        if (isRunning(c)) return;
        sp(c).edit().putLong("sinceEl", SystemClock.elapsedRealtime()).apply();
    }

    public static void pause(Context c) {
        long e = elapsedMs(c);
        sp(c).edit().putLong("acc", e).putLong("sinceEl", 0).remove("since").apply();
    }

    public static void reset(Context c) {
        sp(c).edit().putLong("acc", 0).putLong("sinceEl", 0).remove("since").apply();
    }
}