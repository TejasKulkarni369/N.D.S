package com.example.nds;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Locale;

public class HomeFragment extends Fragment {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile long lastTotalAll = 0L;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            loadData();
            long delay = lastTotalAll >= 3600_000L
                    ? 5000L   // hours+min display: no need to poll every second
                    : (1000L - (System.currentTimeMillis() % 1000L) + 5L);
            handler.postDelayed(this, delay);
        }
    };

    private View permCard, dataGroup;
    private TextView permTitle, permDesc, grantBtn;
    private RecyclerView list;
    private AppUsageAdapter adapter;
    private GlowRingView ring;
    private TextView totalTime, totalLimit;
    private View barP, barD, barO;
    private TextView prodTime, prodPct, distTime, distPct, othTime, othPct, reelCount, reelSub;
    private UsageRepository.Snapshot lastSnap;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_home, container, false);
        permCard = v.findViewById(R.id.permCard);
        permTitle = v.findViewById(R.id.permTitle);
        permDesc = v.findViewById(R.id.permDesc);
        grantBtn = v.findViewById(R.id.grantBtn);
        dataGroup = v.findViewById(R.id.dataGroup);
        list = v.findViewById(R.id.appList);
        ring = v.findViewById(R.id.ring);
        totalTime = v.findViewById(R.id.totalTime);
        totalLimit = v.findViewById(R.id.totalLimit);
        barP = v.findViewById(R.id.barP);
        barD = v.findViewById(R.id.barD);
        barO = v.findViewById(R.id.barO);
        prodTime = v.findViewById(R.id.prodTime);
        prodPct = v.findViewById(R.id.prodPct);
        distTime = v.findViewById(R.id.distTime);
        distPct = v.findViewById(R.id.distPct);
        othTime = v.findViewById(R.id.othTime);
        othPct = v.findViewById(R.id.othPct);
        reelCount = v.findViewById(R.id.reelCount);
        reelSub = v.findViewById(R.id.reelSub);

        adapter = new AppUsageAdapter((u, rowView) -> AppDetailDialog.show(
                requireContext(), u, UsageRepository.opensFor(lastSnap, u.pkg), rowView));
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        // tapping Today's balance lists every app used today
        v.findViewById(R.id.balanceCard).setOnClickListener(
                b -> ((MainActivity) requireActivity()).openUsedToday());
        // tapping Emergency exits opens its history & disable option
        v.findViewById(R.id.exitsCard).setOnClickListener(
                b -> ExitHistoryDialog.show(requireActivity(), b));
        // tapping Reels watched opens per-app breakdown & reset
        v.findViewById(R.id.reelCard).setOnClickListener(
                b -> ReelCounterDialog.show(requireActivity(), b, this::refreshReelCard));
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        Context ctx = requireContext();
        handler.removeCallbacks(tick);
        if (isHidden()) {
            ring.stopPulse();
            return;
        }

        if (!PermissionUtils.hasUsageAccess(ctx)) {
            ring.stopPulse();
            showPerm("Usage access needed",
                    "N.D.S needs it to see how long you use apps. Data stays on your phone.",
                    "Grant access", true,
                    b -> PermissionUtils.openUsageSettings(ctx));
        } else if (!PermissionUtils.hasOverlayAccess(ctx)) {
            ring.stopPulse();
            showPerm("Display over other apps",
                    "N.D.S needs it to show the lock screen on top of apps that reached their limit.",
                    "Grant access", true,
                    b -> PermissionUtils.openOverlaySettings(ctx));
        } else {
            dataGroup.setVisibility(View.VISIBLE);

            // protection steps: shown above the data, they do not hide it
            android.os.PowerManager pm = (android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            boolean batteryIgnored = pm == null || pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
            boolean notifAllowed = android.os.Build.VERSION.SDK_INT < 33
                    || androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled();
            if (!notifAllowed) {
                showPerm("Notifications are off",
                        "Allow notifications so N.D.S can alert you if Accessibility or protection services turn off.",
                        "Allow", false,
                        b -> {
                            try {
                                startActivity(new android.content.Intent(
                                        android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,
                                                ctx.getPackageName()));
                            } catch (Exception ignored) {
                            }
                        });
            } else if (!GuardUtils.isAdminActive(ctx)) {
                showPerm("Protect N.D.S from uninstall",
                        "Make N.D.S a device admin so Android refuses to uninstall it while limits are on.",
                        "Turn on", false,
                        b -> startActivityForResult(GuardUtils.adminIntent(ctx), 1));
            } else if (!batteryIgnored) {
                showPerm("Allow unrestricted battery",
                        "Your phone's battery/security cleaner can stop N.D.S. Set Battery to \"No restrictions\" (and enable Autostart on Xiaomi/HyperOS).",
                        "Open settings", false,
                        b -> {
                            try {
                                startActivity(new android.content.Intent(
                                        android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                            } catch (Exception e) {
                                startActivity(new android.content.Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse("package:" + ctx.getPackageName())));
                            }
                        });
            } else {
                permCard.setVisibility(View.GONE);
            }

            ring.startPulse();
            handler.post(tick);
        }
        refreshReelCard();
    }

    private void refreshReelCard() {
        if (!isAdded() || reelCount == null || reelSub == null) return;
        Context ctx = requireContext();
        int today = ReelStore.todayCount(ctx);
        int week = ReelStore.weekTotal(ctx);
        setTextIfChanged(reelCount, String.valueOf(week));
        setTextIfChanged(reelSub, GuardAccessibilityService.isRunning()
                ? "Today: " + today + "  ·  Tap for 7-day history"
                : "Today: " + today + "  ·  Tap to enable Accessibility");
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!isAdded()) return;
        handler.removeCallbacks(tick);
        if (hidden) {
            if (ring != null) ring.stopPulse();
        } else if (isResumed()) {
            if (ring != null) ring.startPulse();
            // Let the slide animation finish smoothly before refreshing stats
            handler.postDelayed(() -> {
                if (!isAdded() || isHidden()) return;
                refreshReelCard();
                loadData();
                long delay = lastTotalAll >= 3600_000L
                        ? 5000L
                        : (1000L - (System.currentTimeMillis() % 1000L) + 5L);
                handler.postDelayed(tick, delay);
            }, 340L);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        if (isHidden()) {
            ring.stopPulse();
            return;
        }
        ring.stopPulse();
    }

    private void showPerm(String title, String desc, String button,
                          boolean hideData, View.OnClickListener onGrant) {
        permTitle.setText(title);
        permDesc.setText(desc);
        grantBtn.setText(button);
        grantBtn.setOnClickListener(onGrant);
        permCard.setVisibility(View.VISIBLE);
        if (hideData) dataGroup.setVisibility(View.GONE);
    }

    private boolean loading = false;

    private void loadData() {
        if (loading || !isAdded()) return;
        loading = true;
        final Context app = requireContext().getApplicationContext();

        Io.run(() -> {
            UsageRepository.Snapshot s = UsageRepository.snapshot(app);
            List<AppUsage> usage = UsageRepository.usageList(app, s);
            long[] cat = UsageRepository.categoryMillis(app, s);

            long leftMs = 0, limitMs = 0;
            for (AppUsage u : usage) {
                long lim = u.limitMin * 60000L;
                limitMs += lim;
                leftMs += Math.max(0, lim - u.usedMs);
            }
            long totalAll = 0;
            for (long v : s.millis.values()) totalAll += v;

            final long fLeftMs = leftMs, fLimitMs = limitMs, fTotalAll = totalAll;
            lastTotalAll = fTotalAll;
            final long fTotal = cat[0] + cat[1] + cat[2];

            Io.ui(getActivity(), () -> {
                loading = false;
                if (!isAdded()) return;
                lastSnap = s;

                String timeText = formatLeft(fTotalAll);
                if (!timeText.equals(totalTime.getText().toString())) {
                    totalTime.setText(timeText);
                }
                if (!"Total screen time".contentEquals(totalLimit.getText())) {
                    totalLimit.setText("Total screen time");
                }

                ring.setProgress(fLimitMs == 0 ? 0f : fLeftMs / (float) fLimitMs);
                adapter.setItems(usage);

                setWeight(barP, cat[1]);
                setWeight(barD, cat[2]);
                setWeight(barO, fTotal == 0 ? 1 : cat[0]);

                setTextIfChanged(prodTime, minutes(cat[1]));
                setTextIfChanged(distTime, minutes(cat[2]));
                setTextIfChanged(othTime, minutes(cat[0]));
                setTextIfChanged(prodPct, percent(cat[1], fTotal));
                setTextIfChanged(distPct, percent(cat[2], fTotal));
                setTextIfChanged(othPct, percent(cat[0], fTotal));
            });
        });
    }

    private static void setTextIfChanged(TextView tv, String text) {
        if (!text.contentEquals(tv.getText())) tv.setText(text);
    }

    private String formatLeft(long ms) {
        long sec = ms / 1000;
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%dh %02dm", h, m);
        return String.format(Locale.US, "%dm %02ds", m, s);
    }

    private void setWeight(View v, float w) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        if (Math.abs(lp.weight - w) < 0.001f) return;   // avoid redundant layout pass every second
        lp.weight = w;
        v.setLayoutParams(lp);
    }

    private String minutes(long ms) {
        return UsageRepository.formatMinutes((int) (ms / 60000));
    }

    private String percent(long part, long total) {
        if (total == 0) return "0%";
        return Math.round(part * 100f / total) + "%";
    }
}