package com.example.nds;

import android.app.Dialog;
import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class FocusActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private GlowRingView ring;
    private TextView timeView, swTime, swToggle, swReset, exitBtn, modeSw, modeTimer, timerSetBtn;
    private boolean done = false;
    private boolean launchingEmergency = false;

    // the Focus countdown, once per second
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long left = FocusStore.remainingMs(FocusActivity.this);
            if (left <= 0) {
                finishFocus();
                return;
            }
            timeView.setText(format(left));
            ring.setProgress(left / (float) FocusStore.totalMs(FocusActivity.this));
            handler.postDelayed(this, 1000 - (System.currentTimeMillis() % 1000) + 5);
        }
    };

    // the stopwatch or timer, ten times per second
    private final Runnable swTick = new Runnable() {
        @Override
        public void run() {
            if (FocusTimerStore.mode(FocusActivity.this) == FocusTimerStore.MODE_TIMER) {
                long left = FocusTimerStore.remainingMs(FocusActivity.this);
                boolean running = FocusTimerStore.isRunning(FocusActivity.this);
                long dur = FocusTimerStore.durationMs(FocusActivity.this);

                if (left == 0L && FocusTimerStore.consumeFinished(FocusActivity.this)) {
                    playTimerChime();
                    Toast.makeText(FocusActivity.this, "Timer complete", Toast.LENGTH_LONG).show();
                }

                swTime.setText(format(left));
                swToggle.setText(running ? "Pause" : (left > 0 && left < dur ? "Resume" : "Start"));
                swReset.setAlpha(left != dur ? 1f : 0.4f);
            } else {
                long ms = StopwatchStore.elapsedMs(FocusActivity.this);
                boolean running = StopwatchStore.isRunning(FocusActivity.this);

                swTime.setText(formatWatch(ms));
                swToggle.setText(running ? "Pause" : (ms > 0 ? "Resume" : "Start"));
                swReset.setAlpha(ms > 0 ? 1f : 0.4f);
            }

            handler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        // iOS-style app open animation (none in Performance)
        if (Motion.on(this)) overridePendingTransition(R.anim.app_open_enter, R.anim.app_open_exit);
        setContentView(R.layout.activity_focus);
        GlassLite.apply(this, findViewById(R.id.focusRoot));   // simple cards on weak settings

        if (!FocusStore.isActive(this)) {
            finish();
            return;
        }

        // apply sticky immersive fullscreen right away to hide status & nav bars
        hideSystemBars();

        View root = findViewById(R.id.focusRoot);
        View content = findViewById(R.id.focusContent);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            content.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        ring = findViewById(R.id.focusRing);
        timeView = findViewById(R.id.focusTime);
        swTime = findViewById(R.id.swTime);
        swToggle = findViewById(R.id.swToggle);
        swReset = findViewById(R.id.swReset);
        modeSw = findViewById(R.id.modeStopwatch);
        modeTimer = findViewById(R.id.modeTimer);
        timerSetBtn = findViewById(R.id.timerSetBtn);

        // Stopwatch / Timer mode switcher
        modeSw.setOnClickListener(v -> {
            FocusTimerStore.setMode(this, FocusTimerStore.MODE_STOPWATCH);
            refreshClockMode();
        });
        modeTimer.setOnClickListener(v -> {
            FocusTimerStore.setMode(this, FocusTimerStore.MODE_TIMER);
            refreshClockMode();
        });
        timerSetBtn.setOnClickListener(v -> openTimerDialog(v));
        swTime.setOnClickListener(v -> {
            if (FocusTimerStore.mode(this) == FocusTimerStore.MODE_TIMER) {
                openTimerDialog(v);
            }
        });
        refreshClockMode();

        // Start / Pause / Reset for the active mode (Stopwatch or Timer)
        swToggle.setOnClickListener(v -> {
            if (FocusTimerStore.mode(this) == FocusTimerStore.MODE_TIMER) {
                if (FocusTimerStore.isRunning(this)) FocusTimerStore.pause(this);
                else FocusTimerStore.start(this);
            } else {
                if (StopwatchStore.isRunning(this)) StopwatchStore.pause(this);
                else StopwatchStore.start(this);
            }
            handler.removeCallbacks(swTick);
            handler.post(swTick);
        });
        swReset.setOnClickListener(v -> {
            if (FocusTimerStore.mode(this) == FocusTimerStore.MODE_TIMER) {
                FocusTimerStore.reset(this);
            } else {
                StopwatchStore.reset(this);
            }
            handler.removeCallbacks(swTick);
            handler.post(swTick);
        });

        RecyclerView grid = findViewById(R.id.focusGrid);
        grid.setLayoutManager(new GridLayoutManager(this, 3));
        grid.setAdapter(new FocusAppAdapter(buildApps(), this::launch));

        // the Emergency Exit button, under the allowed apps
        float d = getResources().getDisplayMetrics().density;
        exitBtn = new TextView(this);
        exitBtn.setBackgroundResource(R.drawable.glass_card);
        exitBtn.setGravity(Gravity.CENTER);
        exitBtn.setTextSize(14);
        exitBtn.setTextColor(ContextCompat.getColor(this, R.color.locked));
        int pad = (int) (14 * d);
        exitBtn.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (12 * d);
        ((ViewGroup) grid.getParent()).addView(exitBtn, lp);
        exitBtn.setOnClickListener(v -> askExit());
        refreshExitLabel();

        // the back button does nothing while Focus is on
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // blocked on purpose
            }
        });

        // a new Focus session: the intro plays (the stopwatch keeps what it already counted)
        if (getIntent().getBooleanExtra("intro", false) && savedInstanceState == null) {
            content.setAlpha(0f);
            IntroView intro = new IntroView(this, "FOCUS", "Everything else can wait", true);
            ((ViewGroup) root).addView(intro, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            intro.start(() -> content.animate().alpha(1f).setDuration(600).start());
        }
    }

    private void hideSystemBars() {
        Window w = getWindow();
        if (w == null) return;
        WindowCompat.setDecorFitsSystemWindows(w, false);
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(w, w.getDecorView());
        if (c == null) return;
        c.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsetsCompat.Type.systemBars());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_APP_SWITCH
                || keyCode == KeyEvent.KEYCODE_SEARCH
                || keyCode == KeyEvent.KEYCODE_HOME) {
            return true;   // block navigation keys during Focus
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        // If user pressed Home/Recents (not launching an emergency app), snap right back to Focus
        if (!done && !launchingEmergency && FocusStore.isActive(this)) {
            BlockService.snapBackToFocus(this);
        }
    }

    private void refreshExitLabel() {
        if (ExitStore.isDisabled(this)) {
            exitBtn.setVisibility(View.GONE);
            return;
        }
        int left = ExitStore.left(this);
        if (left <= 0) {
            exitBtn.setVisibility(View.GONE);
            return;
        }
        exitBtn.setVisibility(View.VISIBLE);
        exitBtn.setText("Emergency Exit · " + left + " left this week");
        exitBtn.setAlpha(1f);
    }

    // "Are you sure this is an emergency situation?"  Yes, Exit / No
    private void askExit() {
        if (ExitStore.isDisabled(this)) {
            Toast.makeText(this, "Emergency Exit is disabled.", Toast.LENGTH_LONG).show();
            return;
        }
        int left = ExitStore.left(this);
        if (left <= 0) {
            Toast.makeText(this, "No emergency exits left. They come back on Monday.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        CardDialog d = new CardDialog(this, R.style.NdsDialog);
        d.setContentView(R.layout.dialog_focus_exit);
        ((TextView) d.findViewById(R.id.exitInfo)).setText("You have " + left
                + " emergency exit" + (left == 1 ? "" : "s")
                + " left this week. This uses one.");
        d.findViewById(R.id.exitNo).setOnClickListener(v -> d.dismiss());
        d.findViewById(R.id.exitYes).setOnClickListener(v -> {
            d.dismiss();
            doExit();
        });

        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.3f);
        }
        BlurHelper.blurBehind(findViewById(R.id.focusRoot), d, exitBtn);
        d.show();
    }

    // end Focus now and use one of this week's exits
    private void doExit() {
        if (ExitStore.isDisabled(this)) return;
        ExitStore.use(this);
        FocusStore.exitNow(this);
        StudyLock.skipCurrent(this);   // a Schedule lock-in does not start again today
        StopwatchStore.reset(this);
        FocusTimerStore.reset(this);

        int left = ExitStore.left(this);
        Toast.makeText(this, "Focus ended · " + left + " emergency exit"
                + (left == 1 ? "" : "s") + " left this week", Toast.LENGTH_LONG).show();
        done = true;
        finish();
    }

    // Phone, Contacts, then the emergency apps (1 to 5)
    private List<FocusAppAdapter.App> buildApps() {
        List<FocusAppAdapter.App> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        String dialer = SystemApps.dialer(this);
        if (dialer != null && seen.add(dialer)) out.add(new FocusAppAdapter.App(dialer, "Phone"));

        String contacts = SystemApps.contacts(this);
        if (contacts != null && seen.add(contacts)) {
            out.add(new FocusAppAdapter.App(contacts, "Contacts"));
        }

        for (String pkg : FocusStore.apps(this)) {
            if (seen.add(pkg)) {
                out.add(new FocusAppAdapter.App(pkg, UsageRepository.labelFor(this, pkg)));
            }
        }
        return out;
    }

    private void launch(FocusAppAdapter.App a) {
        if (a == null || a.pkg == null) return;
        // Only launch packages that are actually allowed during Focus
        if (!FocusStore.allowed(this).contains(a.pkg)) return;

        Intent i = getPackageManager().getLaunchIntentForPackage(a.pkg);
        if (i == null) {
            // Fallbacks for Phone / Contacts on devices where getLaunchIntentForPackage returns null
            if (a.pkg.equals(SystemApps.dialer(this))) {
                i = new Intent(Intent.ACTION_DIAL).setPackage(a.pkg);
            } else if (a.pkg.equals(SystemApps.contacts(this))) {
                i = Intent.makeMainSelectorActivity(
                        Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS).setPackage(a.pkg);
            }
        }
        if (i == null) {
            Toast.makeText(this, "Could not open " + a.label, Toast.LENGTH_SHORT).show();
            return;
        }

        launchingEmergency = true;
        BlockService.allowEmergencyLaunch(a.pkg);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(i);
        } catch (Exception e) {
            launchingEmergency = false;
            BlockService.clearEmergencyLaunch();
            Toast.makeText(this, "Could not open " + a.label, Toast.LENGTH_SHORT).show();
        }
    }

    private static String format(long ms) {
        long sec = ms / 1000;
        return String.format(Locale.US, "%02d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60);
    }

    // HH:MM:SS.t (t = tenths of a second)
    private static String formatWatch(long ms) {
        long tenths = (ms / 100) % 10;
        long sec = (ms / 1000) % 60;
        long min = (ms / 60000) % 60;
        long hours = ms / 3600000;
        return String.format(Locale.US, "%02d:%02d:%02d.%d", hours, min, sec, tenths);
    }

    private void finishFocus() {
        if (done) return;
        done = true;
        StopwatchStore.reset(this);   // the next Focus starts with a fresh stopwatch
        FocusTimerStore.reset(this);
        FocusStore.playCompletionAlarm(this);
        Toast.makeText(this, "Focus complete", Toast.LENGTH_LONG).show();
        finish();
    }

    private void refreshClockMode() {
        boolean isTimer = FocusTimerStore.mode(this) == FocusTimerStore.MODE_TIMER;
        float d = getResources().getDisplayMetrics().density;
        Chip.style(modeSw, !isTimer, d, 14);
        Chip.style(modeTimer, isTimer, d, 14);
        timerSetBtn.setVisibility(isTimer ? View.VISIBLE : View.GONE);
        handler.removeCallbacks(swTick);
        handler.post(swTick);
    }

    private void openTimerDialog(View source) {
        CardDialog d = new CardDialog(this, R.style.NdsDialog);
        d.setContentView(R.layout.dialog_focus_timer);

        EditText hh = d.findViewById(R.id.timerH);
        EditText mm = d.findViewById(R.id.timerM);
        EditText ss = d.findViewById(R.id.timerS);

        long curSec = FocusTimerStore.durationMs(this) / 1000L;
        hh.setText(String.format(Locale.US, "%02d", curSec / 3600));
        mm.setText(String.format(Locale.US, "%02d", (curSec % 3600) / 60));
        ss.setText(String.format(Locale.US, "%02d", curSec % 60));

        View.OnClickListener preset = v -> {
            int mins = v.getId() == R.id.timerPreset15 ? 15
                    : (v.getId() == R.id.timerPreset25 ? 25
                    : (v.getId() == R.id.timerPreset45 ? 45 : 60));
            hh.setText(String.format(Locale.US, "%02d", mins / 60));
            mm.setText(String.format(Locale.US, "%02d", mins % 60));
            ss.setText("00");
        };
        d.findViewById(R.id.timerPreset15).setOnClickListener(preset);
        d.findViewById(R.id.timerPreset25).setOnClickListener(preset);
        d.findViewById(R.id.timerPreset45).setOnClickListener(preset);
        d.findViewById(R.id.timerPreset60).setOnClickListener(preset);

        d.findViewById(R.id.timerCancel).setOnClickListener(v -> d.dismiss());
        d.findViewById(R.id.timerSave).setOnClickListener(v -> {
            long totalSec = parseNum(hh) * 3600L + parseNum(mm) * 60L + parseNum(ss);
            if (totalSec <= 0) {
                Toast.makeText(this, "Enter a duration greater than 0", Toast.LENGTH_SHORT).show();
                return;
            }
            if (totalSec > 24 * 3600L) {
                Toast.makeText(this, "Maximum timer is 24 hours", Toast.LENGTH_SHORT).show();
                return;
            }
            FocusTimerStore.setDuration(this, totalSec * 1000L);
            d.dismiss();
            handler.removeCallbacks(swTick);
            handler.post(swTick);
        });

        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.3f);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        BlurHelper.blurBehind(findViewById(R.id.focusRoot), d, source);
        d.show();
    }

    private static int parseNum(EditText et) {
        String s = et.getText().toString().trim();
        if (s.isEmpty()) return 0;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void playTimerChime() {
        try {
            MediaPlayer mp = MediaPlayer.create(this, R.raw.reminder);
            if (mp != null) {
                mp.setOnCompletionListener(MediaPlayer::release);
                mp.start();
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        launchingEmergency = false;
        BlockService.clearEmergencyLaunch();
        hideSystemBars();
        if (ring != null) {
            refreshExitLabel();
            ring.startPulse();
            handler.post(tick);
            handler.post(swTick);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        handler.removeCallbacks(swTick);
        if (ring != null) ring.stopPulse();
    }

    @Override
    public void finish() {
        super.finish();
        if (Motion.on(this)) overridePendingTransition(R.anim.app_close_enter, R.anim.app_close_exit);
    }
}