package com.example.nds;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class LimitsFragment extends Fragment {

    private RecyclerView list;
    private TextView bypassStatus;
    private LimitAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_limits, container, false);
        list = v.findViewById(R.id.limitList);
        bypassStatus = v.findViewById(R.id.bypassStatus);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new LimitAdapter(new java.util.ArrayList<>(), (u, delta) -> {
            Context ctx = getContext();
            if (ctx == null) return;
            // the bypass bonus is not part of the saved limit
            int base = u.limitMin - BypassStore.bonus(ctx, u.pkg);
            LimitStore.change(ctx, u.pkg, base, delta);
            refresh();
        });
        list.setAdapter(adapter);

        v.findViewById(R.id.limitsGoals).setOnClickListener(
                b -> ((MainActivity) requireActivity()).openGoals());

        // "Add app" = pick a Distracting app on the Apps page
        v.findViewById(R.id.addAppBtn).setOnClickListener(
                b -> ((MainActivity) requireActivity()).openApps());
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) refresh();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && isResumed() && list != null) {
            // Keep cached list visible during the slide; refresh quietly after transition settles
            list.postDelayed(() -> {
                if (isAdded() && !isHidden()) refresh();
            }, 340L);
        }
    }

    private void refresh() {
        if (!isAdded()) return;
        Context app = requireContext().getApplicationContext();
        Io.run(() -> {
            boolean avail = BypassStore.available(app);
            String status = avail
                    ? "Emergency bypass: 1 available today · "
                    + BypassStore.MINUTES + " min for one app · resets at midnight"
                    : "Emergency bypass used today for "
                    + UsageRepository.labelFor(app, BypassStore.pkgToday(app))
                    + " · resets at midnight";
            List<AppUsage> usage = UsageRepository.todayUsage(app);

            Io.ui(getActivity(), () -> {
                if (!isAdded()) return;
                bypassStatus.setText(status);
                adapter.setItems(usage);
            });
        });
    }
}