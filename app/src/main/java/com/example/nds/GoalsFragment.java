package com.example.nds;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Settings > Goals: a screen time goal for every weekday, and an opens goal for any app. */
public class GoalsFragment extends Fragment {

    private static final String[] DAYS_LONG = {"Monday", "Tuesday", "Wednesday", "Thursday",
            "Friday", "Saturday", "Sunday"};
    private static final String[] DAYS_SHORT = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
    private static final String[] LETTERS = {"M", "T", "W", "T", "F", "S", "S"};

    private int day;                                   // the weekday being edited (0 = Monday)
    private final TextView[] chips = new TextView[7];
    private TextView goalValue, goalDayName, goalWeek, goalModeHome, goalModeCustom, goalHomeValue, goalHomeNote;
    private View goalCustomDaysWrap, goalCustomWrap;
    private LinearLayout appsBox;

    private final List<String> pkgs = new ArrayList<>();   // the apps in the "opens" list
    private UsageRepository.Snapshot snap;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_goals, container, false);
        Context ctx = requireContext();
        float d = ctx.getResources().getDisplayMetrics().density;

        goalValue = v.findViewById(R.id.goalValue);
        goalDayName = v.findViewById(R.id.goalDayName);
        goalWeek = v.findViewById(R.id.goalWeek);
        goalModeHome = v.findViewById(R.id.goalModeHome);
        goalModeCustom = v.findViewById(R.id.goalModeCustom);
        goalHomeValue = v.findViewById(R.id.goalHomeValue);
        goalHomeNote = v.findViewById(R.id.goalHomeNote);
        goalCustomDaysWrap = v.findViewById(R.id.goalCustomDaysWrap);
        goalCustomWrap = v.findViewById(R.id.goalCustomWrap);
        appsBox = v.findViewById(R.id.goalApps);
        LinearLayout daysBox = v.findViewById(R.id.goalDays);

        goalModeHome.setOnClickListener(x -> {
            GoalStore.setUseHomeLimit(requireContext(), true);
            refreshScreen();
        });
        goalModeCustom.setOnClickListener(x -> {
            GoalStore.setUseHomeLimit(requireContext(), false);
            refreshScreen();
        });

        day = StudyScheduler.todayIndex();

        // the seven day buttons
        for (int i = 0; i < 7; i++) {
            TextView t = new TextView(ctx);
            t.setText(LETTERS[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(14);
            t.setPadding(0, (int) (11 * d), 0, (int) (11 * d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 6) lp.setMarginEnd((int) (6 * d));
            final int dayIndex = i;
            t.setOnClickListener(x -> {
                day = dayIndex;
                refreshScreen();
            });
            daysBox.addView(t, lp);
            chips[i] = t;
        }

        // - and + : tap 15 minutes, hold 1 hour
        v.findViewById(R.id.goalMinus).setOnClickListener(x -> adjustScreen(-15));
        v.findViewById(R.id.goalMinus).setOnLongClickListener(x -> {
            adjustScreen(-60);
            return true;
        });
        v.findViewById(R.id.goalPlus).setOnClickListener(x -> adjustScreen(15));
        v.findViewById(R.id.goalPlus).setOnLongClickListener(x -> {
            adjustScreen(60);
            return true;
        });
        v.findViewById(R.id.goalAll).setOnClickListener(x -> {
            GoalStore.setScreenAll(requireContext(), GoalStore.screenMin(requireContext(), day));
            refreshScreen();
            android.widget.Toast.makeText(requireContext(),
                    "Same goal for every day", android.widget.Toast.LENGTH_SHORT).show();
        });

        v.findViewById(R.id.goalAdd).setOnClickListener(x -> pickApp());
        v.findViewById(R.id.goalsBack).setOnClickListener(
                x -> requireActivity().getSupportFragmentManager().popBackStack());

        refreshScreen();
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshScreen();
        loadApps();
    }

    // ---------------- screen time goal ----------------

    private void adjustScreen(int delta) {
        Context ctx = requireContext();
        int cur = GoalStore.screenMin(ctx, day);
        int next = (cur == 0 && delta > 0) ? 120 : cur + delta;   // the first + starts at 2 hours
        GoalStore.setScreenMin(ctx, day, next);
        refreshScreen();
    }

    private void refreshScreen() {
        Context ctx = requireContext();
        float d = ctx.getResources().getDisplayMetrics().density;

        boolean useHome = GoalStore.useHomeLimit(ctx);
        Chip.style(goalModeHome, useHome, d, 12);
        Chip.style(goalModeCustom, !useHome, d, 12);

        if (useHome) {
            goalCustomDaysWrap.setVisibility(View.GONE);
            goalCustomWrap.setVisibility(View.GONE);
            goalHomeValue.setVisibility(View.VISIBLE);
            goalHomeNote.setVisibility(View.VISIBLE);
            int m = UsageRepository.homeLimitTotalMin(ctx);
            goalDayName.setText("Using Home screen time limit");
            goalHomeValue.setText(m == 0 ? "No limits set" : UsageRepository.formatMinutes(m));
            return;
        }

        goalCustomDaysWrap.setVisibility(View.VISIBLE);
        goalCustomWrap.setVisibility(View.VISIBLE);
        goalHomeValue.setVisibility(View.GONE);
        goalHomeNote.setVisibility(View.GONE);

        for (int i = 0; i < 7; i++) Chip.style(chips[i], i == day, d, 12);

        int m = GoalStore.screenMin(ctx, day);
        goalDayName.setText("Goal for " + DAYS_LONG[day]
                + (day == StudyScheduler.todayIndex() ? " (today)" : ""));
        goalValue.setText(m == 0 ? "No goal" : UsageRepository.formatMinutes(m));

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            int g = GoalStore.screenMin(ctx, i);
            if (i > 0) sb.append(i == 4 ? "\n" : "   ·   ");
            sb.append(DAYS_SHORT[i]).append(' ')
                    .append(g == 0 ? "–" : UsageRepository.formatMinutes(g).replace(" ", ""));
        }
        goalWeek.setText(sb.toString());
    }

    // ---------------- opens goals ----------------

    private void loadApps() {
        Context app = requireContext().getApplicationContext();
        Io.run(() -> {
            UsageRepository.Snapshot s = UsageRepository.snapshot(app);
            Set<String> all = new HashSet<>(CategoryStore.distractingPackages(app));
            all.addAll(GoalStore.goalApps(app));

            List<String> list = new ArrayList<>();
            for (String pkg : all) {
                if (app.getPackageManager().getLaunchIntentForPackage(pkg) != null) list.add(pkg);
            }
            Collections.sort(list, (a, b) -> UsageRepository.labelFor(app, a)
                    .compareToIgnoreCase(UsageRepository.labelFor(app, b)));

            Io.ui(getActivity(), () -> {
                if (!isAdded()) return;
                snap = s;
                pkgs.clear();
                pkgs.addAll(list);
                refreshApps();
            });
        });
    }

    private void refreshApps() {
        if (!isAdded() || getContext() == null) return;
        Context ctx = requireContext();
        LayoutInflater inf = LayoutInflater.from(ctx);
        appsBox.removeAllViews();

        for (String pkg : pkgs) {
            View row = inf.inflate(R.layout.item_goal_app, appsBox, false);
            bindAppRow(row, pkg);
            appsBox.addView(row);
        }
    }

    private void bindAppRow(View row, String pkg) {
        if (!isAdded() || getContext() == null) return;
        Context ctx = requireContext();
        float d = ctx.getResources().getDisplayMetrics().density;

        ImageView icon = row.findViewById(R.id.goalIcon);
        TextView name = row.findViewById(R.id.goalName);
        TextView hint = row.findViewById(R.id.goalHint);
        TextView value = row.findViewById(R.id.goalValue);
        TextView chipOpens = row.findViewById(R.id.goalTypeOpens);
        TextView chipTime = row.findViewById(R.id.goalTypeTime);
        TextView chipLock = row.findViewById(R.id.goalLockChip);
        View removeBtn = row.findViewById(R.id.goalRemove);

        AppIcons.bind(icon, pkg);
        name.setText(UsageRepository.labelFor(ctx, pkg));

        int type = GoalStore.appType(ctx, pkg);
        boolean byTime = type == GoalStore.TYPE_TIME;

        // today's numbers
        int opens = snap == null ? 0 : UsageRepository.opensFor(snap, pkg);
        Long ms = snap == null ? null : snap.millis.get(pkg);
        int usedMin = ms == null ? 0 : (int) (ms / 60000);

        int goal = byTime ? GoalStore.appTimeMin(ctx, pkg) : GoalStore.opens(ctx, pkg);
        boolean reached = byTime ? (goal > 0 && usedMin >= goal) : (goal > 0 && opens >= goal);

        hint.setText(reached
                ? (byTime ? "Goal reached · " + UsageRepository.formatMinutes(usedMin) + " today"
                        : "Goal reached · Opened " + opens + (opens == 1 ? " time" : " times") + " today")
                : (byTime ? "Used " + UsageRepository.formatMinutes(usedMin) + " today"
                        : "Opened " + opens + (opens == 1 ? " time" : " times") + " today"));
        value.setText(goal == 0 ? "Off"
                : (byTime ? UsageRepository.formatMinutes(goal) : String.valueOf(goal)));
        value.setTextColor(reached ? 0xFFFF4D2E : 0xFFFF7A1A);

        Chip.style(chipOpens, !byTime, d, 14);
        Chip.style(chipTime, byTime, d, 14);
        chipOpens.setAlpha(reached && byTime ? 0.35f : 1f);
        chipTime.setAlpha(reached && !byTime ? 0.35f : 1f);

        // Lock: when the goal is reached the app is blocked until tomorrow
        if (!GoalStore.canLock(ctx, pkg)) {
            chipLock.setVisibility(View.GONE);   // Phone, Contacts, home screen: a warning only
        } else {
            chipLock.setVisibility(View.VISIBLE);
            boolean lockOn = GoalStore.lock(ctx, pkg);
            chipLock.setText(lockOn ? "Lock: On" : "Lock: Off");
            Chip.style(chipLock, lockOn, d, 14);
            chipLock.setAlpha(reached ? 0.45f : 1f);
            chipLock.setOnClickListener(x -> {
                if (reached) {
                    android.widget.Toast.makeText(ctx,
                            "Goal completed today · locked until tomorrow",
                            android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                GoalStore.setLock(ctx, pkg, !GoalStore.lock(ctx, pkg));
                bindAppRow(row, pkg);
            });
        }

        chipOpens.setOnClickListener(x -> {
            if (reached) {
                if (byTime) {
                    android.widget.Toast.makeText(ctx,
                            "Screen time goal completed · cannot switch until tomorrow",
                            android.widget.Toast.LENGTH_SHORT).show();
                }
                return;
            }
            GoalStore.setAppType(ctx, pkg, GoalStore.TYPE_OPENS);
            if (GoalStore.opens(ctx, pkg) == 0) GoalStore.setOpens(ctx, pkg, 5);
            bindAppRow(row, pkg);
        });
        chipTime.setOnClickListener(x -> {
            if (reached) {
                if (!byTime) {
                    android.widget.Toast.makeText(ctx,
                            "Opens goal completed · cannot switch until tomorrow",
                            android.widget.Toast.LENGTH_SHORT).show();
                }
                return;
            }
            GoalStore.setAppType(ctx, pkg, GoalStore.TYPE_TIME);
            if (GoalStore.appTimeMin(ctx, pkg) == 0) GoalStore.setAppTimeMin(ctx, pkg, 30);
            bindAppRow(row, pkg);
        });

        // - and +: opens go by 1 (hold 5), screen time by 5 minutes (hold 30)
        int step = byTime ? 5 : 1;
        int big = byTime ? 30 : 5;
        View minusBtn = row.findViewById(R.id.goalMinus);
        View plusBtn = row.findViewById(R.id.goalPlus);
        minusBtn.setAlpha(reached ? 0.4f : 1f);
        plusBtn.setAlpha(reached ? 0.4f : 1f);
        minusBtn.setOnClickListener(x -> {
            if (reached) {
                android.widget.Toast.makeText(ctx,
                        "Goal completed today · cannot change until tomorrow",
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            adjustApp(row, pkg, -step);
        });
        minusBtn.setOnLongClickListener(x -> {
            if (reached) return true;
            adjustApp(row, pkg, -big);
            return true;
        });
        plusBtn.setOnClickListener(x -> {
            if (reached) {
                android.widget.Toast.makeText(ctx,
                        "Goal completed today · cannot change until tomorrow",
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            adjustApp(row, pkg, step);
        });
        plusBtn.setOnLongClickListener(x -> {
            if (reached) return true;
            adjustApp(row, pkg, big);
            return true;
        });

        if (removeBtn != null) {
            boolean distracting = CategoryStore.get(ctx, pkg) == CategoryStore.DISTRACTING;
            removeBtn.setVisibility(distracting || reached ? View.GONE : View.VISIBLE);
            removeBtn.setOnClickListener(x -> {
                GoalStore.removeApp(ctx, pkg);
                pkgs.remove(pkg);
                appsBox.removeView(row);
            });
        }
    }

    private void adjustApp(View row, String pkg, int delta) {
        if (!isAdded() || getContext() == null) return;
        Context ctx = requireContext();
        if (GoalStore.appType(ctx, pkg) == GoalStore.TYPE_TIME) {
            int cur = GoalStore.appTimeMin(ctx, pkg);
            GoalStore.setAppTimeMin(ctx, pkg, (cur == 0 && delta > 0) ? 30 : cur + delta);
        } else {
            int cur = GoalStore.opens(ctx, pkg);
            GoalStore.setOpens(ctx, pkg, (cur == 0 && delta > 0) ? 5 : cur + delta);
        }
        bindAppRow(row, pkg);
    }

    // "+ Add another app": a list of every app
    private void pickApp() {
        Context ctx = requireContext();
        CardDialog dlg = new CardDialog(ctx, R.style.NdsDialog);
        dlg.setContentView(R.layout.dialog_pick_app);
        dlg.findViewById(R.id.pickClose).setOnClickListener(v -> dlg.dismiss());
        RecyclerView list = dlg.findViewById(R.id.pickList);
        list.setLayoutManager(new LinearLayoutManager(ctx));

        final String[] query = {""};
        final PickAdapter[] holder = new PickAdapter[1];
        AppSearch.bind(dlg.findViewById(R.id.pickSearch), q -> {
            query[0] = q;
            if (holder[0] != null) holder[0].filter(q);
        });

        Context app = ctx.getApplicationContext();
        Io.run(() -> {
            List<AppList.Item> items = new ArrayList<>();
            for (AppList.Item it : AppList.load(app)) {
                if (!pkgs.contains(it.pkg)) items.add(it);
            }
            Io.ui(getActivity(), () -> {
                if (!isAdded() || !dlg.isShowing()) return;
                PickAdapter pick = new PickAdapter(items, dlg);
                holder[0] = pick;
                list.setAdapter(pick);
                pick.filter(query[0]);   // apply anything typed while the apps loaded
            });
        });

        Window w = dlg.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.4f);
        }
        BlurHelper.blurBehind(requireActivity().findViewById(R.id.main), dlg,
                getView() == null ? null : getView().findViewById(R.id.goalAdd));
        dlg.show();
    }

    private class PickAdapter extends RecyclerView.Adapter<PickAdapter.VH> {
        private final List<AppList.Item> all;
        private List<AppList.Item> items;
        private final Dialog dlg;

        PickAdapter(List<AppList.Item> items, Dialog dlg) {
            this.all = items;
            this.items = items;
            this.dlg = dlg;
        }

        // the search box: only the apps whose name contains the text
        void filter(String query) {
            List<AppList.Item> next = AppSearch.filter(all, query);
            androidx.recyclerview.widget.DiffUtil.DiffResult diff = AppSearch.diff(items, next);
            items = next;
            diff.dispatchUpdatesTo(this);
        }

        class VH extends RecyclerView.ViewHolder {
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
            return new VH(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_setup_app, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AppList.Item it = items.get(position);
            h.name.setText(it.label);
            AppIcons.bind(h.icon, it.pkg);
            h.itemView.setOnClickListener(x -> {
                if (!isAdded()) return;
                GoalStore.setOpens(requireContext(), it.pkg, 5);   // starts at 5 opens a day
                if (!pkgs.contains(it.pkg)) pkgs.add(it.pkg);
                dlg.dismiss();
                refreshApps();
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
