package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** Stores user-created Focus mode presets (name, duration in seconds, and emergency app list). */
public class FocusPresetStore {

    public static class Preset {
        public final long id;
        public final String name;
        public final long seconds;
        public final List<String> apps;

        public Preset(long id, String name, long seconds, List<String> apps) {
            this.id = id;
            this.name = name;
            this.seconds = seconds;
            this.apps = apps;
        }
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("focus_presets", Context.MODE_PRIVATE);
    }

    public static List<Preset> all(Context c) {
        List<Preset> out = new ArrayList<>();
        String raw = sp(c).getString("list", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String[] f = line.split("\t", 4);
            if (f.length < 4) continue;
            try {
                long id = Long.parseLong(f[0]);
                long sec = Long.parseLong(f[1]);
                String name = f[2];
                List<String> apps = new ArrayList<>();
                if (!f[3].isEmpty()) {
                    for (String p : f[3].split(",")) {
                        String trimmed = p.trim();
                        if (!trimmed.isEmpty()) apps.add(trimmed);
                    }
                }
                out.add(new Preset(id, name, sec, apps));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static synchronized void save(Context c, Preset preset) {
        List<Preset> list = all(c);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == preset.id) {
                list.set(i, preset);
                replaced = true;
                break;
            }
        }
        if (!replaced) list.add(preset);
        writeAll(c, list);
    }

    public static synchronized void delete(Context c, long id) {
        List<Preset> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == id) list.remove(i);
        }
        writeAll(c, list);
    }

    private static void writeAll(Context c, List<Preset> list) {
        StringBuilder sb = new StringBuilder();
        for (Preset p : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(p.id).append('\t')
                    .append(p.seconds).append('\t')
                    .append(p.name.replace('\t', ' ').replace('\n', ' ')).append('\t')
                    .append(TextUtils.join(",", p.apps));
        }
        sp(c).edit().putString("list", sb.toString()).apply();
    }
}
