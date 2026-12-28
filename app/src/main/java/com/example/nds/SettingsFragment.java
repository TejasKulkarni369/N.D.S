package com.example.nds;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

public class SettingsFragment extends Fragment {

    private static final String[] TITLES = {"Quality", "Balanced", "Performance"};
    private static final String[] DESCS = {
            "Smoothest. Full glass cards, intro animation, moving background glow, glowing ring, and smooth page and card animations.",
            "Simple cards and only the page swipe animations. No intro and no moving glow.",
            "Simple cards, no animations and no blur. The fastest on any phone, and it saves battery."
    };

    private final CheckBox[] boxes = new CheckBox[3];
    private LinearLayout permList;
    private TextView optSummary, permSummary;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_settings, container, false);
        Context ctx = requireContext();
        LayoutInflater inf = LayoutInflater.from(ctx);

        // ---- Optimizations: the three modes stay hidden until the card is tapped ----
        LinearLayout list = v.findViewById(R.id.optList);
        optSummary = v.findViewById(R.id.optSummary);
        View chevron = v.findViewById(R.id.optChevron);
        for (int i = 0; i < 3; i++) {
            View row = inf.inflate(R.layout.item_optimization, list, false);
            ((TextView) row.findViewById(R.id.optTitle)).setText(TITLES[i]
                    + (i == Perf.recommended(ctx) ? "  ·  Best for this phone" : ""));
            ((TextView) row.findViewById(R.id.optDesc)).setText(DESCS[i]);
            boxes[i] = row.findViewById(R.id.optBox);
            // the three rows share one view id: Android must not "restore" one tick into all three
            boxes[i].setSaveEnabled(false);

            final int mode = i;
            row.setSaveFromParentEnabled(false);
            row.setOnClickListener(x -> select(mode));
            list.addView(row);
        }
        refreshChecks();

        v.findViewById(R.id.optHeader).setOnClickListener(
                x -> Expander.toggle(list, chevron));

        // ---- Permissions: hidden until the card is tapped ----
        permSummary = v.findViewById(R.id.permSummary);
        View permBody = v.findViewById(R.id.permBody);
        View permChevron = v.findViewById(R.id.permChevron);
        v.findViewById(R.id.permHeader).setOnClickListener(
                x -> Expander.toggle(permBody, permChevron));

        permList = v.findViewById(R.id.permList);
        for (int id : Perms.visible()) {
            View row = inf.inflate(R.layout.item_permission, permList, false);
            row.setTag(id);
            row.setSaveFromParentEnabled(false);
            ((TextView) row.findViewById(R.id.permTitle)).setText(Perms.TITLES[id]);
            ((TextView) row.findViewById(R.id.permDesc)).setText(Perms.DESCS[id]);
            IosSwitchView sw = row.findViewById(R.id.permSwitch);
            sw.setClickable(false);   // tapping anywhere on the row handles the real Android toggle
            sw.setFocusable(false);
            row.setOnClickListener(x -> {
                Perms.toggle(requireActivity(), id);
                refreshPerms();
            });
            permList.addView(row);
        }
        refreshPerms();

        v.findViewById(R.id.settingsBack).setOnClickListener(
                b -> ((MainActivity) requireActivity()).closeEditor());

        // run the whole tour again (with confirmation card)
        v.findViewById(R.id.settingsTour).setOnClickListener(src -> askRetour(src, false));
        // tour only the updated features of this version
        v.findViewById(R.id.settingsUpdates).setOnClickListener(src -> askRetour(src, true));
        return v;
    }

    private void askRetour(View source, boolean updatesOnly) {
        if (!isAdded() || getActivity() == null
                || getActivity().isFinishing() || getActivity().isDestroyed()) return;

        CardDialog d = new CardDialog(requireContext(), R.style.NdsDialog);
        d.setContentView(R.layout.dialog_retour_confirm);
        if (updatesOnly) {
            ((TextView) d.findViewById(R.id.retourTitle)).setText("Updates tour?");
            ((TextView) d.findViewById(R.id.retourMsg)).setText("Want to see what's new?");
            ((TextView) d.findViewById(R.id.retourSub)).setText(
                    "You'll head back to Home and tour the updated features of this version.");
        }
        d.findViewById(R.id.retourNo).setOnClickListener(v -> d.dismiss());
        d.findViewById(R.id.retourYes).setOnClickListener(v -> {
            d.dismiss();
            if (isAdded() && getActivity() instanceof MainActivity) {
                if (updatesOnly) {
                    ((MainActivity) getActivity()).replayUpdatesTour();
                } else {
                    ((MainActivity) getActivity()).replayTour();
                }
            }
        });

        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.3f);
        }
        BlurHelper.blurBehind(requireActivity().findViewById(R.id.main), d, source);
        d.show();
    }

    // coming back from an Android settings screen: show the new status
    @Override
    public void onResume() {
        super.onResume();
        refreshPerms();
    }

    private void refreshPerms() {
        if (permList == null || getContext() == null) return;
        Context ctx = requireContext();
        int on = 0;
        for (int i = 0; i < permList.getChildCount(); i++) {
            View row = permList.getChildAt(i);
            int id = (Integer) row.getTag();
            TextView st = row.findViewById(R.id.permStatus);
            IosSwitchView sw = row.findViewById(R.id.permSwitch);
            String s = Perms.status(ctx, id);
            if ("Auto".equals(s)) {
                st.setVisibility(View.VISIBLE);
                st.setText(s);
                st.setTextColor(0xFF5BE3A0);
                sw.setVisibility(View.GONE);
                on++;
            } else {
                boolean isOn = "On".equals(s);
                st.setVisibility(View.GONE);
                sw.setVisibility(View.VISIBLE);
                sw.setCheckedSilent(isOn, row.isAttachedToWindow());
                if (isOn) on++;
            }
        }
        if (permSummary != null) {
            permSummary.setText(on + " of " + permList.getChildCount() + " on  ·  tap to manage");
        }
    }

    private void select(int mode) {
        Perf.setMode(requireContext(), mode);
        refreshChecks();
        ((MainActivity) requireActivity()).onPerfChanged();
    }

    private void refreshChecks() {
        int current = Perf.mode(requireContext());
        for (int i = 0; i < 3; i++) {
            boxes[i].setChecked(i == current);
        }
        if (optSummary != null) {
            optSummary.setText("Now: " + TITLES[current] + "  ·  tap to change");
        }
    }
}
