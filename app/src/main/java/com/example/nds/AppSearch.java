package com.example.nds;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The search box above an app list: the apps whose name contains what was typed. */
public class AppSearch {

    public static List<AppList.Item> filter(List<AppList.Item> all, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        if (q.isEmpty()) return all;
        List<AppList.Item> out = new ArrayList<>();
        for (AppList.Item it : all) {
            if (it.label.toLowerCase(Locale.getDefault()).contains(q)) out.add(it);
        }
        return out;
    }

    // calls "onChange" with the text, every time it changes
    public static void bind(EditText box, Consumer<String> onChange) {
        box.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                onChange.accept(s.toString());
            }
        });
    }
}
