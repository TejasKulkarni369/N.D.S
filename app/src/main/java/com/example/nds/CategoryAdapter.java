package com.example.nds;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Set;

public class CategoryAdapter extends RecyclerView.Adapter<CategoryAdapter.VH> {

    private final List<AppList.Item> all;      // every app
    private List<AppList.Item> items;           // the ones shown (what the search keeps)
    private final Set<String> locked;   // apps whose limit is used up today

    public CategoryAdapter(List<AppList.Item> items, Set<String> locked) {
        this.all = items;
        this.items = items;
        this.locked = locked;
    }

    static class VH extends RecyclerView.ViewHolder {
        ImageView icon;
        TextView name, note, prod, dist, other;

        VH(View v) {
            super(v);
            icon = v.findViewById(R.id.catIcon);
            name = v.findViewById(R.id.catName);
            note = v.findViewById(R.id.catNote);
            prod = v.findViewById(R.id.tagProd);
            dist = v.findViewById(R.id.tagDist);
            other = v.findViewById(R.id.tagOther);
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app_category, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AppList.Item a = items.get(position);
        Context ctx = h.itemView.getContext();

        boolean isLocked = locked.contains(a.pkg);
        int cat = CategoryStore.get(ctx, a.pkg);
        int pending = CategoryStore.getPending(ctx, a.pkg);

        h.name.setText(a.label);

        if (isLocked) {
            Drawable icon = AppIcons.get(ctx, a.pkg);
            if (icon != null) icon = LockedIcon.of(ctx, icon);
            h.icon.setImageDrawable(icon);
        } else {
            AppIcons.bind(h.icon, a.pkg);
        }

        bindTags(h, cat, isLocked);

        if (isLocked) {
            h.note.setText("Locked until tomorrow");
            h.note.setTextColor(ContextCompat.getColor(ctx, R.color.locked));
            h.note.setVisibility(View.VISIBLE);
        } else if (pending >= 0) {
            h.note.setText("Moves to " + nameOf(pending) + " tomorrow");
            h.note.setTextColor(ContextCompat.getColor(ctx, R.color.text_dim));
            h.note.setVisibility(View.VISIBLE);
        } else {
            h.note.setVisibility(View.GONE);
        }

        h.prod.setOnClickListener(v -> pick(h, a, CategoryStore.PRODUCTIVE, isLocked));
        h.dist.setOnClickListener(v -> pick(h, a, CategoryStore.DISTRACTING, isLocked));
        h.other.setOnClickListener(v -> pick(h, a, CategoryStore.OTHER, isLocked));
    }

    private void pick(VH h, AppList.Item a, int cat, boolean isLocked) {
        if (isLocked) return;
        CategoryStore.set(h.itemView.getContext(), a.pkg, cat);
        int pos = h.getAdapterPosition();
        if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos);
    }

    private static String nameOf(int cat) {
        if (cat == CategoryStore.PRODUCTIVE) return "Productive";
        if (cat == CategoryStore.DISTRACTING) return "Distracting";
        return "Other";
    }

    private void bindTags(VH h, int cat, boolean dim) {
        Context ctx = h.itemView.getContext();
        style(h.prod, cat == CategoryStore.PRODUCTIVE,
                ContextCompat.getColor(ctx, R.color.productive), dim);
        style(h.dist, cat == CategoryStore.DISTRACTING,
                ContextCompat.getColor(ctx, R.color.orange), dim);
        style(h.other, cat == CategoryStore.OTHER,
                ContextCompat.getColor(ctx, R.color.others), dim);
    }

    private static void style(TextView t, boolean on, int color, boolean dim) {
        Drawable existing = t.getBackground();
        GradientDrawable bg;
        if (existing instanceof GradientDrawable) {
            bg = (GradientDrawable) existing;
        } else {
            bg = new GradientDrawable();
            bg.setCornerRadius(12 * t.getResources().getDisplayMetrics().density);
            t.setBackground(bg);
        }
        bg.setColor(on ? color : 0x14FFFFFF);
        t.setTextColor(on ? 0xFF1A0E05 : 0xFFC9C9CF);
        t.setAlpha(dim ? 0.45f : 1f);
    }

    // the search box + category filter: show only matching apps
    public void filter(Context ctx, int category, String query) {
        List<AppList.Item> next = AppFilter.filter(ctx, all, category, query);
        androidx.recyclerview.widget.DiffUtil.DiffResult diff = AppSearch.diff(items, next);
        items = next;
        diff.dispatchUpdatesTo(this);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }
}