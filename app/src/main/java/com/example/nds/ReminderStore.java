package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** All reminders, kept in the phone's preferences (one line for each reminder). */
public class ReminderStore {

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("reminders", Context.MODE_PRIVATE);
    }

    // ---------- the text form (a line per reminder, fields split by a tab) ----------

    static String encode(List<Reminder> list) {
        StringBuilder sb = new StringBuilder();
        for (Reminder r : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(r.id).append('\t').append(r.type).append('\t').append(r.hour).append('\t')
                    .append(r.minute).append('\t').append(r.at).append('\t')
                    .append(r.enabled ? 1 : 0).append('\t')
                    .append(r.text.replace('\t', ' ').replace('\n', ' '));
        }
        return sb.toString();
    }

    static List<Reminder> decode(String s) {
        List<Reminder> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String line : s.split("\n")) {
            String[] f = line.split("\t", 7);
            if (f.length < 7) continue;
            try {
                out.add(new Reminder(Long.parseLong(f[0]), Integer.parseInt(f[1]),
                        f[6], Integer.parseInt(f[2]), Integer.parseInt(f[3]),
                        Long.parseLong(f[4]), "1".equals(f[5])));
            } catch (NumberFormatException ignored) {
                // a damaged line is skipped, the others stay
            }
        }
        return out;
    }

    // ---------- use ----------

    // daily reminders first (by time of day), then the quick ones (by when they go off)
    public static List<Reminder> all(Context c) {
        List<Reminder> list = decode(sp(c).getString("list", ""));
        Collections.sort(list, (a, b) -> {
            if (a.type != b.type) return Integer.compare(a.type, b.type);
            return a.type == Reminder.DAILY
                    ? Integer.compare(a.hour * 60 + a.minute, b.hour * 60 + b.minute)
                    : Long.compare(a.at, b.at);
        });
        return list;
    }

    public static List<Reminder> ofType(Context c, int type) {
        List<Reminder> out = new ArrayList<>();
        for (Reminder r : all(c)) {
            if (r.type == type) out.add(r);
        }
        return out;
    }

    public static Reminder get(Context c, long id) {
        for (Reminder r : all(c)) {
            if (r.id == id) return r;
        }
        return null;
    }

    public static synchronized void upsert(Context c, Reminder r) {
        List<Reminder> list = all(c);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == r.id) {
                list.set(i, r);
                found = true;
            }
        }
        if (!found) list.add(r);
        sp(c).edit().putString("list", encode(list)).apply();
    }

    public static synchronized void delete(Context c, long id) {
        List<Reminder> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == id) list.remove(i);
        }
        sp(c).edit().putString("list", encode(list)).apply();
    }
}
