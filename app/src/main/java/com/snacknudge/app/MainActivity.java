package com.snacknudge.app;

import android.Manifest;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int[] INTERVALS = {15, 30, 45, 60, 90};

    private TextView toggle, statusLabel, count, countCaption, next, startTime, endTime;
    private ImageView statusDot;
    private LinearLayout chips;
    private Journal journal;
    private Progress progress;
    private View[] pages, tabs;
    private int currentTab;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        NudgeScheduler.ensureChannel(this);

        java.util.List<String> perms = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) perms.add(Manifest.permission.POST_NOTIFICATIONS);
        if (Build.VERSION.SDK_INT >= 29 && StepTracker.hasSensor(this)
                && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED) perms.add(Manifest.permission.ACTIVITY_RECOGNITION);
        if (!perms.isEmpty()) requestPermissions(perms.toArray(new String[0]), 1);
        WeeklyReview.schedule(this);

        toggle = findViewById(R.id.toggle);
        statusLabel = findViewById(R.id.status_label);
        statusDot = findViewById(R.id.status_dot);
        count = findViewById(R.id.count);
        countCaption = findViewById(R.id.count_caption);
        next = findViewById(R.id.next);
        startTime = findViewById(R.id.start_time);
        endTime = findViewById(R.id.end_time);
        chips = findViewById(R.id.chips);

        // "Hungry, / or habit?" with the last word in italic tomato
        String h = "Hungry,\nor habit?";
        SpannableString s = new SpannableString(h);
        int from = h.indexOf("habit?");
        s.setSpan(new StyleSpan(Typeface.ITALIC), from, h.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(getColor(R.color.accent)), from, h.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ((TextView) findViewById(R.id.headline)).setText(s);

        buildChips();

        toggle.setOnClickListener(v -> {
            haptic(v);
            boolean on = !NudgeScheduler.isEnabled(this);
            NudgeScheduler.prefs(this).edit().putBoolean(NudgeScheduler.KEY_ENABLED, on).apply();
            bounce(v);
            reschedule();
        });

        findViewById(R.id.start_card).setOnClickListener(v -> {
            haptic(v);
            pickTime(NudgeScheduler.KEY_START, NudgeScheduler.startMin(this));
        });
        findViewById(R.id.end_card).setOnClickListener(v -> {
            haptic(v);
            pickTime(NudgeScheduler.KEY_END, NudgeScheduler.endMin(this));
        });
        findViewById(R.id.test).setOnClickListener(v -> {
            haptic(v);
            v.setEnabled(false);
            new Thread(() -> {
                NudgeScheduler.showNudge(getApplicationContext());
                runOnUiThread(() -> {
                    v.setEnabled(true);
                    refresh(null);
                    bounce(count);
                });
            }).start();
        });

        refresh(null);

        journal = new Journal(this);
        progress = new Progress(this, journal::refresh);
        pages = new View[]{findViewById(R.id.page_pause), findViewById(R.id.page_journal),
                findViewById(R.id.page_progress)};
        tabs = new View[]{findViewById(R.id.tab_pause), findViewById(R.id.tab_journal),
                findViewById(R.id.tab_progress)};
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            tabs[i].setOnClickListener(v -> { haptic(v); showTab(idx); });
        }
        int start = getIntent().getIntExtra("tab", 0);
        if (savedInstanceState != null) start = savedInstanceState.getInt("tab", start);
        showTab(start);
    }

    private void showTab(int t) {
        currentTab = t;
        for (int i = 0; i < pages.length; i++) {
            tabs[i].setSelected(i == t);
            if (i != t) pages[i].setVisibility(View.GONE);
        }
        View show = pages[t];
        if (show.getVisibility() != View.VISIBLE) {
            show.setAlpha(0f);
            show.setTranslationY(dp(12));
            show.setVisibility(View.VISIBLE);
            show.animate().alpha(1f).translationY(0).setDuration(220).start();
        }
        if (t == 1) journal.refreshSteps();
        else if (t == 2) progress.refresh();
        else refresh(null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", currentTab);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        journal.onActivityResult(req, res, data);
        progress.onActivityResult(req, res, data);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(null);
        if (journal != null) journal.refreshSteps();
        if (progress != null) progress.refresh();
    }

    private void buildChips() {
        chips.removeAllViews();
        int gap = dp(8);
        for (int i = 0; i < INTERVALS.length; i++) {
            final int minutes = INTERVALS[i];
            TextView chip = new TextView(this);
            chip.setText(String.valueOf(minutes));
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            chip.setTextColor(getColorStateList(R.color.chip_text));
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setTag(minutes);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) lp.setMarginStart(gap);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                haptic(v);
                NudgeScheduler.prefs(this).edit()
                        .putInt(NudgeScheduler.KEY_INTERVAL, minutes).apply();
                bounce(v);
                reschedule();
            });
            chips.addView(chip);
        }
    }

    private void pickTime(String key, int current) {
        new TimePickerDialog(this, (view, h, m) -> {
            NudgeScheduler.prefs(this).edit().putInt(key, h * 60 + m).apply();
            reschedule();
        }, current / 60, current % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private void reschedule() {
        Long nextAt = null;
        if (NudgeScheduler.isEnabled(this)) {
            nextAt = NudgeScheduler.scheduleNext(this);
        } else {
            NudgeScheduler.cancel(this);
        }
        refresh(nextAt);
    }

    private void refresh(Long nextAt) {
        boolean on = NudgeScheduler.isEnabled(this);

        statusLabel.setText(on ? "On" : "Paused");
        statusDot.setAlpha(on ? 1f : 0.25f);

        toggle.setSelected(on);
        toggle.setText(on ? "Pause nudges" : "Start nudging");

        int c = NudgeScheduler.todayCount(this);
        count.setText(String.format(Locale.getDefault(), "%02d", c));
        countCaption.setText(c == 1 ? "check-in so far" : "check-ins so far");

        if (on) {
            long at = nextAt != null ? nextAt : NudgeScheduler.nextTriggerMillis(this);
            next.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(at)));
        } else {
            next.setText("—");
        }

        startTime.setText(fmt(NudgeScheduler.startMin(this)));
        endTime.setText(fmt(NudgeScheduler.endMin(this)));

        int interval = NudgeScheduler.interval(this);
        for (int i = 0; i < chips.getChildCount(); i++) {
            View chip = chips.getChildAt(i);
            chip.setSelected(((Integer) chip.getTag()) == interval);
        }
    }

    private void bounce(View v) {
        v.animate().cancel();
        v.setScaleX(0.94f);
        v.setScaleY(0.94f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(280)
                .setInterpolator(new OvershootInterpolator(3f)).start();
    }

    private void haptic(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private String fmt(int minutes) {
        return String.format(Locale.getDefault(), "%02d:%02d", minutes / 60, minutes % 60);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        for (int i = 0; i < perms.length && i < results.length; i++) {
            boolean ok = results[i] == PackageManager.PERMISSION_GRANTED;
            if (Manifest.permission.POST_NOTIFICATIONS.equals(perms[i]) && !ok) {
                Toast.makeText(this, "Notifications are off, so nudges can't appear.",
                        Toast.LENGTH_LONG).show();
            }
            if (Build.VERSION.SDK_INT >= 29
                    && Manifest.permission.ACTIVITY_RECOGNITION.equals(perms[i]) && ok) {
                journal.refreshSteps();
            }
        }
    }
}
