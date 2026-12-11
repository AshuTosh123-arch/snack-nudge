package com.snacknudge.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/** Fires on each alarm: books the next one, then shows a fresh roast if within active hours. */
public class NudgeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!NudgeScheduler.isEnabled(context)) return;
        NudgeScheduler.scheduleNext(context);
        if (!NudgeScheduler.withinActiveHours(context, Calendar.getInstance())) return;

        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                StepTracker.readBlocking(app);
                NudgeScheduler.showNudge(app);
            } finally {
                pending.finish();
            }
        }).start();
    }
}
