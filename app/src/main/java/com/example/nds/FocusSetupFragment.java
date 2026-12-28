package com.example.nds;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class FocusSetupFragment extends Fragment {

    private static final int MIN_APPS = 1;   // pick at least 1 ...

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<AppList.Item> apps = new ArrayList<>();
    private final Set<String> picked = new LinkedHashSet<>();
    private View startBar;                 // the pinned "Start Focus" button
    private boolean startShown = false;

    private EditText hh, mm, ss;
    private TextView counter, swTime, swToggle, swReset;
    private LinearLayout presetList;
    private View presetScroll, presetEmpty;
    private RecyclerView list;
    private FocusPickAdapter pickAdapter;
    private String query = "";          // what is typed in the search box
    private int category = AppFilter.ALL;
    private long activePresetId = -1;

    // the stopwatch, ten times per second
    private final Runnable swTick = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            Context ctx = requireContext();
            long ms = StopwatchStore.elapsedMs(ctx);
            boolean running = StopwatchStore.isRunning(ctx);

            swTime.setText(formatWatch(ms));
            swToggle.setText(running ? "Pause" : (ms > 0 ? "Resume" : "Start"));
            swReset.setAlpha(ms > 0 ? 1f : 0.4f);

            if (running) handler.postDelayed(this, 100);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_focus_setup, container, false);

        hh = v.findViewById(R.id.focusH);
        mm = v.findViewById(R.id.focusM);
        ss = v.findViewById(R.id.focusS);
        counter = v.findViewById(R.id.focusCount);
        startBar = v.findViewById(R.id.focusStartBar);
        swTime = v.findViewById(R.id.swTime);
        swToggle = v.findViewById(R.id.swToggle);
        swReset = v.findViewById(R.id.swReset);
        presetList = v.findViewById(R.id.focusPresetList);
        presetScroll = v.findViewById(R.id.focusPresetScroll);
        presetEmpty = v.findViewById(R.id.focusPresetEmpty);
        list = v.findViewById(R.id.focusPickList);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));

        setTime(0, 25, 0);
        updateCounter();
        refreshPresets();
        v.findViewById(R.id.focusSavePreset).setOnClickListener(this::askSavePreset);

        // stopwatch buttons
        swToggle.setOnClickListener(b -> {
            Context ctx = requireContext();
            if (StopwatchStore.isRunning(ctx)) StopwatchStore.pause(ctx);
            else StopwatchStore.start(ctx);
            handler.removeCallbacks(swTick);
            handler.post(swTick);
        });
        swReset.setOnClickListener(b -> {
            StopwatchStore.reset(requireContext());
            handler.removeCallbacks(swTick);
            handler.post(swTick);
        });

        v.findViewById(R.id.preset25).setOnClickListener(b -> setTime(0, 25, 0));
        v.findViewById(R.id.preset60).setOnClickListener(b -> setTime(1, 0, 0));
        v.findViewById(R.id.preset120).setOnClickListener(b -> setTime(2, 0, 0));
        v.findViewById(R.id.focusBack).setOnClickListener(
                b -> ((MainActivity) requireActivity()).closeEditor());
        v.findViewById(R.id.focusStart).setOnClickListener(b -> start());

        // load the installed apps (without Phone and Contacts, they are always allowed,
        // and without the apps tagged Distracting)
        Context app = requireContext().getApplicationContext();
        Io.run(() -> {
            List<AppList.Item> all = AppList.load(app);
            String dialer = SystemApps.dialer(app);
            String contacts = SystemApps.contacts(app);
            Set<String> distracting = CategoryStore.distractingPackages(app);

            List<AppList.Item> filtered = new ArrayList<>();
            for (AppList.Item it : all) {
                if (it.pkg.equals(dialer) || it.pkg.equals(contacts)) continue;
                if (distracting.contains(it.pkg)) continue;   // Distracting apps are never emergency apps
                filtered.add(it);
            }

            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                apps.addAll(filtered);
                pickAdapter = new FocusPickAdapter(apps, picked, this::updateCounter);
                list.setAdapter(pickAdapter);
                pickAdapter.filter(requireContext(), category, query);
            });
        });

        // search + category filter (the chosen ones stay chosen)
        AppSearch.bind(v.findViewById(R.id.focusSearch), q -> {
            query = q;
            if (pickAdapter != null) pickAdapter.filter(requireContext(), category, q);
        });
        LinearLayout filterChips = v.findViewById(R.id.focusFilterChips);
        AppFilter.bindChips(requireContext(), filterChips, cat -> {
            category = cat;
            if (pickAdapter != null) pickAdapter.filter(requireContext(), category, query);
        });

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.post(swTick);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(swTick);
    }

    // HH:MM:SS.t (t = tenths of a second)
    private static String formatWatch(long ms) {
        long tenths = (ms / 100) % 10;
        long sec = (ms / 1000) % 60;
        long min = (ms / 60000) % 60;
        long hours = ms / 3600000;
        return String.format(Locale.US, "%02d:%02d:%02d.%d", hours, min, sec, tenths);
    }

    private void setTime(int h, int m, int s) {
        hh.setText(String.format(Locale.US, "%02d", h));
        mm.setText(String.format(Locale.US, "%02d", m));
        ss.setText(String.format(Locale.US, "%02d", s));
    }

    private void updateCounter() {
        counter.setText(picked.size() + "/" + FocusStore.APP_COUNT);
        showStart(picked.size() >= MIN_APPS);   // appears with the first chosen app
    }

    private int num(EditText et) {
        String t = et.getText().toString().trim();
        if (t.isEmpty()) return 0;
        try {
            return Integer.parseInt(t);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void refreshPresets() {
        if (!isAdded() || presetList == null) return;
        Context ctx = requireContext();
        float d = ctx.getResources().getDisplayMetrics().density;
        presetList.removeAllViews();

        List<FocusPresetStore.Preset> presets = FocusPresetStore.all(ctx);
        presetScroll.setVisibility(presets.isEmpty() ? View.GONE : View.VISIBLE);
        presetEmpty.setVisibility(presets.isEmpty() ? View.VISIBLE : View.GONE);

        for (int i = 0; i < presets.size(); i++) {
            FocusPresetStore.Preset p = presets.get(i);
            boolean selected = p.id == activePresetId;

            LinearLayout chip = new LinearLayout(ctx);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackgroundResource(selected
                    ? R.drawable.glass_card_accent : R.drawable.glass_card_flat);
            chip.setPadding((int) (14 * d), (int) (10 * d), (int) (10 * d), (int) (10 * d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < presets.size() - 1) lp.setMarginEnd((int) (8 * d));

            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(LinearLayout.VERTICAL);

            TextView nameTv = new TextView(ctx);
            nameTv.setText(p.name);
            nameTv.setTextColor(ctx.getColor(R.color.text));
            nameTv.setTextSize(13);
            nameTv.setTypeface(null, android.graphics.Typeface.BOLD);
            info.addView(nameTv);

            TextView subTv = new TextView(ctx);
            subTv.setText(formatPresetDuration(p.seconds) + " · " + p.apps.size()
                    + (p.apps.size() == 1 ? " app" : " apps"));
            subTv.setTextColor(ctx.getColor(selected ? R.color.orange_soft : R.color.text_dim));
            subTv.setTextSize(11);
            info.addView(subTv);

            TextView delTv = new TextView(ctx);
            delTv.setText("✕");
            delTv.setTextColor(ctx.getColor(R.color.text_dim));
            delTv.setTextSize(13);
            delTv.setPadding((int) (10 * d), (int) (4 * d), (int) (4 * d), (int) (4 * d));
            delTv.setOnClickListener(x -> {
                FocusPresetStore.delete(ctx, p.id);
                if (activePresetId == p.id) activePresetId = -1;
                refreshPresets();
            });

            chip.addView(info);
            chip.addView(delTv);
            chip.setOnClickListener(x -> applyPreset(p));
            presetList.addView(chip, lp);
        }
    }

    private void applyPreset(FocusPresetStore.Preset p) {
        activePresetId = p.id;
        long total = Math.max(1, Math.min(FocusStore.MAX_HOURS * 3600L, p.seconds));
        int h = (int) (total / 3600L);
        int m = (int) ((total % 3600L) / 60L);
        int s = (int) (total % 60L);
        setTime(h, m, s);

        picked.clear();
        Set<String> available = new LinkedHashSet<>();
        for (AppList.Item it : apps) available.add(it.pkg);
        for (String pkg : p.apps) {
            if (picked.size() >= FocusStore.APP_COUNT) break;
            if (apps.isEmpty() || available.contains(pkg)) {
                picked.add(pkg);
            }
        }
        if (pickAdapter != null) pickAdapter.notifyDataSetChanged();
        updateCounter();
        refreshPresets();
        Toast.makeText(requireContext(), "Loaded \"" + p.name + "\"", Toast.LENGTH_SHORT).show();
    }

    private void askSavePreset(View source) {
        Context ctx = requireContext();
        long total = num(hh) * 3600L + num(mm) * 60L + num(ss);
        if (total <= 0) {
            Toast.makeText(ctx, "Set a timer first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (total > FocusStore.MAX_HOURS * 3600L) {
            Toast.makeText(ctx, "Maximum is " + FocusStore.MAX_HOURS + " hours",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (picked.isEmpty()) {
            Toast.makeText(ctx, "Pick at least 1 emergency app first", Toast.LENGTH_SHORT).show();
            return;
        }

        CardDialog d = new CardDialog(ctx, R.style.NdsDialog);
        d.setContentView(R.layout.dialog_focus_preset);
        ((TextView) d.findViewById(R.id.presetSummary)).setText(
                formatPresetDuration(total) + "  ·  " + picked.size()
                        + (picked.size() == 1 ? " emergency app" : " emergency apps"));
        EditText nameEt = d.findViewById(R.id.presetName);
        d.findViewById(R.id.presetCancel).setOnClickListener(v -> d.dismiss());
        d.findViewById(R.id.presetSave).setOnClickListener(v -> {
            String name = nameEt.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(ctx, "Enter a preset name", Toast.LENGTH_SHORT).show();
                return;
            }
            long id = System.currentTimeMillis();
            FocusPresetStore.Preset preset = new FocusPresetStore.Preset(
                    id, name, total, new ArrayList<>(picked));
            FocusPresetStore.save(ctx, preset);
            activePresetId = id;
            d.dismiss();
            refreshPresets();
            Toast.makeText(ctx, "Saved \"" + name + "\"", Toast.LENGTH_SHORT).show();
        });

        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.3f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        BlurHelper.blurBehind(requireActivity().findViewById(R.id.main), d, source);
        d.show();
    }

    private static String formatPresetDuration(long sec) {
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        if (h > 0 && m > 0) return h + "h " + m + "m";
        if (h > 0) return h + "h";
        if (m > 0 && s > 0) return m + "m " + s + "s";
        if (m > 0) return m + "m";
        return s + "s";
    }

    // slides "Start Focus" up when an app is chosen, and down when none is left
    private void showStart(boolean show) {
        if (startBar == null || startShown == show) return;
        startShown = show;
        float rise = 28 * getResources().getDisplayMetrics().density;
        startBar.animate().cancel();

        if (show) {
            startBar.setVisibility(View.VISIBLE);
            if (Motion.on(requireContext())) {
                startBar.setAlpha(0f);
                startBar.setTranslationY(rise);
                startBar.animate().alpha(1f).translationY(0f)
                        .setDuration(Motion.ms(requireContext(), 320))
                        .setInterpolator(Motion.DECEL).start();
            } else {
                startBar.setAlpha(1f);
                startBar.setTranslationY(0f);
            }
        } else if (Motion.on(requireContext())) {
            startBar.animate().alpha(0f).translationY(rise)
                    .setDuration(Motion.ms(requireContext(), 220))
                    .setInterpolator(Motion.ACCEL)
                    .withEndAction(() -> startBar.setVisibility(View.GONE)).start();
        } else {
            startBar.setVisibility(View.GONE);
        }
    }

    private void start() {
        Context ctx = requireContext();

        long total = num(hh) * 3600L + num(mm) * 60L + num(ss);
        if (total <= 0) {
            Toast.makeText(ctx, "Set a timer first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (total > FocusStore.MAX_HOURS * 3600L) {
            Toast.makeText(ctx, "Maximum is " + FocusStore.MAX_HOURS + " hours",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // 1 to 5 emergency apps
        if (picked.size() < MIN_APPS) {
            Toast.makeText(ctx, "Pick at least 1 emergency app (up to "
                    + FocusStore.APP_COUNT + ")", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!PermissionUtils.hasUsageAccess(ctx) || !PermissionUtils.hasOverlayAccess(ctx)) {
            Toast.makeText(ctx, "Turn on Usage access and Display over other apps on Home first",
                    Toast.LENGTH_LONG).show();
            return;
        }

        FocusStore.start(ctx, total * 1000L, new ArrayList<>(picked));
        ContextCompat.startForegroundService(ctx, new Intent(ctx, BlockService.class));

        Intent i = new Intent(ctx, FocusActivity.class);
        i.putExtra("intro", true);   // plays the Focus intro first
        startActivity(i);

        ((MainActivity) requireActivity()).closeEditor();
    }
}