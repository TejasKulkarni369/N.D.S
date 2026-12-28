package com.example.nds;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** Periodic WorkManager worker (every 15 min) that notifies if any required service is off. */
public class ServiceWatchdogWorker extends Worker {

    public ServiceWatchdogWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        ServiceWatchdog.checkAndNotify(getApplicationContext());
        return Result.success();
    }
}
