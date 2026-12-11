package com.snacknudge.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** The Progress tab: weight trend, goal, weekly numbers, Sunday review, export. */
final class Progress {
    static final int REQ_EXPORT = 301;

    private final Activity a;
    private final Db db;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextView apiKey, title, sub, avgValue, avgSub, trendHint, goalValue, goalTogo,
            goalEta, goalTargets, reviewDate, reviewText, reviewBtn;
    private final TrendChart chart;
    private final LinearLayout grid;

    Progress(Activity activity, Runnable onChange) {
        a = activity;
        db = Db.get(a);
        apiKey = a.findViewById(R.id.api_key);
        title = a.findViewById(R.id.progress_title);
        sub = a.findViewById(R.id.progress_sub);
        avgValue = a.findViewById(R.id.avg_value);
        avgSub = a.findViewById(R.id.avg_sub);
        trendHint = a.findViewById(R.id.trend_hint);
        goalValue = a.findViewById(R.id.goal_value);
        goalTogo = a.findViewById(R.id.goal_togo);
        goalEta = a.findViewById(R.id.goal_eta);
        goalTargets = a.findViewById(R.id.goal_targets);
        reviewDate = a.findViewById(R.id.review_date);
        reviewText = a.findViewById(R.id.review_text);
        reviewBtn = a.findViewById(R.id.review_btn);
        chart = a.findViewById(R.id.trend_chart);
        grid = a.findViewById(R.id.stats_grid);

        Runnable changed = () -> { refresh(); onChange.run(); };
        apiKey.setOnClickListener(v -> { haptic(v); Journal.editKey(a); main.postDelayed(this::refresh, 500); });
        a.findViewById(R.id.trend_card).setOnClickListener(v -> {
            haptic(v);
            Journal.editWeight(a, Days.today(), changed);
        });
        a.findViewById(R.id.goal_card).setOnClickListener(v -> { haptic(v); Setup.show(a, changed); });
        reviewBtn.setOnClickListener(v -> { haptic(v); writeReview(); });
        a.findViewById(R.id.export_btn).setOnClickListener(v -> { haptic(v); export(); });
    }

    void refresh() {
        String today = Days.today();
        apiKey.setText(NudgeScheduler.prefs(a).getString(NudgeScheduler.KEY_API, "").isEmpty()
                ? "Add AI key" : "AI key ✓");

        Double avg = Stats.avg7(db, today);
        if (avg == null) avg = db.latestWeight();
        Double rate = Stats.weeklyRate(db, today);
        Db.Weight first = db.firstWeight();

        // Headline
        if (first != null && avg != null && Days.between(first.day, today) >= 3
                && Math.abs(avg - first.kg) >= 0.1) {
            double d = avg - first.kg;
            setTitle(d < 0 ? "Down" : "Up", String.format(Locale.getDefault(), "%.1f kg.", Math.abs(d)));
            sub.setText("since " + new SimpleDateFormat("d MMM", Locale.getDefault())
                    .format(Days.parse(first.day).getTime()) + ", going by your 7-day average");
        } else {
            setTitle("Your", "progress.");
            sub.setText("Weigh in most mornings. Your trend shows up after a few days.");
        }

        // Trend card
        Double todayKg = db.weight(today);
        trendHint.setText(todayKg == null ? "Log today" : "");
        avgValue.setText(avg == null ? "—" : String.format(Locale.getDefault(), "%.1f", avg));
        String r;
        if (rate == null) r = "trend needs a week of weigh-ins";
        else if (rate < -0.05) r = String.format(Locale.getDefault(), "losing %.2f kg a week", -rate);
        else if (rate > 0.05) r = String.format(Locale.getDefault(), "gaining %.2f kg a week", rate);
        else r = "holding steady";
        avgSub.setText(todayKg == null ? capital(r)
                : String.format(Locale.getDefault(), "Today %.1f · %s", todayKg, r));
        chart.setData(db, today, Goals.goalKg(a));

        // Goal card
        float goal = Goals.goalKg(a);
        if (!Goals.hasProfile(a)) {
            goalValue.setText("—");
            goalTogo.setText("");
            goalEta.setText("Set your goal to get a daily calorie and protein target.");
            goalTargets.setText("Tap to set up  →");
        } else {
            goalValue.setText(goal > 0 ? String.format(Locale.getDefault(), "%.1f", goal) : "—");
            if (goal > 0 && avg != null) {
                double togo = avg - goal;
                if (togo <= 0.05) {
                    goalTogo.setText("Reached.");
                    goalEta.setText("Targets now hold your weight steady.");
                } else {
                    goalTogo.setText(String.format(Locale.getDefault(), "%.1f kg to go", togo));
                    double perWeek = rate != null && rate < -0.05 ? -rate : Goals.pace(a);
                    int weeks = (int) Math.ceil(togo / perWeek);
                    Calendar eta = Calendar.getInstance();
                    eta.add(Calendar.DAY_OF_MONTH, weeks * 7);
                    goalEta.setText(String.format(Locale.getDefault(), "%s, about %d weeks · around %s",
                            rate != null && rate < -0.05 ? "At your current pace" : "On plan",
                            weeks, new SimpleDateFormat("MMMM", Locale.getDefault()).format(eta.getTime())));
                }
            } else {
                goalTogo.setText("");
                goalEta.setText("Add a goal weight to see how far you have to go.");
            }
            goalTargets.setText(String.format(Locale.getDefault(),
                    "Daily target  %,d kcal  ·  %d g protein", Goals.targetKcal(a), Goals.targetProtein(a)));
        }

        renderStats(today);
        renderReview();
    }

    private void setTitle(String first, String second) {
        String all = first + "\n" + second;
        SpannableString s = new SpannableString(all);
        int from = first.length() + 1;
        s.setSpan(new StyleSpan(Typeface.ITALIC), from, all.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(a.getColor(R.color.accent)), from, all.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(s);
    }

    private void renderStats(String today) {
        WeeklyReview.Numbers n = WeeklyReview.numbers(a);
        grid.removeAllViews();
        String kcalSub = n.targetKcal > 0
                ? String.format(Locale.getDefault(), "avg kcal · target %,d", n.targetKcal) : "avg kcal a day";
        addRow(stat(n.daysLogged > 0 ? String.format(Locale.getDefault(), "%,d", n.avgKcal) : "—", kcalSub,
                        n.targetKcal > 0 && n.daysLogged > 0 && n.avgKcal > n.targetKcal),
                stat(String.valueOf(n.cravings), "cravings beaten", false));
        addRow(stat(n.workouts + "/7", "workout days", false),
                stat(n.avgSteps > 0 ? String.format(Locale.getDefault(), "%,d", n.avgSteps) : "—",
                        "avg steps", false));
    }

    private void addRow(View left, View right) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginEnd(dp(6));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rp.setMarginStart(dp(6));
        row.addView(left, lp);
        row.addView(right, rp);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (grid.getChildCount() > 0) rowLp.topMargin = dp(12);
        grid.addView(row, rowLp);
    }

    private View stat(String value, String label, boolean warn) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card_sand);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        TextView v = new TextView(a);
        v.setText(value);
        v.setTypeface(Typeface.SERIF);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        v.setTextColor(a.getColor(warn ? R.color.accent : R.color.ink));
        card.addView(v);
        TextView l = new TextView(a);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        l.setTextColor(a.getColor(R.color.ink_soft));
        card.addView(l);
        return card;
    }

    private void renderReview() {
        String[] r = db.latestReview();
        if (r == null) {
            reviewDate.setText("");
            reviewText.setText("Your first review lands on Sunday evening. Or get one right now.");
            reviewBtn.setText("Write it now  →");
        } else {
            reviewDate.setText(new SimpleDateFormat("EEE d MMM", Locale.getDefault())
                    .format(Days.parse(r[0]).getTime()));
            reviewText.setText(r[1]);
            reviewBtn.setText("Rewrite with this week's numbers  →");
        }
        reviewBtn.setEnabled(true);
    }

    private void writeReview() {
        reviewBtn.setEnabled(false);
        reviewBtn.setText("Writing…");
        new Thread(() -> {
            WeeklyReview.write(a.getApplicationContext());
            main.post(this::renderReview);
        }).start();
    }

    private void export() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE, "snack-nudge-" + Days.today() + ".csv");
        try {
            a.startActivityForResult(i, REQ_EXPORT);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "No file app available", Toast.LENGTH_LONG).show();
        }
    }

    void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_EXPORT || res != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            String msg;
            try {
                int rows = Exporter.write(a.getApplicationContext(), uri);
                msg = String.format(Locale.getDefault(), "Exported %,d rows", rows);
            } catch (Exception e) {
                msg = "Export failed: " + e.getMessage();
            }
            String m = msg;
            main.post(() -> Toast.makeText(a, m, Toast.LENGTH_LONG).show());
        }).start();
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private int dp(int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    private void haptic(View v) { v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); }
}
