package com.example.nds;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Shows 7-day Reel history and only the installed apps that offer Reels / short videos. */
public class ReelCounterDialog {

    public static void show(Activity activity, View sourceView, Runnable onReset) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        CardDialog d = new CardDialog(activity, R.style.NdsDialog);
        d.setContentView(R.layout.dialog_reel_counter);

        bindCounts(activity, d);

        View a11yBox = d.findViewById(R.id.reelA11yBox);
        if (!GuardAccessibilityService.isRunning()) {
            a11yBox.setVisibility(View.VISIBLE);
            d.findViewById(R.id.reelA11yBtn).setOnClickListener(v -> {
                d.dismiss();
                activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            });
        }

        d.findViewById(R.id.reelAddApp).setOnClickListener(
                v -> openAddAppPicker(activity, d, v));
        d.findViewById(R.id.reelClose).setOnClickListener(v -> d.dismiss());

        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.3f);
        }
        BlurHelper.blurBehind(activity.findViewById(R.id.main), d, sourceView);
        d.show();
    }

    private static void bindCounts(Activity activity, CardDialog d) {
        List<ReelStore.DayStats> days = ReelStore.last7Days(activity);
        int weekTotal = 0;
        int maxDay = 1;
        for (ReelStore.DayStats day : days) {
            weekTotal += day.total;
            if (day.total > maxDay) maxDay = day.total;
        }
        int today = days.isEmpty() ? 0 : days.get(0).total;

        ((TextView) d.findViewById(R.id.reelDlgTotal)).setText(
                weekTotal + (weekTotal == 1 ? " reel in 7 days" : " reels in 7 days")
                        + "  ·  Today: " + today);

        LinearLayout hist = d.findViewById(R.id.reelDlgHistory);
        if (hist != null) {
            hist.removeAllViews();
            LayoutInflater inf = LayoutInflater.from(activity);
            for (ReelStore.DayStats day : days) {
                View row = inf.inflate(R.layout.item_history_day, hist, false);
                ((TextView) row.findViewById(R.id.histDay)).setText(day.label);
                row.findViewById(R.id.histOpened).setVisibility(View.GONE);
                ((TextView) row.findViewById(R.id.histTime)).setText(
                        day.total + (day.total == 1 ? " reel" : " reels"));
                ((GlowBarView) row.findViewById(R.id.histBar))
                        .setProgress(day.total / (float) maxDay);
                hist.addView(row);
            }
        }

        LinearLayout appsBox = d.findViewById(R.id.reelDlgApps);
        if (appsBox != null) {
            appsBox.removeAllViews();
            TextView scanning = new TextView(activity);
            scanning.setText("Scanning installed apps for Reels / Shorts...");
            scanning.setTextColor(activity.getColor(R.color.text_dim));
            scanning.setTextSize(13);
            appsBox.addView(scanning);

            Io.run(() -> {
                List<ReelStore.AppEntry> apps = ReelStore.detectedApps(activity);
                Io.ui(activity, () -> {
                    if (!d.isShowing()) return;
                    renderApps(activity, appsBox, apps);
                });
            });
        }
    }

    private static void renderApps(Activity activity, LinearLayout appsBox,
                                   List<ReelStore.AppEntry> apps) {
        appsBox.removeAllViews();
        float density = activity.getResources().getDisplayMetrics().density;

        if (apps.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText("No installed apps found. Tap + Add app to add one.");
            empty.setTextColor(activity.getColor(R.color.text_dim));
            empty.setTextSize(13);
            appsBox.addView(empty);
            return;
        }

        for (int i = 0; i < apps.size(); i++) {
            ReelStore.AppEntry app = apps.get(i);
            int count = ReelStore.weekFor(activity, app.pkg);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            if (i > 0) row.setPadding(0, (int) (10 * density), 0, 0);

            ImageView icon = new ImageView(activity);
            int iconSize = (int) (28 * density);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            iconLp.setMarginEnd((int) (10 * density));
            icon.setLayoutParams(iconLp);
            Drawable dr = AppIcons.get(activity, app.pkg);
            if (dr != null) icon.setImageDrawable(dr);

            LinearLayout info = new LinearLayout(activity);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = new TextView(activity);
            name.setText(app.label);
            name.setTextColor(activity.getColor(R.color.text));
            name.setTextSize(14);

            TextView section = new TextView(activity);
            section.setText(app.section);
            section.setTextColor(activity.getColor(R.color.text_dim));
            section.setTextSize(11);

            info.addView(name);
            info.addView(section);

            TextView cnt = new TextView(activity);
            cnt.setText(count + (count == 1 ? " reel" : " reels"));
            cnt.setTextColor(activity.getColor(R.color.orange_soft));
            cnt.setTextSize(14);
            cnt.setTypeface(null, android.graphics.Typeface.BOLD);

            row.addView(icon);
            row.addView(info);
            row.addView(cnt);

            if (app.custom) {
                TextView remove = new TextView(activity);
                remove.setText("✕");
                remove.setTextColor(activity.getColor(R.color.text_dim));
                remove.setTextSize(13);
                remove.setPadding((int) (12 * density), (int) (4 * density),
                        (int) (2 * density), (int) (4 * density));
                remove.setOnClickListener(v -> {
                    ReelStore.removeCustomApp(activity, app.pkg);
                    refreshApps(activity, appsBox);
                });
                row.addView(remove);
            }

            appsBox.addView(row);
        }
    }

    private static void refreshApps(Activity activity, LinearLayout appsBox) {
        Io.run(() -> {
            List<ReelStore.AppEntry> apps = ReelStore.detectedApps(activity);
            Io.ui(activity, () -> renderApps(activity, appsBox, apps));
        });
    }

    private static void openAddAppPicker(Activity activity, CardDialog parent, View source) {
        CardDialog picker = new CardDialog(activity, R.style.NdsDialog);
        picker.setContentView(R.layout.dialog_pick_app);
        picker.findViewById(R.id.pickClose).setOnClickListener(v -> picker.dismiss());

        RecyclerView list = picker.findViewById(R.id.pickList);
        list.setLayoutManager(new LinearLayoutManager(activity));

        final String[] query = {""};
        final CustomPickAdapter[] holder = new CustomPickAdapter[1];
        AppSearch.bind(picker.findViewById(R.id.pickSearch), q -> {
            query[0] = q;
            if (holder[0] != null) holder[0].filter(q);
        });

        LinearLayout appsBox = parent.findViewById(R.id.reelDlgApps);
        Io.run(() -> {
            Set<String> existing = new HashSet<>();
            for (ReelStore.AppEntry entry : ReelStore.detectedApps(activity)) {
                existing.add(entry.pkg);
            }
            List<AppList.Item> candidates = new ArrayList<>();
            String self = activity.getPackageName();
            for (AppList.Item item : AppList.load(activity)) {
                if (item.pkg.equals(self) || existing.contains(item.pkg)) continue;
                candidates.add(item);
            }
            Io.ui(activity, () -> {
                if (!picker.isShowing()) return;
                CustomPickAdapter adapter = new CustomPickAdapter(candidates, item -> {
                    ReelStore.addCustomApp(activity, item.pkg);
                    picker.dismiss();
                    if (parent.isShowing() && appsBox != null) {
                        refreshApps(activity, appsBox);
                    }
                });
                holder[0] = adapter;
                list.setAdapter(adapter);
                adapter.filter(query[0]);
            });
        });

        Window w = picker.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.4f);
        }
        BlurHelper.blurBehind(activity.findViewById(R.id.main), picker, source);
        picker.show();
    }

    private interface OnAppPicked {
        void onPick(AppList.Item item);
    }

    private static class CustomPickAdapter extends RecyclerView.Adapter<CustomPickAdapter.VH> {
        private final List<AppList.Item> all;
        private List<AppList.Item> items;
        private final OnAppPicked onPick;

        CustomPickAdapter(List<AppList.Item> items, OnAppPicked onPick) {
            this.all = items;
            this.items = items;
            this.onPick = onPick;
        }

        void filter(String query) {
            List<AppList.Item> next = AppSearch.filter(all, query);
            DiffUtil.DiffResult diff = AppSearch.diff(items, next);
            items = next;
            diff.dispatchUpdatesTo(this);
        }

        static class VH extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView name;

            VH(View v) {
                super(v);
                icon = v.findViewById(R.id.setupIcon);
                name = v.findViewById(R.id.setupName);
                v.findViewById(R.id.setupHint).setVisibility(View.GONE);
                v.findViewById(R.id.setupCheck).setVisibility(View.GONE);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_setup_app, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AppList.Item item = items.get(position);
            h.name.setText(item.label);
            AppIcons.bind(h.icon, item.pkg);
            h.itemView.setOnClickListener(v -> onPick.onPick(item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
