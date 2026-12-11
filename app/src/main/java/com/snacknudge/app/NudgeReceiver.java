package com.snacknudge.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/** Fires on each alarm: shows a nudge (if within active hours) and books the next one. */
public class NudgeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!NudgeScheduler.isEnabled(context)) return;
        if (NudgeScheduler.withinActiveHours(context, Calendar.getInstance())) {
            NudgeScheduler.showNudge(context);
        }
        NudgeScheduler.scheduleNext(context);
    }
}
