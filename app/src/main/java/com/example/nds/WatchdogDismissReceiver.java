package com.example.nds;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-posts the ongoing service-status notification if swiped away while a service is still off. */
public class WatchdogDismissReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!ServiceWatchdog.ACTION_DISMISSED.equals(intent.getAction())) return;
        ServiceWatchdog.checkAndNotify(context);
    }
}
