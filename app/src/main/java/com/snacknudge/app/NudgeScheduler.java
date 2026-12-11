package com.snacknudge.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;

import java.util.Calendar;

/** Settings, alarm scheduling and the notification itself. */
public final class NudgeScheduler {

    static final String CHANNEL_ID = "nudges";
    private static final String PREFS = "snacknudge";

    static final String KEY_ENABLED = "enabled";
    static final String KEY_INTERVAL = "interval_min";
    static final String KEY_START = "start_min";   // minutes after midnight
    static final String KEY_END = "end_min";
    static final String KEY_API = "anthropic_key";
    static final String KEY_COUNT_DAY = "count_day";
    static final String KEY_COUNT = "count";

    private NudgeScheduler() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ENABLED, false); }
    static int interval(Context c) { return prefs(c).getInt(KEY_INTERVAL, 30); }
    static int startMin(Context c) { return prefs(c).getInt(KEY_START, 9 * 60); }
    static int endMin(Context c) { return prefs(c).getInt(KEY_END, 22 * 60); }

    static boolean withinActiveHours(Context c, Calendar t) {
        int now = t.get(Calendar.HOUR_OF_DAY) * 60 + t.get(Calendar.MINUTE);
        int s = startMin(c), e = endMin(c);
        if (s == e) return true;                 // same time = all day
        if (s < e) return now >= s && now < e;   // e.g. 09:00–22:00
        return now >= s || now < e;              // overnight window
    }

    /** Time of the next nudge: one interval from now, or the next start of active hours. */
    static long nextTriggerMillis(Context c) {
        Calendar candidate = Calendar.getInstance();
        candidate.add(Calendar.MINUTE, interval(c));
        if (withinActiveHours(c, candidate)) return candidate.getTimeInMillis();

        Calendar now = Calendar.getInstance();
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, startMin(c) / 60);
        start.set(Calendar.MINUTE, startMin(c) % 60);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        while (!start.after(now)) start.add(Calendar.DAY_OF_MONTH, 1);
        return start.getTimeInMillis();
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, NudgeReceiver.class);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static long scheduleNext(Context c) {
        long at = nextTriggerMillis(c);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        // Inexact but Doze-friendly; needs no special "exact alarm" permission.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(c));
        return at;
    }

    static void cancel(Context c) {
        c.getSystemService(AlarmManager.class).cancel(alarmIntent(c));
    }

    static void ensureChannel(Context c) {
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                c.getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription(c.getString(R.string.channel_desc));
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    /** Picks a roast and shows it. Does network work, so call off the main thread. */
    static void showNudge(Context c) {
        String[] tm = NudgeWriter.next(c);
        showNudge(c, tm[0], tm[1]);
    }

    static void showNudge(Context c, String title, String msg) {
        ensureChannel(c);
        SharedPreferences p = prefs(c);

        // Count today's nudges
        int today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        int count = p.getInt(KEY_COUNT_DAY, -1) == today ? p.getInt(KEY_COUNT, 0) + 1 : 1;
        p.edit().putInt(KEY_COUNT_DAY, today)
                .putInt(KEY_COUNT, count)
                .apply();

        PendingIntent open = PendingIntent.getActivity(c, 1,
                new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        PendingIntent beat = PendingIntent.getBroadcast(c, 2,
                new Intent(c, WinReceiver.class).setAction(WinReceiver.ACTION_CRAVING),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new Notification.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_nudge)
                .setColor(0xFFFF5A36)
                .setContentTitle(title)
                .setContentText(msg)
                .setStyle(new Notification.BigTextStyle().bigText(msg))
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(c, R.drawable.ic_stat_nudge),
                        "I beat it", beat).build())
                .build();
        // Same id each time, so nudges replace each other instead of piling up.
        c.getSystemService(NotificationManager.class).notify(42, n);
    }

    private static final String[] CONFIRM = {
        "Look at you, having self-control. Disgusting. Proud of you.",
        "Logged. The snack lost. You won. Write it down. Actually, I did.",
        "Craving defeated. The fridge is in shambles.",
        "Fine. That was impressive. Don't let it go to your head.",
        "One craving down. The namkeen is filing a complaint.",
        "Respect. Grudging, sarcastic respect."
    };

    static void showConfirmation(Context c, int countToday) {
        ensureChannel(c);
        String msg = CONFIRM[(int) (Math.random() * CONFIRM.length)];
        PendingIntent open = PendingIntent.getActivity(c, 4,
                new Intent(c, MainActivity.class).putExtra("tab", 1),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_nudge)
                .setColor(0xFFFF5A36)
                .setContentTitle(countToday == 1 ? "1 craving beaten today" : countToday + " cravings beaten today")
                .setContentText(msg)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setTimeoutAfter(15000)
                .build();
        c.getSystemService(NotificationManager.class).notify(42, n);
    }

    static int todayCount(Context c) {
        SharedPreferences p = prefs(c);
        int today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        return p.getInt(KEY_COUNT_DAY, -1) == today ? p.getInt(KEY_COUNT, 0) : 0;
    }
}
