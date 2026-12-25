package com.example.nds;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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
    private RecyclerView list;
    private FocusPickAdapter pickAdapter;
    private String query = "";          // what is typed in the search box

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
        list = v.findViewById(R.id.focusPickList);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));

        setTime(0, 25, 0);
        updateCounter();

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
                pickAdapter.filter(query);   // the box may have been used while the apps loaded
            });
        });

        // search: only the apps whose name contains the text stay in the list (the chosen ones stay chosen)
        AppSearch.bind(v.findViewById(R.id.focusSearch), q -> {
            query = q;
            if (pickAdapter != null) pickAdapter.filter(q);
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