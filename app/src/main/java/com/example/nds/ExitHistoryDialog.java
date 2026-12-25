package com.example.nds;

import android.app.Activity;
import android.app.Dialog;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Dialog showing the history of used emergency exits and a Disable/Enable toggle. */
public class ExitHistoryDialog {

    public static void show(Activity activity) {
        show(activity, null);
    }

    public static void show(Activity activity, View sourceView) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        CardDialog d = new CardDialog(activity, R.style.NdsDialog);
        d.setContentView(R.layout.dialog_exit_history);

        TextView summary = d.findViewById(R.id.exitHistSummary);
        LinearLayout list = d.findViewById(R.id.exitHistList);
        TextView empty = d.findViewById(R.id.exitHistEmpty);
        TextView toggleSub = d.findViewById(R.id.exitToggleSub);
        View toggleRow = d.findViewById(R.id.exitToggleRow);
        IosSwitchView toggle = d.findViewById(R.id.exitToggleSwitch);

        Runnable refresh = () -> {
            boolean disabled = ExitStore.isDisabled(activity);
            int left = ExitStore.left(activity);
            if (disabled) {
                summary.setText("Emergency Exit is disabled");
                summary.setTextColor(ContextCompat.getColor(activity, R.color.locked));
                toggleSub.setText("Off · Cannot leave Focus early");
            } else {
                summary.setText(left + " of " + ExitStore.WEEKLY + " left this week");
                summary.setTextColor(ContextCompat.getColor(activity,
                        left == 0 ? R.color.locked : R.color.orange_soft));
                toggleSub.setText("On · Allow leaving Focus early");
            }
        };

        // populate history list (newest first)
        List<Long> history = ExitStore.history(activity);
        if (history.isEmpty()) {
            list.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
            list.setVisibility(View.VISIBLE);
            float density = activity.getResources().getDisplayMetrics().density;
            String timePat = DateFormat.is24HourFormat(activity) ? "HH:mm" : "h:mm a";
            SimpleDateFormat fmt = new SimpleDateFormat("EEE, d MMM yyyy · " + timePat,
                    Locale.getDefault());
            for (int i = 0; i < history.size(); i++) {
                TextView row = new TextView(activity);
                row.setBackgroundResource(Perf.lite(activity)
                        ? R.drawable.glass_card_lite : R.drawable.glass_card);
                int padH = (int) (16 * density);
                int padV = (int) (12 * density);
                row.setPadding(padH, padV, padH, padV);
                row.setText(fmt.format(new Date(history.get(i))));
                row.setTextColor(ContextCompat.getColor(activity, R.color.text));
                row.setTextSize(14);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.topMargin = (int) (8 * density);
                list.addView(row, lp);
            }
        }

        // ON = Emergency Exit enabled, OFF = disabled
        toggle.setCheckedSilent(!ExitStore.isDisabled(activity), false);
        refresh.run();
        toggle.setOnCheckedChangeListener((view, isEnabled) -> {
            ExitStore.setDisabled(activity, !isEnabled);
            refresh.run();
            Toast.makeText(activity, isEnabled
                    ? "Emergency Exit enabled"
                    : "Emergency Exit disabled", Toast.LENGTH_SHORT).show();
        });
        toggleRow.setOnClickListener(v -> toggle.performClick());

        d.findViewById(R.id.exitHistClose).setOnClickListener(v -> d.dismiss());

        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.3f);
        }
        BlurHelper.blurBehind(activity.findViewById(R.id.main), d, sourceView);
        d.show();
    }
}
