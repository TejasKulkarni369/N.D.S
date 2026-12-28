package com.example.nds;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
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

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class TasksFragment extends Fragment {

    private RecyclerView list;
    private LinearLayout remList;
    private View empty, remEmpty, tasksScroll, addMenu, addScrim, optAddTask, optAddReminder;
    private com.google.android.material.button.MaterialButton addBtn;
    private TaskAdapter adapter;
    private boolean menuOpen = false;
    private ValueAnimator blurAnim;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            refreshReminders();
            handler.postDelayed(this, 20_000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_tasks, container, false);
        list = v.findViewById(R.id.taskList);
        empty = v.findViewById(R.id.taskEmpty);
        remList = v.findViewById(R.id.remList);
        remEmpty = v.findViewById(R.id.remEmpty);

        adapter = new TaskAdapter(new TaskAdapter.Listener() {
            @Override
            public void onOpen(Task t) {
                ((MainActivity) requireActivity()).openTaskEditor(t.id);
            }

            @Override
            public void onToggle(Task t) {
                Context ctx = requireContext();
                TaskStore.setDone(ctx, t.id, !t.done);
                if (t.done) {
// undo "done": set the reminder again
                    TaskScheduler.schedule(ctx, t);
                } else {
                    TaskScheduler.cancel(ctx, t);
                }
                refresh();
            }

            @Override
            public void onDelete(Task t) {
                Context ctx = requireContext();
                TaskScheduler.cancel(ctx, t);
                TaskStore.delete(ctx, t.id);
                refresh();
            }

            @Override
            public void onCheck(Task t, int index, boolean checked) {
                Context ctx = requireContext();

                List<Task.Check> checks = new ArrayList<>();
                boolean allDone = true;
                for (int i = 0; i < t.checks.size(); i++) {
                    Task.Check c = t.checks.get(i);
                    boolean d = (i == index) ? checked : c.done;
                    checks.add(new Task.Check(c.text, d));
                    if (!d) allDone = false;
                }

// all checkpoints ticked = the task is done
                Task updated = new Task(t.id, t.title, t.description, t.timeMs, allDone, checks);
                TaskStore.upsert(ctx, updated);
                TaskScheduler.cancel(ctx, updated);
                if (!allDone) TaskScheduler.schedule(ctx, updated);

                list.post(() -> {
                    if (isAdded()) refresh();
                });
            }
        });

        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        // single Add button: toggles two hovering options ("Add a task" / "Add reminder")
        tasksScroll = v.findViewById(R.id.tasksScroll);
        addBtn = v.findViewById(R.id.addTaskBtn);
        addMenu = v.findViewById(R.id.addMenu);
        addScrim = v.findViewById(R.id.addScrim);
        optAddTask = v.findViewById(R.id.optAddTask);
        optAddReminder = v.findViewById(R.id.optAddReminder);

        addBtn.setOnClickListener(b -> setMenuOpen(!menuOpen, true));
        addScrim.setOnClickListener(b -> setMenuOpen(false, true));
        optAddTask.setOnClickListener(b -> {
            setMenuOpen(false, false);
            ((MainActivity) requireActivity()).openTaskEditor(0);
        });
        optAddReminder.setOnClickListener(b -> {
            setMenuOpen(false, false);
            ((MainActivity) requireActivity()).openReminders();
        });
        return v;
    }

    private void setMenuOpen(boolean open, boolean animate) {
        if (addMenu == null || addScrim == null || addBtn == null) return;
        menuOpen = open;
        addBtn.setText(open ? "Close" : "Add");
        addMenu.animate().cancel();
        if (optAddTask != null) optAddTask.animate().cancel();
        if (optAddReminder != null) optAddReminder.animate().cancel();

        Context ctx = getContext();
        boolean doAnim = animate && ctx != null && Motion.on(ctx);

        // white frosted blur behind the Add options (coordinated with MainActivity.frostVeil)
        setBackgroundBlur(open, doAnim);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).setChromeBlurred(open, doAnim);
        }
        addScrim.setBackgroundColor(0x00000000);

        if (open) {
            addScrim.setVisibility(View.VISIBLE);
            addMenu.setVisibility(View.VISIBLE);
            if (doAnim) {
                View[] opts = {optAddReminder, optAddTask};   // bottom option expands first from Add button
                addBtn.post(() -> {
                    int[] btnLoc = new int[2];
                    addBtn.getLocationOnScreen(btnLoc);
                    float btnCy = btnLoc[1] + addBtn.getHeight() * 0.5f;
                    for (int i = 0; i < opts.length; i++) {
                        View o = opts[i];
                        if (o == null) continue;
                        int[] oLoc = new int[2];
                        o.getLocationOnScreen(oLoc);
                        float dy = btnCy - (oLoc[1] + o.getHeight() * 0.5f);
                        o.setAlpha(0f);
                        o.setScaleX(0.45f);
                        o.setScaleY(0.45f);
                        o.setTranslationY(dy > 0 ? dy : 28f * getResources().getDisplayMetrics().density);
                        o.animate()
                                .alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                                .setStartDelay(i * 55L)
                                .setDuration(Motion.ms(ctx, 480))
                                .setInterpolator(Motion.IOS_OPEN)
                                .start();
                    }
                });
            } else {
                for (View o : new View[]{optAddReminder, optAddTask}) {
                    if (o == null) continue;
                    o.setAlpha(1f);
                    o.setScaleX(1f);
                    o.setScaleY(1f);
                    o.setTranslationY(0f);
                }
            }
        } else {
            if (doAnim) {
                int[] btnLoc = new int[2];
                addBtn.getLocationOnScreen(btnLoc);
                float btnCy = btnLoc[1] + addBtn.getHeight() * 0.5f;
                View[] opts = {optAddTask, optAddReminder};
                for (int i = 0; i < opts.length; i++) {
                    View o = opts[i];
                    if (o == null) continue;
                    int[] oLoc = new int[2];
                    o.getLocationOnScreen(oLoc);
                    float dy = btnCy - (oLoc[1] + o.getHeight() * 0.5f);
                    long closeDur = Motion.ms(ctx, 440);
                    long delay = i * 45L;
                    o.animate()
                            .scaleX(0.10f).scaleY(0.10f)
                            .translationY(dy > 0 ? dy : 36f * getResources().getDisplayMetrics().density)
                            .setStartDelay(delay)
                            .setDuration(closeDur)
                            .setInterpolator(new android.view.animation.PathInterpolator(0.42f, 0.0f, 0.72f, 0.45f))
                            .withEndAction(i == opts.length - 1 ? () -> {
                                if (!menuOpen) {
                                    addScrim.setVisibility(View.GONE);
                                    addMenu.setVisibility(View.GONE);
                                }
                            } : null)
                            .start();
                    ValueAnimator fade = ValueAnimator.ofFloat(o.getAlpha(), 0f);
                    fade.setStartDelay(delay + (long) (closeDur * 0.60f));
                    fade.setDuration((long) (closeDur * 0.40f));
                    fade.addUpdateListener(a -> o.setAlpha((float) a.getAnimatedValue()));
                    fade.start();
                }
            } else {
                addScrim.setVisibility(View.GONE);
                addMenu.setVisibility(View.GONE);
            }
        }
    }

    private void setBackgroundBlur(boolean on, boolean animate) {
        if (blurAnim != null) {
            blurAnim.cancel();
            blurAnim = null;
        }
        if (tasksScroll == null) return;
        if (Build.VERSION.SDK_INT < 31) {
            tasksScroll.setAlpha(on ? 0.35f : 1f);
            return;
        }
        boolean canBlur = getContext() != null && Perf.blur(getContext());
        if (!canBlur) {
            tasksScroll.setRenderEffect(null);
            tasksScroll.setAlpha(on ? 0.35f : 1f);
            return;
        }
        tasksScroll.setAlpha(1f);
        if (!animate) {
            tasksScroll.setRenderEffect(on ? MainActivity.whiteBlurEffect(24f) : null);
            return;
        }
        float from = on ? 0f : 24f;
        float to = on ? 24f : 0f;
        blurAnim = ValueAnimator.ofFloat(from, to);
        blurAnim.setDuration(Motion.ms(getContext(), on ? 280 : 200));
        blurAnim.setInterpolator(on ? Motion.IOS_OPEN : Motion.IOS_CLOSE);
        blurAnim.addUpdateListener(a -> {
            float r = (float) a.getAnimatedValue();
            if (tasksScroll == null) return;
            tasksScroll.setRenderEffect(r > 0.5f ? MainActivity.whiteBlurEffect(r) : null);
        });
        blurAnim.start();
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
        if (menuOpen) setMenuOpen(false, false);
    }

    @Override
    public void onDestroyView() {
        if (blurAnim != null) {
            blurAnim.cancel();
            blurAnim = null;
        }
        if (tasksScroll != null && Build.VERSION.SDK_INT >= 31) {
            tasksScroll.setRenderEffect(null);
        }
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).setChromeBlurred(false, false);
        }
        super.onDestroyView();
    }


    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            refresh();
            handler.postDelayed(refresher, 20_000);
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        handler.removeCallbacks(refresher);
        if (hidden) {
            if (menuOpen) setMenuOpen(false, false);
        } else if (isResumed()) {
            refresh();
            handler.postDelayed(refresher, 20_000);
        }
    }

    private void refresh() {
        refreshReminders();
        List<Task> tasks = TaskStore.load(requireContext());
        adapter.setItems(tasks);
        empty.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void refreshReminders() {
        if (!isAdded() || remList == null) return;
        Context ctx = requireContext();
        LayoutInflater inf = LayoutInflater.from(ctx);
        remList.removeAllViews();

        List<Reminder> reminders = ReminderStore.all(ctx);
        remEmpty.setVisibility(reminders.isEmpty() ? View.VISIBLE : View.GONE);
        long now = System.currentTimeMillis();

        for (Reminder r : reminders) {
            View row = inf.inflate(R.layout.item_reminder, remList, false);
            TextView title = row.findViewById(R.id.remTitle);
            TextView sub = row.findViewById(R.id.remSub);
            IosSwitchView toggle = row.findViewById(R.id.remToggle);

            if (r.type == Reminder.SHORT) {
                title.setText(r.text.isEmpty() ? "Reminder" : r.text);
                sub.setText("In " + ReminderTime.until(r.at, now) + "  ·  "
                        + DateFormat.getTimeFormat(ctx).format(new Date(r.at)));
                toggle.setVisibility(View.GONE);
            } else {
                title.setText(r.text.isEmpty() ? "Daily reminder" : r.text);
                sub.setText("Every day  ·  "
                        + StudyScheduler.timeText(r.hour * 60 + r.minute));
                toggle.setVisibility(View.VISIBLE);
                toggle.setCheckedSilent(r.enabled, false);
                final Reminder[] cur = {r};
                toggle.setOnCheckedChangeListener((view, isChecked) -> {
                    Reminder changed = cur[0].withEnabled(isChecked);
                    cur[0] = changed;
                    ReminderStore.upsert(ctx, changed);
                    ReminderScheduler.schedule(ctx, changed);
                });
            }

            row.setOnClickListener(x -> ((MainActivity) requireActivity()).openReminders());
            row.findViewById(R.id.remDelete).setOnClickListener(x -> {
                ReminderScheduler.cancel(ctx, r.id);
                ReminderStore.delete(ctx, r.id);
                refreshReminders();
            });
            remList.addView(row);
        }
    }
}