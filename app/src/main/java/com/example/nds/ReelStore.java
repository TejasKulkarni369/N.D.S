package com.example.nds;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Scans installed apps for Reels / Shorts / short-video sections and tracks
 * how many short videos the user scrolled today and over the last 7 days.
 */
public class ReelStore {

    public static final String PKG_INSTAGRAM = "com.instagram.android";
    public static final String PKG_YOUTUBE = "com.google.android.youtube";
    public static final String PKG_FACEBOOK = "com.facebook.katana";
    public static final String PKG_SNAPCHAT = "com.snapchat.android";

    public static class AppEntry {
        public final String pkg;
        public final String label;
        public final String section;
        public final boolean custom;

        public AppEntry(String pkg, String label, String section) {
            this(pkg, label, section, false);
        }

        public AppEntry(String pkg, String label, String section, boolean custom) {
            this.pkg = pkg;
            this.label = label;
            this.section = section;
            this.custom = custom;
        }
    }

    public static class DayStats {
        public final String date;
        public final String label;
        public final int total;

        DayStats(String date, String label, int total) {
            this.date = date;
            this.label = label;
            this.total = total;
        }
    }

    private static final Map<String, String> KNOWN_SECTIONS = new HashMap<>();
    static {
        KNOWN_SECTIONS.put(PKG_INSTAGRAM, "Reels");
        KNOWN_SECTIONS.put("com.instagram.lite", "Reels");
        KNOWN_SECTIONS.put(PKG_YOUTUBE, "Shorts");
        KNOWN_SECTIONS.put(PKG_FACEBOOK, "Reels");
        KNOWN_SECTIONS.put("com.facebook.lite", "Reels");
        KNOWN_SECTIONS.put(PKG_SNAPCHAT, "Spotlight");
        KNOWN_SECTIONS.put("com.zhiliaoapp.musically", "Short videos");
        KNOWN_SECTIONS.put("com.ss.android.ugc.trill", "Short videos");
        KNOWN_SECTIONS.put("in.mohalla.video", "Short videos");      // Moj
        KNOWN_SECTIONS.put("com.eterno.shortvideos", "Short videos"); // Josh
        KNOWN_SECTIONS.put("in.mohalla.sharechat", "Short videos");   // ShareChat
        KNOWN_SECTIONS.put("io.chingari.app", "Short videos");        // Chingari
        KNOWN_SECTIONS.put("video.like", "Short videos");             // Likee
        KNOWN_SECTIONS.put("co.triller.droid", "Short videos");       // Triller
    }

    private static final String[] ACTIVITY_KEYWORDS = {
            "reel", "reels", "shorts", "clips", "spotlight", "shortvideo"
    };

    private static final long SCAN_TTL_MS = 24 * 60 * 60_000L;
    private static volatile List<AppEntry> cachedApps = null;
    private static volatile Set<String> cachedPkgs = null;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("reels", Context.MODE_PRIVATE);
    }

    private static String totalKey(String date) {
        return "hist_total_" + date;
    }

    private static String appKey(String pkg, String date) {
        return "hist_" + pkg + "_" + date;
    }

    /** Returns packages manually added by the user to the Reel counter. */
    public static synchronized Set<String> customPackages(Context c) {
        return new HashSet<>(sp(c).getStringSet("custom_pkgs", Collections.emptySet()));
    }

    public static synchronized void addCustomApp(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        Set<String> set = customPackages(c);
        set.add(pkg);
        sp(c).edit().putStringSet("custom_pkgs", set).remove("scan_cache").putLong("scan_at", 0L).apply();
        invalidateScan();
    }

    public static synchronized void removeCustomApp(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        Set<String> set = customPackages(c);
        if (set.remove(pkg)) {
            sp(c).edit().putStringSet("custom_pkgs", set).remove("scan_cache").putLong("scan_at", 0L).apply();
            invalidateScan();
        }
    }

    /** Scans installed Social apps for Reels / Shorts sections, plus user-added custom apps. */
    public static synchronized List<AppEntry> detectedApps(Context c) {
        if (cachedApps != null) return cachedApps;
        Context app = c.getApplicationContext();
        SharedPreferences p = sp(app);
        long savedAt = p.getLong("scan_at", 0L);
        String savedRaw = p.getString("scan_cache", null);
        if (savedRaw != null && System.currentTimeMillis() - savedAt < SCAN_TTL_MS) {
            List<AppEntry> disk = new ArrayList<>();
            Set<String> diskPkgs = new HashSet<>();
            for (String line : savedRaw.split("\n")) {
                if (line.isEmpty()) continue;
                String[] f = line.split("\t", 4);
                if (f.length < 4) continue;
                AppEntry e = new AppEntry(f[0], f[1], f[2], "1".equals(f[3]));
                disk.add(e);
                diskPkgs.add(e.pkg);
            }
            cachedApps = Collections.unmodifiableList(disk);
            cachedPkgs = Collections.unmodifiableSet(diskPkgs);
            return cachedApps;
        }

        PackageManager pm = app.getPackageManager();
        List<AppList.Item> installed = AppList.load(app);
        Set<String> customSet = customPackages(app);

        List<AppEntry> found = new ArrayList<>();
        Set<String> pkgs = new HashSet<>();

        for (AppList.Item item : installed) {
            if (item.pkg.equals(app.getPackageName())) continue;
            if (pm.getLaunchIntentForPackage(item.pkg) == null) continue;

            boolean isCustom = customSet.contains(item.pkg);
            String section = null;
            if (isSocialMediaApp(pm, item.pkg)) {
                section = KNOWN_SECTIONS.get(item.pkg);
                if (section == null) {
                    section = scanActivitiesForReels(pm, item.pkg, item.label);
                }
            }
            if (section == null && isCustom) {
                String known = KNOWN_SECTIONS.get(item.pkg);
                section = known != null ? known + " · Custom" : "Custom";
            }
            if (section != null) {
                found.add(new AppEntry(item.pkg, item.label, section, isCustom));
                pkgs.add(item.pkg);
            }
        }

        Collections.sort(found, (a, b) -> a.label.compareToIgnoreCase(b.label));
        StringBuilder sb = new StringBuilder();
        for (AppEntry e : found) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.pkg).append('\t')
                    .append(e.label.replace('\t', ' ').replace('\n', ' ')).append('\t')
                    .append(e.section.replace('\t', ' ').replace('\n', ' ')).append('\t')
                    .append(e.custom ? '1' : '0');
        }
        p.edit()
                .putString("scan_cache", sb.toString())
                .putLong("scan_at", System.currentTimeMillis())
                .apply();
        cachedApps = Collections.unmodifiableList(found);
        cachedPkgs = Collections.unmodifiableSet(pkgs);
        return cachedApps;
    }

    /** Pure in-memory lookup safe for the AccessibilityService main thread (no PackageManager scan). */
    public static boolean isTrackedAppCached(String pkg) {
        if (pkg == null) return false;
        Set<String> pkgs = cachedPkgs;
        return pkgs != null && pkgs.contains(pkg);
    }

    public static boolean isTrackedApp(Context c, String pkg) {
        if (pkg == null) return false;
        Set<String> pkgs = cachedPkgs;
        if (pkgs == null) {
            detectedApps(c);
            pkgs = cachedPkgs;
        }
        return pkgs != null && pkgs.contains(pkg);
    }

    public static void invalidateScan() {
        cachedApps = null;
        cachedPkgs = null;
    }

    private static boolean isSocialMediaApp(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return ai != null && ai.category == ApplicationInfo.CATEGORY_SOCIAL;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String scanActivitiesForReels(PackageManager pm, String pkg, String label) {
        String lowPkg = pkg.toLowerCase(Locale.ROOT);
        String lowLabel = label == null ? "" : label.toLowerCase(Locale.ROOT);
        if (containsKeyword(lowPkg) || containsKeyword(lowLabel)) {
            return "Reels / Shorts";
        }
        try {
            PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES);
            if (info != null && info.activities != null) {
                for (ActivityInfo ai : info.activities) {
                    if (ai == null || ai.name == null) continue;
                    String lowAct = ai.name.toLowerCase(Locale.ROOT);
                    if (containsKeyword(lowAct)) {
                        if (lowAct.contains("short")) return "Shorts";
                        if (lowAct.contains("spotlight")) return "Spotlight";
                        return "Reels";
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean containsKeyword(String s) {
        for (String kw : ACTIVITY_KEYWORDS) {
            if (s.contains(kw)) return true;
        }
        return false;
    }

    private static void ensureToday(Context c) {
        SharedPreferences p = sp(c);
        String today = TrustedClock.today(c);
        String prevDay = p.getString("day", "");
        if (today.equals(prevDay)) return;

        SharedPreferences.Editor ed = p.edit();
        if (!prevDay.isEmpty() && !p.contains(totalKey(prevDay))) {
            int oldTotal = p.getInt("total", 0);
            if (oldTotal > 0) {
                ed.putInt(totalKey(prevDay), oldTotal);
            }
        }

        ed.putString("day", today)
                .putInt("total", p.getInt(totalKey(today), 0));

        // Clear per-app today counters and prune history older than 7 days
        try {
            LocalDate cutoff = LocalDate.parse(today).minusDays(7);
            for (Map.Entry<String, ?> entry : p.getAll().entrySet()) {
                String k = entry.getKey();
                if (k.startsWith("today_")) {
                    ed.remove(k);
                    continue;
                }
                if (!k.startsWith("hist_")) continue;
                int idx = k.lastIndexOf('_');
                if (idx <= 0 || idx + 1 >= k.length()) continue;
                String dStr = k.substring(idx + 1);
                try {
                    if (LocalDate.parse(dStr).isBefore(cutoff)) {
                        ed.remove(k);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        ed.apply();
    }

    public static synchronized void increment(Context c, String pkg) {
        ensureToday(c);
        SharedPreferences p = sp(c);
        String today = TrustedClock.today(c);
        int total = p.getInt("total", 0) + 1;
        int appCount = p.getInt(appKey(pkg, today), 0) + 1;
        p.edit()
                .putInt("total", total)
                .putInt(totalKey(today), total)
                .putInt(appKey(pkg, today), appCount)
                .apply();
    }

    public static synchronized int todayCount(Context c) {
        ensureToday(c);
        return sp(c).getInt("total", 0);
    }

    public static synchronized int todayFor(Context c, String pkg) {
        ensureToday(c);
        return sp(c).getInt(appKey(pkg, TrustedClock.today(c)), 0);
    }

    public static synchronized List<DayStats> last7Days(Context c) {
        ensureToday(c);
        SharedPreferences p = sp(c);
        String todayStr = TrustedClock.today(c);
        LocalDate today;
        try {
            today = LocalDate.parse(todayStr);
        } catch (Exception e) {
            today = LocalDate.now();
        }

        List<DayStats> out = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            LocalDate d = today.minusDays(i);
            String ds = d.toString();
            String label;
            if (i == 0) label = "Today";
            else if (i == 1) label = "Yesterday";
            else label = d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.getDefault());

            int total = (i == 0) ? p.getInt("total", 0) : p.getInt(totalKey(ds), 0);
            out.add(new DayStats(ds, label, total));
        }
        return out;
    }

    public static synchronized int weekTotal(Context c) {
        int sum = 0;
        for (DayStats d : last7Days(c)) sum += d.total;
        return sum;
    }

    public static synchronized int weekFor(Context c, String pkg) {
        ensureToday(c);
        SharedPreferences p = sp(c);
        String todayStr = TrustedClock.today(c);
        LocalDate today;
        try {
            today = LocalDate.parse(todayStr);
        } catch (Exception e) {
            today = LocalDate.now();
        }
        int sum = 0;
        for (int i = 0; i < 7; i++) {
            sum += p.getInt(appKey(pkg, today.minusDays(i).toString()), 0);
        }
        return sum;
    }

    public static synchronized void resetToday(Context c) {
        String today = TrustedClock.today(c);
        SharedPreferences p = sp(c);
        SharedPreferences.Editor ed = p.edit()
                .putString("day", today)
                .putInt("total", 0)
                .putInt(totalKey(today), 0);
        for (String k : p.getAll().keySet()) {
            if (k.startsWith("hist_") && k.endsWith("_" + today)) {
                ed.putInt(k, 0);
            }
        }
        ed.apply();
    }
}
