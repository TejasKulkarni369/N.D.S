package com.example.nds;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class TasksFragment extends Fragment {

    private RecyclerView list;
    private View empty, addMenu, addScrim;
    private com.google.android.material.button.MaterialButton addBtn;
    private TaskAdapter adapter;
    private boolean menuOpen = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_tasks, container, false);
        list = v.findViewById(R.id.taskList);
        empty = v.findViewById(R.id.taskEmpty);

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
        addBtn = v.findViewById(R.id.addTaskBtn);
        addMenu = v.findViewById(R.id.addMenu);
        addScrim = v.findViewById(R.id.addScrim);

        addBtn.setOnClickListener(b -> setMenuOpen(!menuOpen, true));
        addScrim.setOnClickListener(b -> setMenuOpen(false, true));
        v.findViewById(R.id.optAddTask).setOnClickListener(b -> {
            setMenuOpen(false, false);
            ((MainActivity) requireActivity()).openTaskEditor(0);
        });
        v.findViewById(R.id.optAddReminder).setOnClickListener(b -> {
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
        addScrim.animate().cancel();

        float rise = 18 * getResources().getDisplayMetrics().density;
        boolean doAnim = animate && getContext() != null && Motion.on(getContext());

        if (open) {
            addScrim.setVisibility(View.VISIBLE);
            addMenu.setVisibility(View.VISIBLE);
            if (doAnim) {
                addScrim.setAlpha(0f);
                addScrim.animate().alpha(1f)
                        .setDuration(Motion.ms(requireContext(), 180)).start();
                addMenu.setAlpha(0f);
                addMenu.setTranslationY(rise);
                addMenu.animate().alpha(1f).translationY(0f)
                        .setDuration(Motion.ms(requireContext(), 240))
                        .setInterpolator(Motion.DECEL).start();
            } else {
                addScrim.setAlpha(1f);
                addMenu.setAlpha(1f);
                addMenu.setTranslationY(0f);
            }
        } else {
            if (doAnim) {
                addScrim.animate().alpha(0f)
                        .setDuration(Motion.ms(requireContext(), 160))
                        .withEndAction(() -> addScrim.setVisibility(View.GONE)).start();
                addMenu.animate().alpha(0f).translationY(rise)
                        .setDuration(Motion.ms(requireContext(), 180))
                        .setInterpolator(Motion.ACCEL)
                        .withEndAction(() -> addMenu.setVisibility(View.GONE)).start();
            } else {
                addScrim.setAlpha(0f);
                addScrim.setVisibility(View.GONE);
                addMenu.setAlpha(0f);
                addMenu.setVisibility(View.GONE);
            }
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (menuOpen) setMenuOpen(false, false);
    }


    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        List<Task> tasks = TaskStore.load(requireContext());
        adapter.setItems(tasks);
        empty.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
    }
}