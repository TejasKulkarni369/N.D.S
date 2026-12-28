package com.example.nds;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

/**
 * Runs immediately after N.D.S is updated:
 * - Reschedules alarms and the single WorkManager ServiceWatchdog.
 * - Restarts BlockService if required permissions are granted.
 * - Lets ServiceWatchdog post/clear the single ongoing service-status notification.
 */
public class PackageReplacedReceiver extends BroadcastReceiver {

    private static final String PREF = "a11y_state";
    private static final String KEY_WANTED = "wanted";

    public static void setWanted(Context ctx, boolean wanted) {
        ctx.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_WANTED, wanted)
                .apply();
    }

    public static boolean isWanted(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_WANTED, false);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null || !Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;

        TaskScheduler.rescheduleAll(ctx);
        StudyScheduler.rescheduleAll(ctx);
        ReminderScheduler.rescheduleAll(ctx);
        ReelStore.invalidateScan();

        if (PermissionUtils.hasUsageAccess(ctx) && PermissionUtils.hasOverlayAccess(ctx)) {
            try {
                ContextCompat.startForegroundService(ctx, new Intent(ctx, BlockService.class));
            } catch (Exception ignored) {
            }
        }

        // Single source of truth: reschedule WorkManager watchdog and update its one notification.
        ServiceWatchdog.schedule(ctx);
        ServiceWatchdog.checkAndNotify(ctx);
    }
}
