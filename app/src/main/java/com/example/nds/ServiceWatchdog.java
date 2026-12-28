package com.example.nds;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Notify-only service watchdog backed by WorkManager unique periodic work (15 min minimum).
 * Checks required services (Usage access, Display over other apps, Accessibility):
 * - If any are off, keeps one ongoing notification naming them (re-posted if swiped on API 34+).
 * - Tapping opens the relevant settings screen.
 * - Clears automatically once all required services are enabled.
 * - Never enables or restarts any service silently.
 */
public class ServiceWatchdog {

    public static final String WORK_NAME = "nds_service_watchdog";
    public static final String ACTION_DISMISSED = "com.example.nds.WATCHDOG_NOTIF_DISMISSED";

    private static final String CHANNEL_ID = "nds_service_watchdog";
    private static final int NOTIF_ID = 9501;

    private static final int[] REQUIRED = {
            Perms.USAGE,
            Perms.OVERLAY,
            Perms.ACCESS
    };

    /** Registers the single unique 15-minute periodic watchdog check. */
    public static void schedule(Context ctx) {
        try {
            Context app = ctx.getApplicationContext();
            PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(
                    ServiceWatchdogWorker.class,
                    15, TimeUnit.MINUTES)
                    .build();
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req);
        } catch (Exception ignored) {
        }
    }

    /** Returns the list of currently disabled required service IDs. */
    public static List<Integer> missingServices(Context ctx) {
        List<Integer> missing = new ArrayList<>();
        for (int id : REQUIRED) {
            if (!Perms.isOn(ctx, id)) missing.add(id);
        }
        return missing;
    }

    /**
     * Checks required services now: clears the ongoing notification if all are ON,
     * otherwise posts/updates the single ongoing notification naming every OFF service.
     */
    public static void checkAndNotify(Context ctx) {
        Context app = ctx.getApplicationContext();
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm == null) return;

        List<Integer> missing = missingServices(app);
        if (missing.isEmpty()) {
            nm.cancel(NOTIF_ID);
            return;
        }

        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) {
            return;   // cannot post; in-app warning informs the user
        }

        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, "Service status", NotificationManager.IMPORTANCE_DEFAULT));

        StringBuilder names = new StringBuilder();
        for (int i = 0; i < missing.size(); i++) {
            if (i > 0) names.append(", ");
            names.append(Perms.TITLES[missing.get(i)]);
        }

        String text = (missing.size() == 1 ? "Service turned off: " : "Services turned off: ")
                + names + ". Tap to open Settings.";

        Intent tapIntent = missing.size() == 1
                ? settingsIntentFor(app, missing.get(0))
                : new Intent(app, MainActivity.class)
                        .putExtra("openSettings", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent contentPi = PendingIntent.getActivity(
                app, NOTIF_ID, tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent dismissIntent = new Intent(app, WatchdogDismissReceiver.class)
                .setAction(ACTION_DISMISSED);
        PendingIntent deletePi = PendingIntent.getBroadcast(
                app, NOTIF_ID, dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_focus)
                .setContentTitle("N.D.S needs attention")
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(contentPi)
                .setDeleteIntent(deletePi);

        try {
            nm.notify(NOTIF_ID, b.build());
        } catch (SecurityException ignored) {
        }
    }

    private static Intent settingsIntentFor(Context c, int permId) {
        String pkg = c.getPackageName();
        Uri uri = Uri.parse("package:" + pkg);
        Intent i;
        switch (permId) {
            case Perms.USAGE:
                i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, uri);
                break;
            case Perms.OVERLAY:
                i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri);
                break;
            case Perms.ACCESS:
            default:
                i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                break;
        }
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
