package com.example.nds;

/** One reminder: DAILY (every day at hour:minute) or SHORT (once, at a moment in the near future). */
public class Reminder {

    public static final int DAILY = 0;
    public static final int SHORT = 1;

    public final long id;
    public final int type;
    public final String text;
    public final int hour, minute;   // DAILY
    public final long at;            // SHORT: the moment, in milliseconds
    public final boolean enabled;

    public Reminder(long id, int type, String text, int hour, int minute, long at, boolean enabled) {
        this.id = id;
        this.type = type;
        this.text = text == null ? "" : text;
        this.hour = hour;
        this.minute = minute;
        this.at = at;
        this.enabled = enabled;
    }

    public Reminder withEnabled(boolean on) {
        return new Reminder(id, type, text, hour, minute, at, on);
    }
}
