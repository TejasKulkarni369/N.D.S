package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;

public class BypassStore {

    public static final int MINUTES = 15;

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("bypass", Context.MODE_PRIVATE);
    }

    // the day comes from N.D.S's own clock: changing the phone's date gives no new bypass
    private static String today(Context c) {
        return TrustedClock.today(c);
    }

    public static boolean usedToday(Context c) {
        return today(c).equals(sp(c).getString("day", ""));
    }

    public static boolean available(Context c) {
        return !usedToday(c);
    }

    // the app that got today's bypass ("" if none)
    public static String pkgToday(Context c) {
        return usedToday(c) ? sp(c).getString("pkg", "") : "";
    }

    public static void use(Context c, String pkg) {
        sp(c).edit().putString("day", today(c)).putString("pkg", pkg).apply();
    }

    // extra minutes added to this app's limit today
    public static int bonus(Context c, String pkg) {
        return (usedToday(c) && pkg.equals(sp(c).getString("pkg", ""))) ? MINUTES : 0;
    }
}