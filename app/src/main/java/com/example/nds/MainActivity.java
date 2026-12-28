package com.example.nds;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

public class MainActivity extends AppCompatActivity {

    private static final int TAB_COUNT = 4;   // 0 Home, 1 Limits, 2 Tasks, 3 Schedule
    private static final int SLOTS = 5;       // nav slots: the middle one holds the Focus button
    private static final int[] SLOT = {0, 1, 3, 4};   // tab -> nav slot

    private int current = 0;
    private int pillW = 0;
    private View navBar, navPill;
    private final TextView[] tabs = new TextView[TAB_COUNT];
    private GestureDetector swipe;
    private TourView tour;   // the first-run tour (null when it is not showing)
    private boolean inFocusSetup = false;
    private androidx.appcompat.app.AlertDialog a11yDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splash = SplashScreen.installSplashScreen(this);
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // simple one-layer cards on Balanced and Performance (every page, dialog and list row)
        GlassLite.apply(this, findViewById(R.id.main));
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentViewCreated(@androidx.annotation.NonNull FragmentManager fm,
                                                      @androidx.annotation.NonNull Fragment f,
                                                      @androidx.annotation.NonNull View v,
                                                      @androidx.annotation.Nullable Bundle s) {
                        GlassLite.apply(MainActivity.this, v);
                        Calm.lists(v);   // no blinking rows in lists that refresh every second
                        Press.apply(v);  // cards and buttons dip under the finger
                        View reminder = v.findViewById(R.id.permCard);   // the Home reminder card
                        if (reminder != null) {
                            SwipeIgnore.attach(reminder, !(reminder instanceof DismissibleCard));
                        }
                        Reveal.page(v);  // the cards of the page rise in one after another
                    }
                }, true);

        // system splash is just the dark background; our own intro takes over
        splash.setOnExitAnimationListener(provider -> provider.remove());

        // system bars AND the keyboard push the content; the Settings card follows the status bar
        View content = findViewById(R.id.content);
        View settingsBtn = findViewById(R.id.settingsBtn);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            content.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            settingsBtn.setTranslationY(bars.top);
            settingsBtn.setTranslationX(-bars.right);
            return insets;
        });

        navBar = findViewById(R.id.navBar);
        navPill = findViewById(R.id.navPill);
        tabs[0] = findViewById(R.id.navHome);
        tabs[1] = findViewById(R.id.navLimits);
        tabs[2] = findViewById(R.id.navTasks);
        tabs[3] = findViewById(R.id.navApps);   // the Schedule tab
        tabs[3].setText("Schedule");
        tabs[2].setText("Reminder");   // the old Tasks tab: tasks and reminders live here

        if (savedInstanceState != null) {
            current = savedInstanceState.getInt("tab", 0);
            FragmentManager fm = getSupportFragmentManager();
            if (fm.getBackStackEntryCount() == 0) {
                FragmentTransaction fix = fm.beginTransaction();
                Fragment active = fm.findFragmentByTag("tab_" + current);
                hideAllVisible(fm, fix, active);
                if (active != null && active.isHidden()) fix.show(active);
                fix.commitNowAllowingStateLoss();
            }
        } else {
            // Warm only what Home needs immediately; other icons load on demand from L2 disk cache
            final android.content.Context app = getApplicationContext();
            Io.run(() -> {
                if (PermissionUtils.hasUsageAccess(app)) {
                    UsageRepository.Snapshot snap = UsageRepository.snapshot(app);
                    UsageRepository.usageList(app, snap);
                    UsageRepository.categoryMillis(app, snap);
                }
                AppList.load(app);
                AppIcons.preloadPackages(app, CategoryStore.distractingPackages(app));
            });
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragmentContainer, new HomeFragment(), "tab_0")
                    .commit();
            if (Perf.intro(this)) {
                prepareEntrance();
                showIntro();
            } else {
                // Balanced / Performance: no intro, the app is simply there
                navBar.postDelayed(this::maybeStartTour, 600);
            }
        }
        updateNavColors();

        // the labels all get the same size (the Schedule tab used to shrink alone)
        for (int i = 0; i < TAB_COUNT; i++) {
            tabs[i].setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
            tabs[i].setMaxLines(1);
            tabs[i].setIncludeFontPadding(false);
            tabs[i].setPadding(0, 0, 0, 0);
        }

        // size the sliding pill to one nav slot
        navBar.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int inner = (r - l) - navBar.getPaddingLeft() - navBar.getPaddingRight();
            int w = inner / SLOTS;
            if (w > 0 && w != pillW) {
                pillW = w;
                ViewGroup.LayoutParams lp = navPill.getLayoutParams();
                lp.width = w;
                navPill.setLayoutParams(lp);
                navPill.setTranslationX(SLOT[current] * w);
                fitNavLabels(w);
            }
        });

        for (int i = 0; i < TAB_COUNT; i++) {
            final int idx = i;
            tabs[i].setOnClickListener(v -> select(idx));
        }
        getSupportFragmentManager().addOnBackStackChangedListener(this::updateFocusNavState);
        if (savedInstanceState != null) {
            navBar.post(this::updateFocusNavState);
        }

        // the round Focus button: a plain click only, swipes never reach it
        findViewById(R.id.focusBtn).setOnClickListener(v -> askFocus());

        // the Settings card in the top-right corner
        settingsBtn.setOnClickListener(v -> openSettings());

        // opened from a task reminder: jump to that tab
        final int wanted = getIntent().getIntExtra("tab", 0);
        if (savedInstanceState == null && wanted > 0 && wanted < TAB_COUNT) {
            navBar.post(() -> select(wanted));
        }

        // swipe anywhere: left = next page, right = previous page
        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float vx, float vy) {
                if (e1 == null) return false;
                // no page swipes during the tour or while an editor/Settings page is open
                if (tour != null) return false;
                if (SwipeIgnore.dragging) return false;   // the reminder card is being swiped away
                if (getSupportFragmentManager().getBackStackEntryCount() > 0) return false;
                float dx = e2.getX() - e1.getX();
                float dy = e2.getY() - e1.getY();
                float minDist = 100 * getResources().getDisplayMetrics().density;
                if (Math.abs(dx) > minDist
                        && Math.abs(dx) > Math.abs(dy) * 1.5f
                        && Math.abs(vx) > 600) {
                    if (dx < 0 && current < TAB_COUNT - 1) select(current + 1);
                    else if (dx > 0 && current > 0) select(current - 1);
                    return true;
                }
                return false;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (tour != null) {            // Back skips the tour
                    tour.finish();
                    return;
                }
                FragmentManager fm = getSupportFragmentManager();
                if (fm.getBackStackEntryCount() > 0) fm.popBackStack();   // close the open page
                else if (current != 0) select(0);
                else finish();
            }
        });

        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                    this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        ServiceWatchdog.schedule(this);
        if (savedInstanceState == null && getIntent().getBooleanExtra("openSettings", false)) {
            navBar.post(this::openSettings);
        }

        // the Focus widget opens the "Are you sure?" card
        if (savedInstanceState == null && getIntent().getBooleanExtra("focus", false)
                && IntentGuard.valid(this, getIntent())) {
            navBar.postDelayed(this::askFocus, 900);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        swipe.onTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1 && Build.VERSION.SDK_INT >= 33) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted) {
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Notifications denied")
                        .setMessage("Without notification permission, N.D.S cannot alert you "
                                + "if Accessibility or other required services turn off.")
                        .setPositiveButton("Open Settings", (d, w) -> {
                            try {
                                Intent i = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                                startActivity(i);
                            } catch (Exception ignored) {
                            }
                        })
                        .setNegativeButton("Not now", null)
                        .show();
            } else {
                ServiceWatchdog.checkAndNotify(this);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ServiceWatchdog.checkAndNotify(this);

        // the Settings gear is locked during Focus
        View gear = findViewById(R.id.settingsBtn);
        boolean inFocus = FocusStore.isActive(this);
        gear.setAlpha(inFocus ? 0.35f : 1f);
        gear.setEnabled(!inFocus);

        // during Focus the app itself shows only the Focus screen
        if (FocusStore.isActive(this)) {
            startActivity(new Intent(this, FocusActivity.class));
            return;
        }

        if (PermissionUtils.hasUsageAccess(this) && PermissionUtils.hasOverlayAccess(this)) {
            ContextCompat.startForegroundService(this, new Intent(this, BlockService.class));
        }
        if (GuardUtils.isAccessibilityOn(this)) {
            PackageReplacedReceiver.setWanted(this, true);
            if (a11yDialog != null && a11yDialog.isShowing()) {
                a11yDialog.dismiss();
            }
        } else if (PackageReplacedReceiver.isWanted(this) && !inFocus
                && (a11yDialog == null || !a11yDialog.isShowing())) {
            a11yDialog = new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Turn Accessibility back on")
                    .setMessage("N.D.S Accessibility is currently off (for example after a Force Stop, "
                            + "phone task cleaner, or update).\n\n"
                            + "It is needed to keep app protection active and count Reels and Shorts. "
                            + "Your other app settings are saved.\n\n"
                            + "Tip: On Xiaomi/MIUI/HyperOS, tap Battery settings to set Battery "
                            + "to \"No restrictions\" and enable Autostart.")
                    .setPositiveButton("Open Settings", (d, w) -> {
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Exception ignored) {
                        }
                    })
                    .setNeutralButton("Battery settings", (d, w) -> openBatterySettings())
                    .setNegativeButton("Not now", null)
                    .show();
        }
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
            }
        }
    }

    // a widget (or a reminder) was tapped while N.D.S is already open
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int tab = intent.getIntExtra("tab", 0);
        if (tab >= 0 && tab < TAB_COUNT) select(tab);
        if (intent.getBooleanExtra("openSettings", false)) {
            navBar.post(this::openSettings);
        }
        if (intent.getBooleanExtra("focus", false) && IntentGuard.valid(this, intent)) {
            navBar.post(this::askFocus);
        }
    }

    // the Optimizations mode was changed: update what is already on the screen
    public void onPerfChanged() {
        // full glass <-> simple cards: the screens are built again with the right style
        if (GlassLite.styleChanged(this)) {
            recreate();
            return;
        }
        View bg = ((ViewGroup) findViewById(R.id.main)).getChildAt(0);
        if (bg instanceof GlowBackgroundView) ((GlowBackgroundView) bg).refreshMode();
    }

    // blurs the nav bar, Settings gear, and shows a smooth white frosted wash edge-to-edge
    private android.animation.ValueAnimator chromeBlurAnim;

    public void setChromeBlurred(boolean on, boolean animate) {
        if (chromeBlurAnim != null) {
            chromeBlurAnim.cancel();
            chromeBlurAnim = null;
        }
        View settings = findViewById(R.id.settingsBtn);
        View frost = findViewById(R.id.frostVeil);

        if (frost != null) {
            frost.animate().cancel();
            if (on) {
                frost.setVisibility(View.VISIBLE);
                if (animate && Motion.on(this)) {
                    frost.animate().alpha(1f).setDuration(Motion.ms(this, 260))
                            .setInterpolator(Motion.IOS_OPEN).start();
                } else {
                    frost.setAlpha(1f);
                }
            } else {
                if (animate && Motion.on(this)) {
                    frost.animate().alpha(0f).setDuration(Motion.ms(this, 180))
                            .setInterpolator(Motion.IOS_CLOSE)
                            .withEndAction(() -> frost.setVisibility(View.GONE)).start();
                } else {
                    frost.setAlpha(0f);
                    frost.setVisibility(View.GONE);
                }
            }
        }

        if (Build.VERSION.SDK_INT < 31 || !Perf.blur(this)) {
            if (navBar != null) {
                if (Build.VERSION.SDK_INT >= 31) navBar.setRenderEffect(null);
                navBar.setAlpha(on ? 0.45f : 1f);
            }
            if (settings != null) {
                if (Build.VERSION.SDK_INT >= 31) settings.setRenderEffect(null);
                if (!FocusStore.isActive(this)) settings.setAlpha(on ? 0.45f : 1f);
            }
            return;
        }
        if (navBar != null) navBar.setAlpha(1f);
        if (settings != null && !FocusStore.isActive(this)) settings.setAlpha(1f);
        if (!animate || !Motion.on(this)) {
            android.graphics.RenderEffect eff = on ? chromeBlurEffect(12f) : null;
            if (navBar != null) navBar.setRenderEffect(eff);
            if (settings != null) settings.setRenderEffect(eff);
            return;
        }
        chromeBlurAnim = android.animation.ValueAnimator.ofFloat(on ? 0f : 12f, on ? 12f : 0f);
        chromeBlurAnim.setDuration(Motion.ms(this, on ? 280 : 200));
        chromeBlurAnim.setInterpolator(on ? Motion.IOS_OPEN : Motion.IOS_CLOSE);
        chromeBlurAnim.addUpdateListener(a -> {
            float r = (float) a.getAnimatedValue();
            android.graphics.RenderEffect eff = r > 0.5f ? chromeBlurEffect(r) : null;
            if (navBar != null) navBar.setRenderEffect(eff);
            if (settings != null) settings.setRenderEffect(eff);
        });
        chromeBlurAnim.start();
    }

    // TileMode.DECAL keeps rounded pill silhouettes soft with zero sharp rectangular box edges
    @androidx.annotation.RequiresApi(31)
    private static android.graphics.RenderEffect chromeBlurEffect(float radius) {
        return android.graphics.RenderEffect.createBlurEffect(
                radius, radius, android.graphics.Shader.TileMode.DECAL);
    }

    // clean normal blur behind the floating menu (no black screen, no heavy white wash)
    @androidx.annotation.RequiresApi(31)
    static android.graphics.RenderEffect whiteBlurEffect(float radius) {
        return android.graphics.RenderEffect.createBlurEffect(
                radius, radius, android.graphics.Shader.TileMode.CLAMP);
    }

    // secondary pages (editors, Settings, Goals, etc.) use the original slide transition
    private FragmentTransaction pageTx() {
        FragmentTransaction t = getSupportFragmentManager().beginTransaction();
        if (Perf.pageAnim(this)) {
            t.setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left,
                    R.anim.slide_in_left, R.anim.slide_out_right);
        }
        return t;
    }

    // the first time the app is opened after installing: tour of every feature
    private void maybeStartTour() {
        if (isFinishing() || isDestroyed() || tour != null) return;
        if (FocusStore.isActive(this)) return;

        // first launch (also after an update): choose the Distracting apps. Shown once.
        if (!OnboardStore.isDone(this)) {
            if (getSupportFragmentManager().getBackStackEntryCount() == 0) openAppSetup();
            return;
        }

        if (TourStore.isDone(this)) return;
        startTourSteps(TourView.stepsFor(this));
    }

    private void startTourSteps(java.util.List<TourView.Step> steps) {
        if (isFinishing() || isDestroyed() || tour != null) return;
        ViewGroup main = findViewById(R.id.main);
        tour = new TourView(this, steps, () -> {
            tour = null;
            TourStore.markDone(this);
        });
        main.addView(tour, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tour.start();
    }

    // "Are you sure you wanna enter Focus mode?"  Yes / No
    private void askFocus() {
        if (isFinishing() || isDestroyed()) return;
        if (getSupportFragmentManager().getBackStackEntryCount() > 0) return;

        if (FocusStore.isActive(this)) {
            startActivity(new Intent(this, FocusActivity.class));
            return;
        }

        CardDialog d = new CardDialog(this, R.style.NdsDialog);
        d.setContentView(R.layout.dialog_focus_confirm);
        d.findViewById(R.id.focusNo).setOnClickListener(v -> d.dismiss());
        d.findViewById(R.id.focusYes).setOnClickListener(v -> {
            d.dismiss();
            openFocusSetup();
        });

        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(0.3f);
        }
        BlurHelper.blurBehind(findViewById(R.id.main), d, findViewById(R.id.focusBtn));
        d.show();
    }

    private void showIntro() {
        ViewGroup main = findViewById(R.id.main);
        IntroView intro = new IntroView(this);
        main.addView(intro, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        intro.start(this::playEntrance);
    }

    // hide the real UI while the intro plays
    private void prepareEntrance() {
        float d = getResources().getDisplayMetrics().density;
        ViewGroup main = findViewById(R.id.main);
        View glow = main.getChildAt(0);
        View container = findViewById(R.id.fragmentContainer);

        glow.setAlpha(0f);
        container.setAlpha(0f);
        container.setTranslationY(28 * d);
        navBar.setAlpha(0f);
        navBar.setTranslationY(48 * d);
    }

    // glow fades in, then content and nav bar rise, then (first run only) the tour starts
    private void playEntrance() {
        ViewGroup main = findViewById(R.id.main);
        View glow = main.getChildAt(0);
        View container = findViewById(R.id.fragmentContainer);

        glow.animate().alpha(1f).setDuration(900).start();
        container.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(100)
                .setDuration(650)
                .setInterpolator(new DecelerateInterpolator(2f))
                .start();
        navBar.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(220)
                .setDuration(650)
                .setInterpolator(new DecelerateInterpolator(2f))
                .start();

        navBar.postDelayed(this::maybeStartTour, 1400);
    }

    private Fragment fragmentFor(int tab) {
        if (tab == 1) return new LimitsFragment();
        if (tab == 2) return new TasksFragment();
        if (tab == 3) return new StudyFragment();   // the Schedule tab
        return new HomeFragment();
    }

    // used by older code that jumps to a tab
    public void openTab(int tab) {
        select(tab);
    }

    private void hideAllVisible(FragmentManager fm, FragmentTransaction t,
                                @androidx.annotation.Nullable Fragment except) {
        for (Fragment existing : fm.getFragments()) {
            if (existing == null || existing == except || !existing.isAdded()) continue;
            if (existing.getId() != R.id.fragmentContainer) continue;
            if (!existing.isHidden()) t.hide(existing);
        }
    }

    private void pushPage(Fragment f, String backTag) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction t = pageTx();
        hideAllVisible(fm, t, null);
        t.add(R.id.fragmentContainer, f).addToBackStack(backTag).commit();
    }

    // opens the separate task page (id 0 = new task)
    public void openTaskEditor(long taskId) {
        pushPage(TaskEditFragment.newInstance(taskId), "editor");
    }

    // opens the Focus setup page (timer + emergency apps)
    public void openFocusSetup() {
        pushPage(new FocusSetupFragment(), "editor");
    }

    // opens the list of apps used today (from the Today's balance card)
    public void openUsedToday() {
        pushPage(new UsedTodayFragment(), "editor");
    }

    // opens the study schedule
    public void openStudy() {
        pushPage(new StudyFragment(), "editor");
    }

    // opens one study session to add or edit (id 0 = new session)
    public void openStudyEditor(long id) {
        pushPage(StudyEditFragment.newInstance(id), "editor");
    }

    // opens the Apps page (tag apps Productive / Distracting / Other) from "Add app"
    public void openApps() {
        pushPage(new AppsFragment(), "editor");
    }

    // Tasks > Reminders
    public void openReminders() {
        if (tour != null) return;
        pushPage(new RemindersFragment(), "editor");
    }

    // Settings > Goals
    public void openGoals() {
        if (tour != null) return;
        pushPage(new GoalsFragment(), "editor");
    }

    // first run only: "Choose your Distracting apps"
    public void openAppSetup() {
        pushPage(new SetupAppsFragment(), "editor");
    }

    // called by that page when the person taps Continue (or Back)
    public void onAppSetupDone() {
        OnboardStore.markDone(this);
        getSupportFragmentManager().popBackStack();
        navBar.postDelayed(this::maybeStartTour, 500);
    }

    // opens Settings (from the card in the top-right corner)
    public void openSettings() {
        if (tour != null) return;
        if (FocusStore.isActive(this)) {
            Toast.makeText(this, "Settings is locked during Focus", Toast.LENGTH_SHORT).show();
            return;
        }
        // from any page (Goals, a task being written, Apps...): Settings opens on top and
        // Back returns to that page. Only when Settings is already open nothing happens.
        FragmentManager fm = getSupportFragmentManager();
        for (Fragment existing : fm.getFragments()) {
            if (existing instanceof SettingsFragment && existing.isAdded() && !existing.isHidden()) {
                return;
            }
        }
        pushPage(new SettingsFragment(), "settings");
    }

    // closes the open page (task, Focus setup, used-today, study, apps, Settings)
    // Settings > "Tour once again": leave Settings, go Home and run the full tour (all features + updates)
    public void replayTour() {
        if (tour != null || FocusStore.isActive(this)) return;
        getSupportFragmentManager().popBackStack(null,
                FragmentManager.POP_BACK_STACK_INCLUSIVE);   // close Settings and every page under it
        select(0);                                      // the tour points at things on Home
        navBar.postDelayed(() -> startTourSteps(TourView.fullTourSteps()), 450);
    }

    // Settings > "Updates": leave Settings, go Home and tour only the updated features of this version
    public void replayUpdatesTour() {
        if (tour != null || FocusStore.isActive(this)) return;
        getSupportFragmentManager().popBackStack(null,
                FragmentManager.POP_BACK_STACK_INCLUSIVE);
        select(0);
        navBar.postDelayed(() -> startTourSteps(TourView.updatesTourSteps(this)), 450);
    }

    public void closeEditor() {
        getSupportFragmentManager().popBackStack();
    }

    private void select(int tab) {
        FragmentManager fm = getSupportFragmentManager();

        // leaving an open page: close it synchronously so transitions never overlap
        boolean editorOpen = fm.getBackStackEntryCount() > 0;
        if (editorOpen) fm.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);

        if (tab == current && !editorOpen) return;
        boolean toRight = tab > current;
        String newTag = "tab_" + tab;
        Fragment nextFrag = fm.findFragmentByTag(newTag);
        current = tab;

        FragmentTransaction t = fm.beginTransaction();
        if (Perf.pageAnim(this) && !editorOpen) {
            t.setCustomAnimations(
                    toRight ? R.anim.slide_in_right : R.anim.slide_in_left,
                    toRight ? R.anim.slide_out_left : R.anim.slide_out_right);
        }
        hideAllVisible(fm, t, nextFrag);
        if (nextFrag == null) {
            t.add(R.id.fragmentContainer, fragmentFor(tab), newTag);
        } else if (nextFrag.isHidden()) {
            t.show(nextFrag);
        }
        t.commit();

        // the orange pill glides smoothly in sync with the horizontal slide
        if (Perf.pageAnim(this)) {
            navPill.animate().cancel();
            navPill.animate()
                    .translationX(SLOT[tab] * pillW)
                    .setDuration(Motion.ms(this, 320))
                    .setInterpolator(Motion.IOS_OPEN)
                    .start();
        } else {
            navPill.setTranslationX(SLOT[tab] * pillW);
        }
        updateNavColors();
    }

    // one text size for all four tabs: as big as 13sp, smaller only as much as the longest
    // label ("Schedule") needs to fit inside its slot. A small display gets small, even text.
    private void fitNavLabels(int slotPx) {
        float d = getResources().getDisplayMetrics().density;
        float scaled = getResources().getDisplayMetrics().scaledDensity;
        float room = slotPx - 14 * d;                    // the pill has a margin inside the slot
        float max = 13 * scaled;
        float min = 8 * scaled;

        android.text.TextPaint paint = new android.text.TextPaint(tabs[0].getPaint());
        float size = max;
        while (size > min) {
            paint.setTextSize(size);
            boolean fits = true;
            for (int i = 0; i < TAB_COUNT; i++) {
                if (paint.measureText(tabs[i].getText().toString()) > room) {
                    fits = false;
                    break;
                }
            }
            if (fits) break;
            size -= 0.5f * scaled;
        }
        for (int i = 0; i < TAB_COUNT; i++) {
            tabs[i].setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
        }
    }

    private void updateFocusNavState() {
        if (navPill == null) return;
        boolean nowFocusSetup = false;
        for (Fragment existing : getSupportFragmentManager().getFragments()) {
            if (existing instanceof FocusSetupFragment && existing.isAdded() && !existing.isHidden()) {
                nowFocusSetup = true;
                break;
            }
        }
        if (nowFocusSetup == inFocusSetup) return;
        inFocusSetup = nowFocusSetup;
        float targetAlpha = inFocusSetup ? 0f : 1f;
        if (Perf.pageAnim(this)) {
            navPill.animate().cancel();
            navPill.animate()
                    .alpha(targetAlpha)
                    .setDuration(Motion.ms(this, 220))
                    .setInterpolator(Motion.STANDARD)
                    .start();
        } else {
            navPill.setAlpha(targetAlpha);
        }
        updateNavColors();
    }

    private void updateNavColors() {
        for (int i = 0; i < TAB_COUNT; i++) {
            int to = getColor(!inFocusSetup && i == current ? R.color.on_orange : R.color.text_dim);
            if (!Motion.on(this) || tabs[i].getCurrentTextColor() == to) {
                tabs[i].setTextColor(to);
            } else {   // the colour fades together with the pill
                android.animation.ObjectAnimator c = android.animation.ObjectAnimator
                        .ofArgb(tabs[i], "textColor", tabs[i].getCurrentTextColor(), to);
                c.setDuration(Motion.ms(this, 260));
                c.setInterpolator(Motion.STANDARD);
                c.start();
            }
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", current);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            AppIcons.clearMemory();
        }
    }
}