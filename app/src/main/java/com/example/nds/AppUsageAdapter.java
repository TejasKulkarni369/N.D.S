package com.example.nds;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AppUsageAdapter extends RecyclerView.Adapter<AppUsageAdapter.VH> {

    public interface Listener {
        void onClick(AppUsage u, View sourceView);
    }

    private List<AppUsage> items = new ArrayList<>();
    private final Listener listener;
    private final Map<String, Drawable> lockedIcons = new HashMap<>();

    public AppUsageAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<AppUsage> list) {
        final List<AppUsage> old = items;
        if (old.size() == list.size()) {
            boolean same = true;
            for (int i = 0; i < old.size(); i++) {
                AppUsage a = old.get(i);
                AppUsage b = list.get(i);
                if (!a.pkg.equals(b.pkg) || a.usedMin != b.usedMin
                        || a.limitMin != b.limitMin || !a.name.equals(b.name)
                        || (a.usedMs / 15000L) != (b.usedMs / 15000L)) {
                    same = false;
                    break;
                }
            }
            if (same) return;   // nothing changed: skip DiffUtil allocation on main thread
        }
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return old.size();
            }

            @Override
            public int getNewListSize() {
                return list.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                return old.get(oldPos).pkg.equals(list.get(newPos).pkg);
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                AppUsage a = old.get(oldPos);
                AppUsage b = list.get(newPos);
                return a.usedMin == b.usedMin
                        && a.limitMin == b.limitMin
                        && a.name.equals(b.name)
                        && (a.usedMs / 15000L) == (b.usedMs / 15000L);
            }
        });
        items = list;
        diff.dispatchUpdatesTo(this);
    }

    static class VH extends RecyclerView.ViewHolder {
        ImageView logo, lock;
        TextView name, time;
        GlowBarView bar;

        VH(View v) {
            super(v);
            logo = v.findViewById(R.id.appLogo);
            lock = v.findViewById(R.id.appLock);
            name = v.findViewById(R.id.appName);
            time = v.findViewById(R.id.appTime);
            bar = v.findViewById(R.id.appBar);
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app_usage, parent, false);
        return new VH(v);
    }

    // grey logo with the red lock badge (kept so it is not rebuilt every second)
    private Drawable lockedIcon(Context ctx, String pkg) {
        Drawable d = lockedIcons.get(pkg);
        if (d == null) {
            try {
                d = LockedIcon.of(ctx, ctx.getPackageManager().getApplicationIcon(pkg));
                lockedIcons.put(pkg, d);
            } catch (PackageManager.NameNotFoundException e) {
                return null;
            }
        }
        return d;
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AppUsage u = items.get(position);
        Context ctx = h.itemView.getContext();
        boolean locked = u.limitMin > 0 && u.usedMin >= u.limitMin;

        h.name.setText(u.name);

        int red = ContextCompat.getColor(ctx, R.color.locked);
        int orange = ContextCompat.getColor(ctx, R.color.orange);

        // only swap the card background when the state changes (avoids flicker)
        Object lastState = h.itemView.getTag();
        if (lastState == null || (Boolean) lastState != locked) {
            boolean lite = Perf.lite(ctx);
            int bg = locked
                    ? (lite ? R.drawable.glass_card_locked_lite : R.drawable.glass_card_locked)
                    : (lite ? R.drawable.glass_card_lite : R.drawable.glass_card);
            h.itemView.setBackgroundResource(bg);
            h.itemView.setTag(locked);
        }

        if (locked) {
            h.logo.setImageDrawable(lockedIcon(ctx, u.pkg));
            h.logo.setVisibility(View.VISIBLE);
            h.lock.setVisibility(View.VISIBLE);
            h.time.setText("Locked");
            h.time.setTextColor(red);
            h.bar.setBarColor(red);
            h.bar.setProgress(1f);
        } else {
            h.logo.setVisibility(View.GONE);
            h.lock.setVisibility(View.GONE);
            h.time.setText(UsageRepository.formatMinutes(u.usedMin) + " / "
                    + UsageRepository.formatMinutes(u.limitMin));
            h.time.setTextColor(ContextCompat.getColor(ctx, R.color.orange_soft));
            h.bar.setBarColor(orange);
            h.bar.setProgress(u.limitMin > 0 ? u.usedMs / (u.limitMin * 60000f) : 0f);
        }

        h.itemView.setOnClickListener(v -> listener.onClick(u, v));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }
}