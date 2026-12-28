package com.example.nds;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.List;

public class LimitAdapter extends RecyclerView.Adapter<LimitAdapter.VH> {

    public interface Listener {
        void onChange(AppUsage u, int delta);
    }

    private List<AppUsage> items;
    private final Listener listener;

    public LimitAdapter(List<AppUsage> items, Listener listener) {
        this.items = items;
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
                        || a.limitMin != b.limitMin || !a.name.equals(b.name)) {
                    same = false;
                    break;
                }
            }
            if (same) return;
        }
        androidx.recyclerview.widget.DiffUtil.DiffResult diff =
                androidx.recyclerview.widget.DiffUtil.calculateDiff(
                        new androidx.recyclerview.widget.DiffUtil.Callback() {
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
                                        && a.name.equals(b.name);
                            }
                        });
        items = list;
        diff.dispatchUpdatesTo(this);
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView name, note, value;
        MaterialButton minus, plus;

        VH(View v) {
            super(v);
            name = v.findViewById(R.id.limitName);
            note = v.findViewById(R.id.limitNote);
            value = v.findViewById(R.id.limitValue);
            minus = v.findViewById(R.id.btnMinus);
            plus = v.findViewById(R.id.btnPlus);
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_limit, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AppUsage u = items.get(position);
        Context ctx = h.itemView.getContext();

        boolean locked = u.limitMin > 0 && u.usedMin >= u.limitMin;
        int pending = LimitStore.getPending(ctx, u.pkg);

        h.name.setText(u.name);
        h.value.setText(UsageRepository.formatMinutes(u.limitMin));

        if (locked) {
            h.note.setText("Locked until tomorrow");
        } else if (pending > 0) {
            h.note.setText("Raising to " + UsageRepository.formatMinutes(pending) + " tomorrow");
        } else {
            h.note.setText("Used " + UsageRepository.formatMinutes(u.usedMin) + " today");
        }

        h.minus.setEnabled(!locked);
        h.plus.setEnabled(!locked);
        h.minus.setAlpha(locked ? 0.4f : 1f);
        h.plus.setAlpha(locked ? 0.4f : 1f);

        h.minus.setOnClickListener(v -> listener.onChange(u, -LimitStore.STEP));
        h.plus.setOnClickListener(v -> listener.onChange(u, LimitStore.STEP));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }
}