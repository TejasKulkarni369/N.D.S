package com.example.nds;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import java.util.List;
import java.util.Set;

public class AppsFragment extends Fragment {

    private RecyclerView list;
    private CategoryAdapter adapter;
    private String query = "";          // what is typed in the search box
    private int category = AppFilter.ALL;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_apps, container, false);
        list = v.findViewById(R.id.catList);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        RecyclerView.ItemAnimator an = list.getItemAnimator();
        if (an instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) an).setSupportsChangeAnimations(false);
        }

        v.findViewById(R.id.appsBack).setOnClickListener(
                b -> ((MainActivity) requireActivity()).closeEditor());
        // search + category filter
        AppSearch.bind(v.findViewById(R.id.appsSearch), q -> {
            query = q;
            if (adapter != null) adapter.filter(requireContext(), category, q);
        });
        LinearLayout chips = v.findViewById(R.id.appsFilterChips);
        AppFilter.bindChips(requireContext(), chips, cat -> {
            category = cat;
            if (adapter != null) adapter.filter(requireContext(), category, query);
        });

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (list.getAdapter() != null) return;

        Context app = requireContext().getApplicationContext();
        Io.run(() -> {
            List<AppList.Item> apps = AppList.load(app);
            Set<String> locked = UsageRepository.lockedPackages(app);
            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                adapter = new CategoryAdapter(apps, locked);
                list.setAdapter(adapter);
                adapter.filter(requireContext(), category, query);   // apply search/category if changed while loading
            });
        });
    }
}