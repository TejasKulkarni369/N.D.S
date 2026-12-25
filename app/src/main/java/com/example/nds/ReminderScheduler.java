package com.example.nds;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.ZoneId;

/** Sets and cancels the alarm of each reminder. */
public class ReminderScheduler {

    private static boolean doneThisProcess = false;

    private static int code(long id) {
        return 40000 + (int) ((id ^ (id >>> 32)) & 0xFFFFF);
    }

    private static PendingIntent pending(Context c, long id) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.setAction("com.example.nds.REMINDER." + id);
        i.putExtra("id", id);
        return PendingIntent.getBroadcast(c, code(id), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // the next moment this reminder must go off (0 = never)
    static long nextTime(Reminder r, long now) {
        if (!r.enabled) return 0;
        if (r.type == Reminder.DAILY) {
            // 30 s ahead: an alarm that rings a moment early never rings twice
            return ReminderTime.nextDaily(r.hour, r.minute, now + 30_000, ZoneId.systemDefault());
        }
        return Math.max(r.at, now + 2000);   // a quick reminder that was missed rings at once
    }

    public static void schedule(Context c, Reminder r) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pending(c, r.id);
        long when = nextTime(r, System.currentTimeMillis());
        if (when == 0) {
            am.cancel(pi);
            return;
        }
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        } else {   // "Alarms & reminders" is off in Settings: a little late, but it still rings
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    public static void cancel(Context c, long id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pending(c, id));
    }

    // all of them again (after a restart, or after the phone cleared the alarms)
    public static void rescheduleAll(Context c) {
        for (Reminder r : ReminderStore.all(c)) schedule(c, r);
    }

    // once for each start of the app's process: the guard service calls this
    public static synchronized void rescheduleOnce(Context c) {
        if (doneThisProcess) return;
        doneThisProcess = true;
        rescheduleAll(c);
    }
}
