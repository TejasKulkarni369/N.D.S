package com.example.nds;

import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.Date;
import java.util.List;

/** Tasks > Reminders: a quick reminder (once, in a few minutes) and daily reminders (every day). */
public class RemindersFragment extends Fragment {

    private static final int[] PRESETS = {5, 10, 15, 30, 60};

    private int quickMin = 10;
    private TextView quickValue;
    private EditText quickText;
    private final TextView[] presetChips = new TextView[PRESETS.length];
    private LinearLayout quickList, dailyList;

    // the "in 4 min" lines are refreshed while the page is open
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            refreshQuick();
            handler.postDelayed(this, 20_000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_reminders, container, false);
        Context ctx = requireContext();
        float d = ctx.getResources().getDisplayMetrics().density;

        quickValue = v.findViewById(R.id.remQuickValue);
        quickText = v.findViewById(R.id.remQuickText);
        quickList = v.findViewById(R.id.remQuickList);
        dailyList = v.findViewById(R.id.remDailyList);

        // 5 / 10 / 15 / 30 min / 1 h
        LinearLayout presets = v.findViewById(R.id.remPresets);
        for (int i = 0; i < PRESETS.length; i++) {
            TextView chip = new TextView(ctx);
            chip.setText(ReminderTime.length(PRESETS[i]).replace(" min", "m").replace(" ", ""));
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(13);
            chip.setPadding(0, (int) (10 * d), 0, (int) (10 * d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < PRESETS.length - 1) lp.setMarginEnd((int) (6 * d));
            final int minutes = PRESETS[i];
            chip.setOnClickListener(x -> {
                quickMin = minutes;
                refreshQuickInput();
            });
            presets.addView(chip, lp);
            presetChips[i] = chip;
        }

        // - and +: one minute at a time under 10, then 5, then 15
        v.findViewById(R.id.remQuickMinus).setOnClickListener(x -> {
            quickMin = ReminderTime.step(quickMin, false);
            refreshQuickInput();
        });
        v.findViewById(R.id.remQuickPlus).setOnClickListener(x -> {
            quickMin = ReminderTime.step(quickMin, true);
            refreshQuickInput();
        });
        v.findViewById(R.id.remSetQuick).setOnClickListener(x -> setQuick());

        v.findViewById(R.id.remAddDaily).setOnClickListener(x -> editDaily(null));
        v.findViewById(R.id.remBack).setOnClickListener(
                x -> requireActivity().getSupportFragmentManager().popBackStack());

        refreshQuickInput();
        refreshQuick();
        refreshDaily();
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.postDelayed(refresher, 20_000);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    // ---------------- quick reminder ----------------

    private void refreshQuickInput() {
        float d = getResources().getDisplayMetrics().density;
        quickValue.setText(ReminderTime.length(quickMin));
        for (int i = 0; i < PRESETS.length; i++) {
            Chip.style(presetChips[i], PRESETS[i] == quickMin, d, 14);
        }
    }

    private void setQuick() {
        Context ctx = requireContext();
        long now = System.currentTimeMillis();
        long at = now + quickMin * 60_000L;
        Reminder r = new Reminder(now, Reminder.SHORT, quickText.getText().toString().trim(),
                0, 0, at, true);
        ReminderStore.upsert(ctx, r);
        ReminderScheduler.schedule(ctx, r);

        quickText.setText("");
        InputMethodManager imm =
                (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(quickText.getWindowToken(), 0);
        Toast.makeText(ctx, "I will remind you at "
                + DateFormat.getTimeFormat(ctx).format(new Date(at)), Toast.LENGTH_SHORT).show();
        refreshQuick();
    }

    private void refreshQuick() {
        if (!isAdded()) return;
        Context ctx = requireContext();
        LayoutInflater inf = LayoutInflater.from(ctx);
        quickList.removeAllViews();

        long now = System.currentTimeMillis();
        for (Reminder r : ReminderStore.ofType(ctx, Reminder.SHORT)) {
            View row = inf.inflate(R.layout.item_reminder, quickList, false);
            ((TextView) row.findViewById(R.id.remTitle))
                    .setText(r.text.isEmpty() ? "Reminder" : r.text);
            ((TextView) row.findViewById(R.id.remSub)).setText("In "
                    + ReminderTime.until(r.at, now) + "  ·  "
                    + DateFormat.getTimeFormat(ctx).format(new Date(r.at)));
            row.findViewById(R.id.remToggle).setVisibility(View.GONE);
            row.findViewById(R.id.remDelete).setOnClickListener(x -> {
                ReminderScheduler.cancel(ctx, r.id);
                ReminderStore.delete(ctx, r.id);
                refreshQuick();
            });
            quickList.addView(row);
        }
    }

    // ---------------- daily reminders ----------------

    private void refreshDaily() {
        Context ctx = requireContext();
        float d = ctx.getResources().getDisplayMetrics().density;
        LayoutInflater inf = LayoutInflater.from(ctx);
        dailyList.removeAllViews();

        List<Reminder> list = ReminderStore.ofType(ctx, Reminder.DAILY);
        for (Reminder r : list) {
            View row = inf.inflate(R.layout.item_reminder, dailyList, false);
            ((TextView) row.findViewById(R.id.remTitle))
                    .setText(r.text.isEmpty() ? "Daily reminder" : r.text);
            ((TextView) row.findViewById(R.id.remSub)).setText("Every day  ·  "
                    + StudyScheduler.timeText(r.hour * 60 + r.minute));

            // On / Off: the reminder stays, it just does not ring
            IosSwitchView toggle = row.findViewById(R.id.remToggle);
            toggle.setCheckedSilent(r.enabled, false);
            final Reminder[] cur = {r};
            toggle.setOnCheckedChangeListener((view, isChecked) -> {
                Reminder changed = cur[0].withEnabled(isChecked);
                cur[0] = changed;
                ReminderStore.upsert(ctx, changed);
                ReminderScheduler.schedule(ctx, changed);   // Off cancels the alarm
            });

            row.setOnClickListener(x -> editDaily(cur[0]));
            row.findViewById(R.id.remDelete).setOnClickListener(x -> {
                ReminderScheduler.cancel(ctx, r.id);
                ReminderStore.delete(ctx, r.id);
                refreshDaily();
            });
            dailyList.addView(row);
        }
    }

    // add (existing == null) or change a daily reminder
    private void editDaily(@Nullable Reminder existing) {
        Context ctx = requireContext();
        CardDialog dlg = new CardDialog(ctx, R.style.NdsDialog);
        dlg.setContentView(R.layout.dialog_daily_reminder);

        EditText title = dlg.findViewById(R.id.dailyTitle);
        TextView timeBtn = dlg.findViewById(R.id.dailyTime);
        final int[] hm = existing != null
                ? new int[]{existing.hour, existing.minute} : new int[]{8, 0};

        title.setText(existing != null ? existing.text : "");
        timeBtn.setText(StudyScheduler.timeText(hm[0] * 60 + hm[1]));
        timeBtn.setOnClickListener(x -> new TimePickerDialog(ctx, (view, h, m) -> {
            hm[0] = h;
            hm[1] = m;
            timeBtn.setText(StudyScheduler.timeText(h * 60 + m));
        }, hm[0], hm[1], DateFormat.is24HourFormat(ctx)).show());

        dlg.findViewById(R.id.dailyCancel).setOnClickListener(x -> dlg.dismiss());
        dlg.findViewById(R.id.dailySave).setOnClickListener(x -> {
            String text = title.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(ctx, "Write what to remind you", Toast.LENGTH_SHORT).show();
                return;
            }
            long id = existing != null ? existing.id : System.currentTimeMillis();
            boolean on = existing == null || existing.enabled;
            Reminder r = new Reminder(id, Reminder.DAILY, text, hm[0], hm[1], 0, on);
            ReminderStore.upsert(ctx, r);
            ReminderScheduler.schedule(ctx, r);
            dlg.dismiss();
            refreshDaily();
        });

        Window w = dlg.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.4f);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        BlurHelper.blurBehind(requireActivity().findViewById(R.id.main), dlg,
                getView() == null ? null : getView().findViewById(R.id.remAddDaily));
        dlg.show();
    }
}
