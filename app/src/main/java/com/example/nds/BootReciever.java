package com.example.nds;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

public class BootReciever extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;

        TaskScheduler.rescheduleAll(ctx);
        StudyScheduler.rescheduleAll(ctx);
        ReminderScheduler.rescheduleAll(ctx);
        ServiceWatchdog.schedule(ctx);
        ServiceWatchdog.checkAndNotify(ctx);

        if (PermissionUtils.hasUsageAccess(ctx) && PermissionUtils.hasOverlayAccess(ctx)) {
            try {
                ContextCompat.startForegroundService(ctx, new Intent(ctx, BlockService.class));
            } catch (Exception ignored) {
            }
        }

        // Pre-warm AppList, usage snapshot, and all app icons right after phone restart
        final PendingResult pr = goAsync();
        final Context app = ctx.getApplicationContext();
        Io.run(() -> {
            try {
                java.util.List<AppList.Item> items = AppList.refreshNow(app);
                if (PermissionUtils.hasUsageAccess(app)) UsageRepository.snapshot(app);
                AppIcons.preloadAll(app, items);
            } catch (Exception ignored) {
            } finally {
                pr.finish();
            }
        });
    }
}