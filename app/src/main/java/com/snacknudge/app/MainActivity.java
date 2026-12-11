package com.snacknudge.app;

import android.Manifest;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int[] INTERVALS = {15, 30, 45, 60, 90};

    private Switch toggle;
    private Button startBtn, endBtn;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        NudgeScheduler.ensureChannel(this);

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

        toggle = findViewById(R.id.toggle);
        startBtn = findViewById(R.id.start_btn);
        endBtn = findViewById(R.id.end_btn);
        status = findViewById(R.id.status);
        Spinner spinner = findViewById(R.id.interval);
        Button testBtn = findViewById(R.id.test_btn);

        // Interval picker
        String[] labels = new String[INTERVALS.length];
        int selected = 1;
        for (int i = 0; i < INTERVALS.length; i++) {
            labels[i] = "Every " + INTERVALS[i] + " min";
            if (INTERVALS[i] == NudgeScheduler.interval(this)) selected = i;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (INTERVALS[pos] != NudgeScheduler.interval(MainActivity.this)) {
                    NudgeScheduler.prefs(MainActivity.this).edit()
                            .putInt(NudgeScheduler.KEY_INTERVAL, INTERVALS[pos]).apply();
                    reschedule();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        toggle.setChecked(NudgeScheduler.isEnabled(this));
        toggle.setOnCheckedChangeListener((b, on) -> {
            NudgeScheduler.prefs(this).edit().putBoolean(NudgeScheduler.KEY_ENABLED, on).apply();
            reschedule();
        });

        startBtn.setOnClickListener(v -> pickTime(NudgeScheduler.KEY_START, NudgeScheduler.startMin(this)));
        endBtn.setOnClickListener(v -> pickTime(NudgeScheduler.KEY_END, NudgeScheduler.endMin(this)));
        testBtn.setOnClickListener(v -> NudgeScheduler.showNudge(this));

        refresh(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(null);
    }

    private void pickTime(String key, int current) {
        new TimePickerDialog(this, (view, h, m) -> {
            NudgeScheduler.prefs(this).edit().putInt(key, h * 60 + m).apply();
            reschedule();
        }, current / 60, current % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private void reschedule() {
        Long next = null;
        if (NudgeScheduler.isEnabled(this)) {
            next = NudgeScheduler.scheduleNext(this);
        } else {
            NudgeScheduler.cancel(this);
        }
        refresh(next);
    }

    private void refresh(Long next) {
        startBtn.setText("From  " + fmt(NudgeScheduler.startMin(this)));
        endBtn.setText("Until  " + fmt(NudgeScheduler.endMin(this)));
        StringBuilder s = new StringBuilder();
        if (NudgeScheduler.isEnabled(this)) {
            long at = next != null ? next : NudgeScheduler.nextTriggerMillis(this);
            s.append("On. Next nudge around ")
             .append(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(at)));
        } else {
            s.append("Off. Flip the switch to start.");
        }
        s.append("\nNudges today: ").append(NudgeScheduler.todayCount(this));
        status.setText(s.toString());
    }

    private String fmt(int minutes) {
        return String.format(Locale.getDefault(), "%02d:%02d", minutes / 60, minutes % 60);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Notifications are off, so nudges can't appear.",
                    Toast.LENGTH_LONG).show();
        }
    }
}
