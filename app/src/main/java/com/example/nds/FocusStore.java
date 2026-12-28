package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class FocusStore {

    public static final int MAX_HOURS = 24;
    public static final int APP_COUNT = 5;

    // bumped on every start/exit so BlockService refreshes its allowed set immediately
    private static volatile long version = 0;
    private static volatile long lastAlarmAt = 0;

    public static void playCompletionAlarm(Context c) {
        long now = System.currentTimeMillis();
        if (now - lastAlarmAt < 5_000L) return;
        lastAlarmAt = now;
        try {
            android.media.MediaPlayer mp = new android.media.MediaPlayer();
            mp.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            android.net.Uri uri = android.net.Uri.parse(
                    "android.resource://" + c.getPackageName() + "/" + R.raw.reminder);
            mp.setDataSource(c.getApplicationContext(), uri);
            mp.setOnCompletionListener(android.media.MediaPlayer::release);
            mp.setOnErrorListener((m, what, extra) -> {
                m.release();
                return true;
            });
            mp.prepare();
            mp.start();
        } catch (Exception ignored) {
        }
    }

    public static long version() {
        return version;
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("focus", Context.MODE_PRIVATE);
    }

    public static void start(Context c, long durationMs, List<String> pkgs) {
        long now = TrustedClock.now(c);   // not the phone's date: moving it ends nothing early
        sp(c).edit()
                .putLong("startAt", now)
                .putLong("endAt", now + durationMs)
                .putString("apps", TextUtils.join(",", pkgs))
                .putBoolean("exited", false)
                .apply();
        version++;
        WidgetUpdater.update(c, FocusWidget.class);
    }

    public static boolean isActive(Context c) {
        return TrustedClock.now(c) < sp(c).getLong("endAt", 0);
    }

    public static long remainingMs(Context c) {
        return Math.max(0, sp(c).getLong("endAt", 0) - TrustedClock.now(c));
    }

    public static long totalMs(Context c) {
        return Math.max(1, sp(c).getLong("endAt", 0) - sp(c).getLong("startAt", 0));
    }

    // ends Focus right now (used by the Emergency Exit)
    public static void exitNow(Context c) {
        sp(c).edit().putLong("endAt", 0).putBoolean("exited", true).apply();
        version++;
        WidgetUpdater.update(c, FocusWidget.class);
    }

    // true once after an Emergency Exit, so "Focus complete" is not shown
    public static boolean consumeExitFlag(Context c) {
        boolean exited = sp(c).getBoolean("exited", false);
        if (exited) sp(c).edit().putBoolean("exited", false).apply();
        return exited;
    }

    // Focus from now until a fixed time (used by the Schedule lock-in)
    // endAtMs is a time on the phone's clock (the Schedule session end). It is turned into
    // "this many minutes from now" on the trusted clock.
    public static void startUntil(Context c, long endAtMs, List<String> pkgs) {
        long remain = Math.max(0, endAtMs - System.currentTimeMillis());
        long now = TrustedClock.now(c);
        endAtMs = now + remain;
        sp(c).edit()
                .putLong("startAt", now)
                .putLong("endAt", endAtMs)
                .putString("apps", TextUtils.join(",", pkgs))
                .putBoolean("exited", false)
                .apply();
        version++;
        WidgetUpdater.update(c, FocusWidget.class);
    }

    // the 5 emergency apps
    public static List<String> apps(Context c) {
        String s = sp(c).getString("apps", "");
        List<String> out = new ArrayList<>();
        if (!s.isEmpty()) {
            for (String p : s.split(",")) {
                String trimmed = p.trim();
                if (!trimmed.isEmpty()) out.add(trimmed);
            }
        }
        // an app tagged Distracting never stays open in Focus, even if it was picked earlier
        out.removeAll(CategoryStore.distractingPackages(c));
        return out;
    }

    // everything that may stay on the screen during Focus
    public static Set<String> allowed(Context c) {
        Set<String> s = new HashSet<>(apps(c));
        s.add(c.getPackageName());
        String dialer = SystemApps.dialer(c);
        if (dialer != null) s.add(dialer);
        String contacts = SystemApps.contacts(c);
        if (contacts != null) s.add(contacts);
        s.addAll(Arrays.asList(SystemApps.ALWAYS_ALLOWED));
        return s;
    }
}