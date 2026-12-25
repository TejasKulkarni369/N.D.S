package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ExitStore {

    public static final int WEEKLY = 3;   // emergency exits per week
    private static final int MAX_HISTORY = 50;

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

    public static boolean isDisabled(Context c) {
        return sp(c).getBoolean("disabled", false);
    }

    public static void setDisabled(Context c, boolean disabled) {
        sp(c).edit().putBoolean("disabled", disabled).apply();
    }

    // newest first: epoch timestamps (from TrustedClock) of used emergency exits
    public static synchronized List<Long> history(Context c) {
        List<Long> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("history", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                long ts = arr.optLong(i, 0L);
                if (ts > 0L) out.add(ts);
            }
        } catch (JSONException ignored) {
        }
        out.sort(Collections.reverseOrder());
        return out;
    }

    public static synchronized void use(Context c) {
        SharedPreferences p = sp(c);
        long now = TrustedClock.now(c);

        List<Long> hist = history(c);
        hist.add(0, now);
        JSONArray arr = new JSONArray();
        for (int i = 0; i < Math.min(MAX_HISTORY, hist.size()); i++) {
            arr.put(hist.get(i));
        }

        p.edit()
                .putString("week", weekKey(c))
                .putInt("used", used(c) + 1)
                .putString("history", arr.toString())
                .apply();
    }
}