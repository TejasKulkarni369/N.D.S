package com.example.nds;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import androidx.recyclerview.widget.DiffUtil;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Ranked search over pre-indexed app lists: exact > prefix > word start > substring > multi-word > initials. */
public class AppSearch {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final long DEBOUNCE_MS = 70L;

    private static final class Scored {
        final AppList.Item item;
        final int rank;
        final int pos;

        Scored(AppList.Item item, int rank, int pos) {
            this.item = item;
            this.rank = rank;
            this.pos = pos;
        }
    }

    public static List<AppList.Item> filter(List<AppList.Item> all, String query) {
        if (all == null || all.isEmpty()) return Collections.emptyList();

        String q = normalize(query);
        if (q.isEmpty()) return new ArrayList<>(all);

        String[] qTokens = splitWords(q, false);
        boolean singleNoSpace = qTokens.length == 1 && !q.contains(" ");

        List<Scored> matches = new ArrayList<>();
        for (AppList.Item it : all) {
            if (it == null || it.label == null) continue;
            int rank = score(it, q, qTokens, singleNoSpace);
            if (rank >= 0) {
                int pos = it.norm.indexOf(q);
                matches.add(new Scored(it, rank, pos < 0 ? Integer.MAX_VALUE : pos));
            }
        }

        matches.sort(Comparator
                .comparingInt((Scored s) -> s.rank)
                .thenComparingInt(s -> s.pos)
                .thenComparing(s -> s.item.label, String::compareToIgnoreCase));

        List<AppList.Item> out = new ArrayList<>(matches.size());
        for (Scored s : matches) out.add(s.item);
        return out;
    }

    /** Fast DiffUtil helper for adapters backed by AppList.Item. */
    public static DiffUtil.DiffResult diff(List<AppList.Item> oldList, List<AppList.Item> newList) {
        return DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldList.size();
            }

            @Override
            public int getNewListSize() {
                return newList.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                return oldList.get(oldPos).pkg.equals(newList.get(newPos).pkg);
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                return true;
            }
        });
    }

    private static int score(AppList.Item it, String q, String[] qTokens, boolean singleNoSpace) {
        String label = it.norm;
        if (label.isEmpty()) return -1;

        if (label.equals(q)) return 0;                  // exact match
        if (label.startsWith(q)) return 1;              // prefix match

        String[] words = it.words;
        if (singleNoSpace) {
            for (String w : words) {
                if (w.startsWith(q)) return 2;          // word-start match
            }
        }

        if (label.contains(q)) return 3;                // substring match

        // multi-word query: every typed token must match the start or interior of a word
        if (qTokens.length > 1) {
            boolean allFound = true;
            for (String qt : qTokens) {
                boolean hit = false;
                for (String w : words) {
                    if (w.startsWith(qt) || w.contains(qt)) {
                        hit = true;
                        break;
                    }
                }
                if (!hit) {
                    allFound = false;
                    break;
                }
            }
            if (allFound) return 4;
        }

        // acronym / initials (e.g. "yt" -> YouTube, "wa" -> WhatsApp, "gp" -> Google Pay)
        if (singleNoSpace && q.length() >= 2 && it.initials.length() >= q.length()) {
            if (it.initials.contains(q)) return 5;
        }

        return -1;
    }

    static String normalize(String s) {
        if (s == null) return "";
        String stripped = stripAccents(s).toLowerCase(Locale.ROOT).trim();
        return stripped.indexOf(' ') >= 0 || stripped.indexOf('\t') >= 0
                ? MULTI_SPACE.matcher(stripped).replaceAll(" ") : stripped;
    }

    static String[] extractWords(String rawLabel) {
        if (rawLabel == null || rawLabel.isEmpty()) return new String[0];
        return splitWords(stripAccents(rawLabel), true);
    }

    private static String stripAccents(String s) {
        // fast path for plain ASCII (no Normalizer / regex overhead)
        boolean ascii = true;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) {
                ascii = false;
                break;
            }
        }
        if (ascii) return s;
        String nfd = Normalizer.normalize(s, Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(nfd).replaceAll("");
    }

    // splits on non-alphanumeric separators and optionally camelCase boundaries
    private static String[] splitWords(String s, boolean splitCamel) {
        if (s == null || s.isEmpty()) return new String[0];
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isLetterOrDigit(c)) {
                if (cur.length() > 0) {
                    out.add(cur.toString().toLowerCase(Locale.ROOT));
                    cur.setLength(0);
                }
                continue;
            }
            if (splitCamel && cur.length() > 0 && Character.isUpperCase(c)) {
                char prev = s.charAt(i - 1);
                boolean nextLower = (i + 1 < s.length()) && Character.isLowerCase(s.charAt(i + 1));
                if (Character.isLowerCase(prev) || Character.isDigit(prev)
                        || (Character.isUpperCase(prev) && nextLower)) {
                    out.add(cur.toString().toLowerCase(Locale.ROOT));
                    cur.setLength(0);
                }
            }
            cur.append(c);
        }
        if (cur.length() > 0) out.add(cur.toString().toLowerCase(Locale.ROOT));
        return out.toArray(new String[0]);
    }

    // calls "onChange" with short debounce so rapid typing never stalls UI layout
    public static void bind(EditText box, Consumer<String> onChange) {
        if (box == null || onChange == null) return;
        final Handler h = new Handler(Looper.getMainLooper());
        final String[] pending = {""};
        final Runnable fire = () -> onChange.accept(pending[0]);

        box.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                h.removeCallbacks(fire);
                pending[0] = s == null ? "" : s.toString();
                if (pending[0].isEmpty()) {
                    fire.run();   // clearing the box updates immediately
                } else {
                    h.postDelayed(fire, DEBOUNCE_MS);
                }
            }
        });
        box.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                h.removeCallbacks(fire);
                fire.run();
                v.clearFocus();
                InputMethodManager imm =
                        (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                return true;
            }
            return false;
        });
    }
}
