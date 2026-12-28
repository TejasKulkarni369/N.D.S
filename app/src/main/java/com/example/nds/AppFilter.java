package com.example.nds;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Category filter for app pickers ("Add app" and "Focus mode"):
 * All, Social, Default OS, Games, Media, Productivity.
 */
public class AppFilter {

    public static final int ALL = 0;
    public static final int SOCIAL = 1;
    public static final int OS = 2;
    public static final int GAMES = 3;
    public static final int MEDIA = 4;
    public static final int PRODUCTIVITY = 5;

    private static final String[] LABELS = {
            "All", "Social", "Default OS", "Games", "Media", "Productivity"
    };

    // Cached [category, flags] per package so switching chips or typing is instant
    private static final Map<String, int[]> META = new ConcurrentHashMap<>();

    public interface OnCategorySelected {
        void onSelect(int category);
    }

    public static List<AppList.Item> filter(Context ctx, List<AppList.Item> all,
                                            int category, String query) {
        if (category == ALL) {
            return AppSearch.filter(all, query);
        }
        List<AppList.Item> subset = new ArrayList<>();
        PackageManager pm = ctx.getApplicationContext().getPackageManager();
        for (AppList.Item item : all) {
            if (matches(pm, item.pkg, category)) {
                subset.add(item);
            }
        }
        return AppSearch.filter(subset, query);
    }

    private static boolean matches(PackageManager pm, String pkg, int category) {
        int[] meta = META.get(pkg);
        if (meta == null) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                meta = new int[]{ai.category, ai.flags};
            } catch (Exception e) {
                meta = new int[]{ApplicationInfo.CATEGORY_UNDEFINED, 0};
            }
            META.put(pkg, meta);
        }
        int cat = meta[0];
        int flags = meta[1];
        switch (category) {
            case SOCIAL:
                return cat == ApplicationInfo.CATEGORY_SOCIAL;
            case OS:
                return (flags & (ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            case GAMES:
                return cat == ApplicationInfo.CATEGORY_GAME;
            case MEDIA:
                return cat == ApplicationInfo.CATEGORY_VIDEO
                        || cat == ApplicationInfo.CATEGORY_AUDIO;
            case PRODUCTIVITY:
                return cat == ApplicationInfo.CATEGORY_PRODUCTIVITY;
            default:
                return true;
        }
    }

    public static void bindChips(Context ctx, LinearLayout container, OnCategorySelected listener) {
        if (container == null) return;
        float d = ctx.getResources().getDisplayMetrics().density;
        container.removeAllViews();
        TextView[] chips = new TextView[LABELS.length];

        for (int i = 0; i < LABELS.length; i++) {
            final int cat = i;
            TextView tv = new TextView(ctx);
            tv.setText(LABELS[i]);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(12);
            tv.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < LABELS.length - 1) lp.setMarginEnd((int) (8 * d));
            tv.setOnClickListener(v -> {
                for (int j = 0; j < chips.length; j++) {
                    Chip.style(chips[j], j == cat, d, 14);
                }
                if (listener != null) listener.onSelect(cat);
            });
            chips[i] = tv;
            Chip.style(tv, i == ALL, d, 14);
            container.addView(tv, lp);
        }
    }
}
