package com.example.nds;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.core.app.NotificationCompat;

/** Tells the person (once a day) that the phone's date or time was changed by hand. */
public class ClockGuard {

    private static final String CHANNEL = "clock";
    private static String notifiedDay = null;

    public static void check(Context c) {
        if (!TrustedClock.tampered()) return;
        String day = TrustedClock.today(c);
        if (day.equals(notifiedDay)) return;
        SharedPreferences p = c.getApplicationContext()
                .getSharedPreferences("clock_guard", Context.MODE_PRIVATE);
        if (day.equals(p.getString("day", ""))) {
            notifiedDay = day;
            return;
        }
        notifiedDay = day;
        p.edit().putString("day", day).apply();

        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Date and time", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 7777, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(7777, new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("Date and time were changed")
                .setContentText("N.D.S keeps its own clock, so Focus, the bypass and the "
                        + "emergency exits are not reset.")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build());
    }
}
