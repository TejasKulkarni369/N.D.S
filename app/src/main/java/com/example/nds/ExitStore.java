package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;

public class ExitStore {

    public static final int WEEKLY = 3;   // emergency exits per week

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("exits", Context.MODE_PRIVATE);
    }

    // the week starts on Monday
    // (from N.D.S's own clock: changing the phone's date gives no new exits)
    private static String weekKey(Context c) {
        return TrustedClock.weekKey(c);
    }

    public static int used(Context c) {
        SharedPreferences sp = sp(c);
        return weekKey(c).equals(sp.getString("week", "")) ? sp.getInt("used", 0) : 0;
    }

    public static int left(Context c) {
        return Math.max(0, WEEKLY - used(c));
    }

    public static void use(Context c) {
        sp(c).edit().putString("week", weekKey(c)).putInt("used", used(c) + 1).apply();
    }
}