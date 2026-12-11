package com.snacknudge.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class WeeklyReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        WeeklyReview.schedule(app);
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                WeeklyReview.notify(app, WeeklyReview.write(app));
            } finally {
                pending.finish();
            }
        }).start();
    }
}
