package com.snacknudge.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Handles the "Beat it" button on a nudge notification. */
public class WinReceiver extends BroadcastReceiver {
    static final String ACTION_CRAVING = "com.snacknudge.app.WIN_CRAVING";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_CRAVING.equals(intent.getAction())) return;
        String today = Days.today();
        Db db = Db.get(context);
        db.addWin(today, Db.WIN_CRAVING);
        int n = db.winCount(today, today, Db.WIN_CRAVING);
        NudgeScheduler.showConfirmation(context, n);
    }
}
