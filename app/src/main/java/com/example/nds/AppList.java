package com.example.nds;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Two-tier app list cache:
 * - L1: In-memory pre-indexed list (0ms read)
 * - L2: Compact binary file in noBackupFilesDir (<1ms cold read, no JSON/XML overhead)
 */
public class AppList {

    private static final long CACHE_TTL_MS = 5 * 60_000L;
    private static final int MAGIC = 0x4E445331;   // "NDS1"
    private static List<Item> cache = null;
    private static long cachedAt = 0L;
    private static volatile boolean refreshing = false;

    public static class Item {
        public final String pkg;
        public final String label;
        final String norm;
        final String[] words;
        final String initials;

        Item(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
            this.norm = AppSearch.normalize(label);
            this.words = AppSearch.extractWords(label);
            StringBuilder init = new StringBuilder(this.words.length);
            for (String w : this.words) {
                if (!w.isEmpty()) init.append(w.charAt(0));
            }
            this.initials = init.toString();
        }
    }

    public static boolean isWarm() {
        return cache != null && !cache.isEmpty();
    }

    public static synchronized void invalidate() {
        cache = null;
        cachedAt = 0L;
    }

    private static File diskFile(Context ctx) {
        return new File(ctx.getApplicationContext().getNoBackupFilesDir(), "applist.bin");
    }

    /** Returns cached list from L1 RAM or L2 binary disk immediately, refreshing in background if stale. */
    public static synchronized List<Item> load(Context ctx) {
        long now = SystemClock.elapsedRealtime();
        if (cache != null && !cache.isEmpty()) {
            if (now - cachedAt >= CACHE_TTL_MS) refreshAsync(ctx);
            return new ArrayList<>(cache);
        }

        List<Item> disk = readDisk(ctx);
        if (!disk.isEmpty()) {
            cache = disk;
            cachedAt = 0L;   // quietly refresh from PackageManager in background
            refreshAsync(ctx);
            return new ArrayList<>(disk);
        }

        return refreshNow(ctx);
    }

    private static void refreshAsync(Context ctx) {
        if (refreshing) return;
        refreshing = true;
        final Context app = ctx.getApplicationContext();
        Io.run(() -> {
            try {
                refreshNow(app);
            } finally {
                refreshing = false;
            }
        });
    }

    @SuppressWarnings("deprecation")
    public static synchronized List<Item> refreshNow(Context ctx) {
        PackageManager pm = ctx.getPackageManager();

        String home = null;
        ResolveInfo h = pm.resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        if (h != null) home = h.activityInfo.packageName;

        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String, Item> map = new LinkedHashMap<>();
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(ctx.getPackageName()) || pkg.equals(home) || map.containsKey(pkg)) {
                continue;
            }
            String label = ri.loadLabel(pm).toString();
            map.put(pkg, new Item(pkg, label));
            UsageRepository.cacheLabel(pkg, label);
        }

        List<Item> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        cache = new ArrayList<>(out);
        cachedAt = SystemClock.elapsedRealtime();
        writeDisk(ctx, out);
        return out;
    }

    private static List<Item> readDisk(Context ctx) {
        List<Item> out = new ArrayList<>();
        File f = diskFile(ctx);
        if (!f.exists()) return out;
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new FileInputStream(f), 8192))) {
            if (in.readInt() != MAGIC) return out;
            int count = in.readInt();
            if (count < 0 || count > 5000) return out;
            for (int i = 0; i < count; i++) {
                String pkg = in.readUTF();
                String label = in.readUTF();
                out.add(new Item(pkg, label));
                UsageRepository.cacheLabel(pkg, label);
            }
        } catch (Exception ignored) {
            out.clear();
        }
        return out;
    }

    private static void writeDisk(Context ctx, List<Item> list) {
        File f = diskFile(ctx);
        File tmp = new File(f.getParentFile(), "applist.bin.tmp");
        try (DataOutputStream out = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(tmp), 8192))) {
            out.writeInt(MAGIC);
            out.writeInt(list.size());
            for (Item it : list) {
                out.writeUTF(it.pkg);
                out.writeUTF(it.label);
            }
            out.flush();
            if (f.exists()) f.delete();
            tmp.renameTo(f);
        } catch (Exception ignored) {
        }
    }
}
