package com.snacknudge.app;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Turns the phone's step counter (counts since boot) into steps per day.
 * Read whenever the app opens and on every nudge alarm.
 */
final class StepTracker {
    private static final String LAST = "st_last", LAST_DAY = "st_last_day",
            BASE = "st_base", BASE_DAY = "st_base_day", OFFSET = "st_offset";

    private StepTracker() {}

    static boolean hasSensor(Context c) {
        SensorManager sm = c.getSystemService(SensorManager.class);
        return sm != null && sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;
    }

    static boolean hasPermission(Context c) {
        return Build.VERSION.SDK_INT < 29
                || c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Blocking read (up to 3 s). Call off the main thread. */
    static void readBlocking(Context c) {
        if (!hasSensor(c) || !hasPermission(c)) return;
        SensorManager sm = c.getSystemService(SensorManager.class);
        Sensor s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        HandlerThread t = new HandlerThread("steps");
        t.start();
        CountDownLatch latch = new CountDownLatch(1);
        SensorEventListener l = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                record(c, e.values[0]);
                latch.countDown();
            }
            @Override public void onAccuracyChanged(Sensor sensor, int i) {}
        };
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL, new Handler(t.getLooper()));
        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        } finally {
            sm.unregisterListener(l);
            t.quitSafely();
        }
    }

    static synchronized void record(Context c, float counter) {
        SharedPreferences p = NudgeScheduler.prefs(c);
        String today = Days.today();
        float last = p.getFloat(LAST, -1);
        String lastDay = p.getString(LAST_DAY, "");
        float base = p.getFloat(BASE, 0);
        float offset = p.getFloat(OFFSET, 0);

        if (!today.equals(p.getString(BASE_DAY, ""))) {
            // New day: start from yesterday's last reading if we have it, else from now.
            boolean continuous = lastDay.equals(Days.plus(today, -1)) && last >= 0 && last <= counter;
            base = continuous ? last : counter;
            offset = 0;
        } else if (last >= 0 && counter < last) {
            // Phone rebooted today: keep what was counted so far.
            offset += last - base;
            base = 0;
        }
        int steps = Math.max(0, Math.round(offset + counter - base));
        p.edit().putFloat(LAST, counter).putString(LAST_DAY, today)
                .putFloat(BASE, base).putString(BASE_DAY, today).putFloat(OFFSET, offset).apply();
        Db.get(c).setSteps(today, steps);
    }
}
