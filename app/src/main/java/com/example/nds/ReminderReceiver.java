package com.example.nds;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;

import androidx.core.app.NotificationCompat;

/** A reminder went off: show it. A daily one is set again for tomorrow, a quick one is removed. */
public class ReminderReceiver extends BroadcastReceiver {

    private static final String CHANNEL = "nds_reminders";

    @Override
    public void onReceive(Context c, Intent i) {
        long id = i.getLongExtra("id", 0);
        Reminder r = ReminderStore.get(c, id);
        if (r == null || !r.enabled) return;

        show(c, r);

        if (r.type == Reminder.DAILY) {
            ReminderScheduler.schedule(c, r);   // tomorrow
        } else {
            ReminderStore.delete(c, r.id);      // a quick reminder rings once
        }
    }

    private void show(Context c, Reminder r) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;

        // the same glass chime as the task reminders
        Uri sound = Uri.parse("android.resource://" + c.getPackageName() + "/" + R.raw.reminder);
        NotificationChannel ch = new NotificationChannel(
                CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(sound, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);

        boolean daily = r.type == Reminder.DAILY;
        String title = daily ? "Daily reminder" : "Reminder";
        String body = !r.text.isEmpty() ? r.text : "Time is up. You asked to be reminded.";

        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int req = 50000 + (int) (r.id & 0xFFFF);
        PendingIntent pi = PendingIntent.getActivity(c, req, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        nm.notify(req, new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build());
    }
}
