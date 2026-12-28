package com.example.nds;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

/**
 * Runs immediately after N.D.S is updated:
 * - Restarts BlockService and reschedules alarms.
 * - Re-enables Accessibility automatically if WRITE_SECURE_SETTINGS is granted,
 *   or posts a 1-tap notification if Android disabled it during the update.
 */
public class PackageReplacedReceiver extends BroadcastReceiver {

    private static final String PREF = "a11y_state";
    private static final String KEY_WANTED = "wanted";
    private static final String CHANNEL = "nds_update";
    private static final int NOTIF_ID = 9501;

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

        if (isWanted(ctx) && !GuardUtils.isAccessibilityOn(ctx)) {
            // Never silently re-enable Accessibility or bypass user consent:
            // notify the user so they can open Accessibility Settings directly.
            notifyReenable(ctx);
        }
    }

    private static void notifyReenable(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "App updates", NotificationManager.IMPORTANCE_HIGH));

        Intent openA11y = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, NOTIF_ID, openA11y,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_focus)
                .setContentTitle("N.D.S updated")
                .setContentText("Android turned Accessibility off during the update. Tap to turn it back on.")
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        "Android turned Accessibility off during the update. Tap to turn it back on."))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi);
        try {
            nm.notify(NOTIF_ID, b.build());
        } catch (SecurityException ignored) {
        }
    }
}
