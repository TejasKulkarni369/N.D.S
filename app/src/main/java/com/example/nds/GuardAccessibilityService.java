package com.example.nds;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class GuardAccessibilityService extends AccessibilityService {

    // screens that could undo the protection (matched on the screen's class name)
    private static final String[] SENSITIVE = {
            "InstalledAppDetails", "AppInfo", "AppDetails", "ApplicationsDetails",
            "DeviceAdmin", "Uninstall", "Accessibility", "UsageAccess",
            "DrawOverlay", "Overlay", "NotificationAccess", "NotificationListener"
    };

    // "Force stop" is given up after this long
    private static final long STOP_TIMEOUT_MS = 5000;

    public interface Done {
        void onDone(boolean pressed);   // pressed = Force stop (or an already stopped app) worked
    }

    private static GuardAccessibilityService instance;

    public static boolean isRunning() {
        return instance != null;
    }

    // BlockService calls this right before it opens a locked app's info page
    // (under its own cover screen)
    public static void expectForceStop(String pkg, Done done) {
        GuardAccessibilityService s = instance;
        if (s != null) {
            s.beginForceStop(pkg, done);
        } else if (done != null) {
            done.onDone(false);
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean watching = false;   // the current screen looks sensitive
    private String watchingCls = "";
    private final Runnable check = this::checkScreen;

    // "Force stop" automation
    private String stopPkg = null;
    private Done stopDone = null;
    private int stopStage = 0;          // 1 = looking for "Force stop", 2 = looking for the OK button
    private long stopStarted = 0;
    private final Runnable stopStep = this::forceStopStep;

    // Reel / Shorts counter state
    private static final long MIN_REEL_GAP_MS = 1200L;
    private long lastReelAt = 0L;
    private int lastFromIndex = -1;
    private String lastReelPkg = null;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        PackageReplacedReceiver.setWanted(this, true);
        final android.content.Context app = getApplicationContext();
        Io.run(() -> ReelStore.detectedApps(app));
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        int type = event.getEventType();
        String pkg = event.getPackageName().toString();

        if (isReelApp(pkg)) {
            handleReelEvent(pkg, type, event);
            return;
        }

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            String cls = event.getClassName() == null ? "" : event.getClassName().toString();
            watchingCls = cls;
            watching = pkg.contains("packageinstaller") || isSensitive(cls);
            if (!watching) return;
        } else if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (!watching) return;
        } else {
            return;
        }

        // wait until the screen finished loading, then look at it once
        handler.removeCallbacks(check);
        handler.postDelayed(check, 200);
    }

    private boolean isReelApp(String pkg) {
        return ReelStore.isTrackedAppCached(pkg);
    }

    private void handleReelEvent(String pkg, int type, AccessibilityEvent event) {
        long now = android.os.SystemClock.uptimeMillis();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (isInReelViewer(pkg) && (!pkg.equals(lastReelPkg) || now - lastReelAt > 3000L)) {
                lastReelPkg = pkg;
                lastReelAt = now;
                lastFromIndex = -1;
                ReelStore.increment(this, pkg);
            }
            return;
        }
        if (type != AccessibilityEvent.TYPE_VIEW_SCROLLED) return;
        if (now - lastReelAt < MIN_REEL_GAP_MS) return;

        CharSequence clsSeq = event.getClassName();
        String cls = clsSeq == null ? "" : clsSeq.toString();
        boolean pagerOrList = cls.contains("ViewPager") || cls.contains("RecyclerView");
        if (!pagerOrList) return;

        int from = event.getFromIndex();
        if (from >= 0 && from == lastFromIndex && pkg.equals(lastReelPkg)) return;

        if (!isInReelViewer(pkg)) return;

        lastReelPkg = pkg;
        lastReelAt = now;
        lastFromIndex = from;
        ReelStore.increment(this, pkg);
    }

    private boolean isInReelViewer(String pkg) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        try {
            if (ReelStore.PKG_INSTAGRAM.equals(pkg)) {
                return hasViewId(root, "clips_viewer")
                        || hasViewId(root, "reel_viewer")
                        || hasViewId(root, "clips_video");
            }
            if (ReelStore.PKG_YOUTUBE.equals(pkg)) {
                return hasViewId(root, "reel_recycler")
                        || hasViewId(root, "reel_watch")
                        || hasViewId(root, "shorts");
            }
            if (ReelStore.PKG_FACEBOOK.equals(pkg)) {
                return hasViewId(root, "reels") || hasViewId(root, "reel_");
            }
            if (ReelStore.PKG_SNAPCHAT.equals(pkg)) {
                return hasViewId(root, "spotlight");
            }
            return hasViewId(root, "reel") || hasViewId(root, "short")
                    || hasViewId(root, "clips") || hasViewId(root, "spotlight");
        } finally {
            root.recycle();
        }
    }

    private boolean hasViewId(AccessibilityNodeInfo node, String part) {
        if (node == null) return false;
        String id = node.getViewIdResourceName();
        if (id != null && id.toLowerCase(java.util.Locale.ROOT).contains(part)) return true;
        int count = Math.min(node.getChildCount(), 24);
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                boolean found = hasViewId(child, part);
                child.recycle();
                if (found) return true;
            }
        }
        return false;
    }

    private boolean isSensitive(String cls) {
        for (String s : SENSITIVE) {
            if (cls.contains(s)) return true;
        }
        return false;
    }

    private void checkScreen() {
        if (!watching || stopPkg != null) return;   // do not interfere with our own Force stop flow

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        // match the app name ("N.D.S") or package name ("com.nds")
        boolean mentionsUs = !root.findAccessibilityNodeInfosByText(getString(R.string.app_name)).isEmpty()
                || !root.findAccessibilityNodeInfosByText(getPackageName()).isEmpty();
        if (!mentionsUs) return;

        if (!isProtectedNow()) {
            watching = false;
            return;
        }
        // Only block a permission's Settings screen if that permission is already ON.
        // Never kick the user out while they are trying to turn an OFF permission ON.
        if (isPermissionToggleScreen(watchingCls)
                && !Perms.shouldBlockSettingsClass(this, watchingCls)) {
            watching = false;
            return;
        }

        watching = false;
        performGlobalAction(GLOBAL_ACTION_HOME);
        Toast.makeText(this, "N.D.S is protected until tomorrow", Toast.LENGTH_SHORT).show();
    }

    private boolean isPermissionToggleScreen(String cls) {
        if (cls == null) return false;
        String low = cls.toLowerCase(java.util.Locale.ROOT);
        return low.contains("deviceadmin") || low.contains("device_admin")
                || low.contains("accessib")
                || low.contains("notificationaccess") || low.contains("notificationlistener")
                || low.contains("usageaccess") || low.contains("usage_access")
                || low.contains("drawoverlay") || low.contains("overlay");
    }

    // true if any Distracting app used PROTECT_PERCENT or more of its limit today,
    // if a goal lock is active, if today's emergency bypass was used, or while Focus mode is on
    private boolean isProtectedNow() {
        return Protection.isActive(this);
    }

    // ---------------------------------------------------------------------
    // Force stop: presses "Force stop" and "OK" on the app info page that
    // BlockService opened under its cover screen, then reports back.
    // ---------------------------------------------------------------------

    private void beginForceStop(String pkg, Done done) {
        stopPkg = pkg;
        stopDone = done;
        stopStage = 1;
        stopStarted = System.currentTimeMillis();
        handler.removeCallbacks(stopStep);
        handler.postDelayed(stopStep, 500);
    }

    private void endForceStop(boolean pressed) {
        Done d = stopDone;
        stopDone = null;
        stopPkg = null;
        stopStage = 0;
        handler.removeCallbacks(stopStep);
        performGlobalAction(GLOBAL_ACTION_HOME);
        if (d != null) d.onDone(pressed);
    }

    private void forceStopStep() {
        if (stopPkg == null) return;
        if (System.currentTimeMillis() - stopStarted > STOP_TIMEOUT_MS) {   // give up
            endForceStop(false);
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            if (stopStage == 1) {
                AccessibilityNodeInfo btn = findForceStop(root);
                if (btn != null) {
                    if (btn.isEnabled()) {
                        btn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        stopStage = 2;
                    } else {
                        endForceStop(true);     // greyed out: the app is not running
                        return;
                    }
                }
            } else if (stopStage == 2) {
                if (clickConfirm(root)) {
                    endForceStop(true);
                    return;
                }
            }
        }
        handler.postDelayed(stopStep, 200);
    }

    // the "Force stop" button, found by the text Settings itself uses (every language)
    private AccessibilityNodeInfo findForceStop(AccessibilityNodeInfo root) {
        for (String label : forceStopLabels()) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(label);
            for (AccessibilityNodeInfo n : nodes) {
                AccessibilityNodeInfo c = n;
                while (c != null && !c.isClickable()) c = c.getParent();
                if (c != null) return c;
            }
        }
        return null;
    }

    // the OK button of the "Force stop?" question
    private boolean clickConfirm(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> byId = root.findAccessibilityNodeInfosByViewId("android:id/button1");
        if (!byId.isEmpty()) {
            byId.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
            return true;
        }

        List<String> labels = new ArrayList<>(forceStopLabels());
        labels.add(getString(android.R.string.ok));
        for (String label : labels) {
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(label)) {
                boolean isButton = n.getClassName() != null
                        && n.getClassName().toString().endsWith("Button");
                if (isButton && n.isClickable()) {
                    n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    return true;
                }
            }
        }
        return false;
    }

    private List<String> forceStopLabels() {
        List<String> out = new ArrayList<>();
        try {
            Resources r = getPackageManager().getResourcesForApplication("com.android.settings");
            int id = r.getIdentifier("force_stop", "string", "com.android.settings");
            if (id != 0) out.add(r.getString(id));
        } catch (Exception ignored) {
        }
        if (!out.contains("Force stop")) out.add("Force stop");
        return out;
    }

    @Override
    public void onInterrupt() {
    }
}