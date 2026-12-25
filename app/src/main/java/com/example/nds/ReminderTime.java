package com.example.nds;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** The time maths of the reminders (no Android in here, so it can be tested). */
public class ReminderTime {

    // the next moment after "afterMs" that is hour:minute on the clock of this zone
    public static long nextDaily(int hour, int minute, long afterMs, ZoneId zone) {
        ZonedDateTime after = Instant.ofEpochMilli(afterMs).atZone(zone);
        ZonedDateTime t = after.toLocalDate().atTime(hour, minute).atZone(zone);
        if (!t.isAfter(after)) {
            t = after.toLocalDate().plusDays(1).atTime(hour, minute).atZone(zone);
        }
        return t.toInstant().toEpochMilli();
    }

    // 5 min, 1 h, 1 h 30 min
    public static String length(int minutes) {
        if (minutes < 60) return minutes + " min";
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    // how long until a moment: "now", "4 min", "1 h 5 min"
    public static String until(long atMs, long nowMs) {
        long left = atMs - nowMs;
        if (left <= 30_000) return "now";
        return length((int) Math.max(1, (left + 30_000) / 60_000));
    }

    // the + and - of the quick reminder: small steps for small times, bigger ones later
    public static int step(int minutes, boolean up) {
        int next;
        if (up) next = minutes < 10 ? minutes + 1 : (minutes < 60 ? minutes + 5 : minutes + 15);
        else next = minutes <= 10 ? minutes - 1 : (minutes <= 60 ? minutes - 5 : minutes - 15);
        return Math.max(1, Math.min(24 * 60, next));
    }
}
