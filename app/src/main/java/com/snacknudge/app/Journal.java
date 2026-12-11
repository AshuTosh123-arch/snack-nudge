package com.snacknudge.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The Today tab: calorie budget, protein, wins, steps, weigh-in and meal photos. */
final class Journal {

    static final int REQ_CAMERA = 201;
    static final int REQ_GALLERY = 202;
    static final int REQ_STEPS = 203;
    private static final String KEY_API = NudgeScheduler.KEY_API;
    private static final String KEY_PENDING = "pending_photo";
    private static final String KEY_PENDING_DAY = "pending_day";

    private final Activity a;
    private final Db db;
    private final SharedPreferences prefs;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Calendar selected = Calendar.getInstance();

    private final TextView title, streak, budgetLabel, budgetOf, budgetValue, eaten, protein,
            cravingCount, workoutLabel, workoutValue, workoutSub, stepsValue, stepsSub,
            weighinText, weighinEnd, empty;
    private final MeterView budgetBar, proteinBar, stepsBar;
    private final View workoutCard;
    private final LinearLayout weekStrip, mealList;

    Journal(Activity activity) {
        a = activity;
        db = Db.get(a);
        prefs = NudgeScheduler.prefs(a);

        title = a.findViewById(R.id.journal_title);
        streak = a.findViewById(R.id.streak_chip);
        budgetLabel = a.findViewById(R.id.budget_label);
        budgetOf = a.findViewById(R.id.budget_of);
        budgetValue = a.findViewById(R.id.budget_value);
        eaten = a.findViewById(R.id.eaten_value);
        protein = a.findViewById(R.id.protein_value);
        budgetBar = a.findViewById(R.id.budget_bar);
        proteinBar = a.findViewById(R.id.protein_bar);
        cravingCount = a.findViewById(R.id.craving_count);
        workoutCard = a.findViewById(R.id.workout_card);
        workoutLabel = a.findViewById(R.id.workout_label);
        workoutValue = a.findViewById(R.id.workout_value);
        workoutSub = a.findViewById(R.id.workout_sub);
        stepsValue = a.findViewById(R.id.steps_value);
        stepsSub = a.findViewById(R.id.steps_sub);
        stepsBar = a.findViewById(R.id.steps_bar);
        weighinText = a.findViewById(R.id.weighin_text);
        weighinEnd = a.findViewById(R.id.weighin_end);
        empty = a.findViewById(R.id.meals_empty);
        weekStrip = a.findViewById(R.id.week_strip);
        mealList = a.findViewById(R.id.meal_list);

        int cream = a.getColor(R.color.cream), ink = a.getColor(R.color.ink),
                accent = a.getColor(R.color.accent);
        budgetBar.setColors(0x26F4EFE6, cream, accent, ink);
        proteinBar.setColors(0x26F4EFE6, accent, accent, ink);
        stepsBar.setColors(0x1F1B1B18, ink, accent, ink);

        a.findViewById(R.id.budget_card).setOnClickListener(v -> {
            haptic(v);
            if (!Goals.hasProfile(a)) Setup.show(a, this::refresh);
        });
        View craving = a.findViewById(R.id.craving_card);
        craving.setOnClickListener(v -> {
            haptic(v);
            db.addWin(key(selected), Db.WIN_CRAVING);
            refresh();
            bounce(cravingCount);
        });
        craving.setOnLongClickListener(v -> {
            haptic(v);
            db.removeLastWin(key(selected), Db.WIN_CRAVING);
            refresh();
            return true;
        });
        a.findViewById(R.id.craving_plus).setOnClickListener(v -> craving.performClick());
        workoutCard.setOnClickListener(v -> {
            haptic(v);
            String d = key(selected);
            if (db.winDays(d, d, Db.WIN_WORKOUT) > 0) db.removeLastWin(d, Db.WIN_WORKOUT);
            else db.addWin(d, Db.WIN_WORKOUT);
            refresh();
            bounce(workoutCard);
        });
        a.findViewById(R.id.steps_card).setOnClickListener(v -> { haptic(v); stepsTapped(); });
        a.findViewById(R.id.weighin_row).setOnClickListener(v -> {
            haptic(v);
            editWeight(a, key(selected), this::refresh);
        });
        a.findViewById(R.id.add_meal).setOnClickListener(v -> { haptic(v); chooseSource(); });
    }

    // ---------- rendering ----------

    void refresh() {
        String day = key(selected);
        renderTitle();
        renderWeek();
        renderBudget(day);
        renderWins(day);
        renderSteps(day);
        renderWeighin(day);
        renderMeals(day);
        int s = db.streak(Days.today());
        streak.setText(s + "-day streak");
        streak.setVisibility(s >= 2 ? View.VISIBLE : View.INVISIBLE);
    }

    /** Re-reads the step counter, then refreshes. */
    void refreshSteps() {
        exec.execute(() -> {
            StepTracker.readBlocking(a);
            main.post(this::refresh);
        });
    }

    private void renderTitle() {
        boolean today = key(selected).equals(Days.today());
        String first = today ? "Today," : new SimpleDateFormat("EEEE,", Locale.getDefault())
                .format(selected.getTime());
        String second = new SimpleDateFormat("d MMMM", Locale.getDefault()).format(selected.getTime());
        String all = first + "\n" + second;
        SpannableString s = new SpannableString(all);
        int from = first.length() + 1;
        s.setSpan(new StyleSpan(Typeface.ITALIC), from, all.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(a.getColor(R.color.accent)), from, all.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(s);
    }

    private void renderWeek() {
        weekStrip.removeAllViews();
        String today = Days.today();
        String start = Days.plus(today, -6);
        Set<String> withData = db.daysWithData(start, today);
        String sel = key(selected);
        SimpleDateFormat letter = new SimpleDateFormat("EEEEE", Locale.getDefault());

        for (int i = 0; i < 7; i++) {
            final String k = Days.plus(start, i);
            final Calendar day = Days.parse(k);

            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView l = new TextView(a);
            l.setText(letter.format(day.getTime()));
            l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            l.setLetterSpacing(0.2f);
            l.setTextColor(a.getColor(R.color.ink_soft));
            cell.addView(l);

            TextView n = new TextView(a);
            n.setText(String.valueOf(day.get(Calendar.DAY_OF_MONTH)));
            n.setGravity(Gravity.CENTER);
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            n.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            n.setTextColor(a.getColorStateList(R.color.chip_text));
            n.setBackgroundResource(R.drawable.bg_chip);
            n.setSelected(k.equals(sel));
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(dp(40), dp(40));
            np.topMargin = dp(6);
            n.setLayoutParams(np);
            cell.addView(n);

            View dot = new View(a);
            dot.setBackgroundResource(R.drawable.dot);
            LinearLayout.LayoutParams dpp = new LinearLayout.LayoutParams(dp(5), dp(5));
            dpp.topMargin = dp(6);
            dot.setLayoutParams(dpp);
            dot.setVisibility(withData.contains(k) ? View.VISIBLE : View.INVISIBLE);
            cell.addView(dot);

            cell.setOnClickListener(v -> {
                haptic(v);
                selected.setTimeInMillis(day.getTimeInMillis());
                refresh();
            });
            weekStrip.addView(cell);
        }
    }

    private void renderBudget(String day) {
        int[] t = db.totals(day);
        int target = Goals.targetKcal(a), pTarget = Goals.targetProtein(a);
        eaten.setText(String.format(Locale.getDefault(), "%,d kcal", t[0]));
        if (target > 0) {
            int left = target - t[0];
            budgetLabel.setText(left >= 0 ? "Left for today" : "Over today");
            budgetOf.setText(String.format(Locale.getDefault(), "of %,d", target));
            budgetValue.setText(String.format(Locale.getDefault(), "%,d", Math.abs(left)));
            budgetValue.setTextColor(a.getColor(left >= 0 ? R.color.cream : R.color.accent));
            budgetBar.setVisibility(View.VISIBLE);
            budgetBar.setProgress(t[0] / (float) target);
            protein.setText(String.format(Locale.getDefault(), "%d / %d g", t[1], pTarget));
            proteinBar.setVisibility(View.VISIBLE);
            proteinBar.setProgress(Math.min(1f, pTarget > 0 ? t[1] / (float) pTarget : 0));
        } else {
            budgetLabel.setText("Eaten so far");
            budgetOf.setText("Set a target  →");
            budgetValue.setText(String.format(Locale.getDefault(), "%,d", t[0]));
            budgetValue.setTextColor(a.getColor(R.color.cream));
            budgetBar.setVisibility(View.GONE);
            protein.setText(t[1] + " g");
            proteinBar.setVisibility(View.GONE);
        }
    }

    private void renderWins(String day) {
        cravingCount.setText(String.valueOf(db.winCount(day, day, Db.WIN_CRAVING)));
        boolean done = db.winDays(day, day, Db.WIN_WORKOUT) > 0;
        workoutCard.setSelected(done);
        int fg = a.getColor(done ? R.color.cream : R.color.ink);
        workoutLabel.setTextColor(a.getColor(done ? R.color.cream_dim : R.color.ink_soft));
        workoutValue.setTextColor(done ? a.getColor(R.color.accent) : fg);
        workoutValue.setText(done ? "Done." : "Not yet");
        workoutSub.setTextColor(a.getColor(done ? R.color.cream_dim : R.color.ink_soft));
        workoutSub.setText(done ? "Tap to undo" : "Tap when you've moved");
    }

    private void renderSteps(String day) {
        int goal = Goals.stepGoal(a);
        if (!StepTracker.hasSensor(a)) {
            stepsValue.setText("—");
            stepsSub.setText("No step sensor on this phone");
            stepsBar.setProgress(0);
            return;
        }
        if (!StepTracker.hasPermission(a)) {
            stepsValue.setText("—");
            stepsSub.setText("Tap to turn on");
            stepsBar.setProgress(0);
            return;
        }
        Integer s = db.steps(day);
        int steps = s == null ? 0 : s;
        stepsValue.setText(String.format(Locale.getDefault(), "%,d", steps));
        stepsSub.setText(String.format(Locale.getDefault(), "of %,d", goal));
        stepsBar.setProgress(steps / (float) goal);
    }

    private void renderWeighin(String day) {
        Double w = db.weight(day);
        if (w == null) {
            weighinText.setText(key(selected).equals(Days.today()) ? "Log today's weight" : "Log weight for this day");
            weighinEnd.setText("→");
        } else {
            weighinText.setText("Weighed in");
            weighinEnd.setText(String.format(Locale.getDefault(), "%.1f kg", w));
        }
    }

    private void renderMeals(String day) {
        List<Db.Meal> meals = db.meals(day);
        mealList.removeAllViews();
        for (Db.Meal m : meals) mealList.addView(mealRow(m));
        empty.setVisibility(meals.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private View mealRow(Db.Meal m) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setForeground(a.getDrawable(tv.resourceId));

        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundResource(R.drawable.bg_thumb);
        img.setClipToOutline(true);
        Bitmap bm = Photos.decode(new File(Photos.dir(a), m.photo), dp(76));
        if (bm != null) img.setImageBitmap(bm);
        row.addView(img, new LinearLayout.LayoutParams(dp(76), dp(76)));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cp.setMarginStart(dp(16));
        row.addView(col, cp);

        TextView name = new TextView(a);
        name.setText(m.label == null ? "Meal" : m.label);
        name.setTypeface(Typeface.SERIF);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        name.setTextColor(a.getColor(R.color.ink));
        col.addView(name);

        String time = android.text.format.DateFormat.getTimeFormat(a).format(m.ts);
        String sub;
        switch (m.status == null ? "" : m.status) {
            case "pending": sub = time + " · estimating…"; break;
            case "nokey": sub = time + " · add an AI key, or tap to enter"; break;
            case "error": sub = time + " · couldn't estimate, tap to retry"; break;
            default: sub = time + (m.protein > 0 ? " · " + m.protein + " g protein" : "");
        }
        TextView meta = new TextView(a);
        meta.setText(sub);
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        meta.setTextColor(a.getColor(R.color.ink_soft));
        col.addView(meta);

        TextView kcal = new TextView(a);
        kcal.setText(m.kcal > 0 ? String.valueOf(m.kcal) : "–");
        kcal.setTypeface(Typeface.SERIF);
        kcal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        kcal.setTextColor(a.getColor(R.color.accent));
        row.addView(kcal);

        row.setOnClickListener(v -> { haptic(v); editMeal(m); });
        return row;
    }

    // ---------- steps ----------

    private void stepsTapped() {
        if (!StepTracker.hasSensor(a)) {
            toast("This phone doesn't have a step counter");
            return;
        }
        if (!StepTracker.hasPermission(a) && Build.VERSION.SDK_INT >= 29) {
            a.requestPermissions(new String[]{android.Manifest.permission.ACTIVITY_RECOGNITION}, REQ_STEPS);
            return;
        }
        final int[] goals = {6000, 8000, 10000, 12000};
        String[] labels = new String[goals.length];
        for (int i = 0; i < goals.length; i++) labels[i] = String.format(Locale.getDefault(), "%,d steps", goals[i]);
        new AlertDialog.Builder(a)
                .setTitle("Daily step goal")
                .setItems(labels, (d, which) -> {
                    prefs.edit().putInt(Goals.STEP_GOAL, goals[which]).apply();
                    refresh();
                })
                .show();
    }

    // ---------- weight ----------

    static void editWeight(Activity a, String day, Runnable done) {
        Db db = Db.get(a);
        Double cur = db.weight(day);
        if (cur == null) cur = db.latestWeight();
        EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        in.setHint("kg");
        in.setText(cur == null ? "" : String.format(Locale.US, "%.1f", cur));
        in.setSelection(in.getText().length());
        LinearLayout box = new LinearLayout(a);
        box.setPadding(Math.round(24 * a.getResources().getDisplayMetrics().density), 0,
                Math.round(24 * a.getResources().getDisplayMetrics().density), 0);
        box.addView(in, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("Weight for " + new SimpleDateFormat("d MMM", Locale.getDefault())
                        .format(Days.parse(day).getTime()))
                .setMessage("Same time each day works best, ideally in the morning.")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        double kg = Double.parseDouble(in.getText().toString().replace(',', '.'));
                        if (kg < 20 || kg > 400) throw new NumberFormatException();
                        db.setWeight(day, kg);
                        done.run();
                    } catch (NumberFormatException e) {
                        Toast.makeText(a, "Enter a weight in kg, like 72.4", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null);
        if (db.weight(day) != null) {
            b.setNeutralButton("Clear", (d, w) -> { db.deleteWeight(day); done.run(); });
        }
        b.show();
    }

    // ---------- meals ----------

    private void chooseSource() {
        new AlertDialog.Builder(a)
                .setTitle("Add a meal")
                .setItems(new String[]{"Take a photo", "Choose from gallery"}, (d, which) -> {
                    if (which == 0) openCamera(); else openGallery();
                })
                .show();
    }

    private void openCamera() {
        File f = Photos.newFile(a);
        prefs.edit().putString(KEY_PENDING, f.getName())
                .putString(KEY_PENDING_DAY, key(selected)).apply();
        Uri uri = PhotoProvider.uriFor(a, f.getName());
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
        i.setClipData(ClipData.newRawUri("", uri));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivityForResult(i, REQ_CAMERA);
        } catch (ActivityNotFoundException e) {
            toast("No camera app found");
        }
    }

    private void openGallery() {
        prefs.edit().putString(KEY_PENDING_DAY, key(selected)).apply();
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        try {
            a.startActivityForResult(i, REQ_GALLERY);
        } catch (ActivityNotFoundException e) {
            toast("No gallery app found");
        }
    }

    void onActivityResult(int req, int res, Intent data) {
        String day = prefs.getString(KEY_PENDING_DAY, key(Calendar.getInstance()));
        if (req == REQ_CAMERA) {
            String name = prefs.getString(KEY_PENDING, null);
            prefs.edit().remove(KEY_PENDING).apply();
            if (name == null) return;
            File f = new File(Photos.dir(a), name);
            if (res != Activity.RESULT_OK || !f.exists() || f.length() == 0) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                return;
            }
            importPhoto(f, null, day);
        } else if (req == REQ_GALLERY && res == Activity.RESULT_OK && data != null
                && data.getData() != null) {
            importPhoto(Photos.newFile(a), data.getData(), day);
        }
    }

    private void importPhoto(File f, Uri source, String day) {
        exec.execute(() -> {
            try {
                if (source != null) Photos.copy(a, source, f);
                Photos.normalize(f);
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                main.post(() -> toast("Couldn't read that picture"));
                return;
            }
            long id = db.addMeal(day, System.currentTimeMillis(), f.getName());
            main.post(this::refresh);
            estimate(id, f);
        });
    }

    /** Runs on the background thread. */
    private void estimate(long id, File f) {
        String apiKey = prefs.getString(KEY_API, "");
        if (apiKey.isEmpty()) {
            db.setStatus(id, "nokey");
            main.post(this::refresh);
            return;
        }
        db.setStatus(id, "pending");
        main.post(this::refresh);
        try {
            CalorieEstimator.Result r = CalorieEstimator.estimate(f, apiKey);
            db.updateMeal(id, r.label, r.kcal, r.protein, "done", r.items);
        } catch (Exception e) {
            db.setStatus(id, "error");
            String msg = e.getMessage() == null ? "No connection" : e.getMessage();
            main.post(() -> toast("Calorie estimate failed: " + msg));
        }
        main.post(this::refresh);
    }

    private void editMeal(Db.Meal m) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);

        if (m.items != null && !m.items.isEmpty()) {
            TextView items = new TextView(a);
            items.setText(m.items);
            items.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            items.setTextColor(a.getColor(R.color.ink_soft));
            items.setLineSpacing(0, 1.3f);
            items.setPadding(0, 0, 0, dp(12));
            box.addView(items);
        }
        EditText label = field(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                "What was it?", m.label == null ? "" : m.label);
        EditText kcal = field(InputType.TYPE_CLASS_NUMBER, "Calories (kcal)",
                m.kcal > 0 ? String.valueOf(m.kcal) : "");
        EditText protein = field(InputType.TYPE_CLASS_NUMBER, "Protein (g)",
                m.protein > 0 ? String.valueOf(m.protein) : "");
        box.addView(label);
        box.addView(kcal);
        box.addView(protein);

        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("Edit meal")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    int k = parse(kcal), pr = parse(protein);
                    String l = label.getText().toString().trim();
                    db.updateMeal(m.id, l.isEmpty() ? "Meal" : l, k, pr, "manual", null);
                    refresh();
                })
                .setNegativeButton("Delete", (d, w) -> new AlertDialog.Builder(a)
                        .setMessage("Delete this meal and its photo?")
                        .setPositiveButton("Delete", (d2, w2) -> {
                            db.deleteMeal(m.id);
                            //noinspection ResultOfMethodCallIgnored
                            new File(Photos.dir(a), m.photo).delete();
                            refresh();
                        })
                        .setNegativeButton("Keep", null)
                        .show());
        if (!prefs.getString(KEY_API, "").isEmpty()) {
            b.setNeutralButton("Re-estimate", (d, w) ->
                    exec.execute(() -> estimate(m.id, new File(Photos.dir(a), m.photo))));
        }
        b.show();
    }

    // ---------- API key ----------

    static void editKey(Activity a) {
        SharedPreferences prefs = NudgeScheduler.prefs(a);
        EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        in.setHint("sk-ant-…");
        in.setText(prefs.getString(KEY_API, ""));
        int pad = Math.round(24 * a.getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 3, pad, 0);
        box.addView(in);
        TextView note = new TextView(a);
        note.setText("Calorie estimates come from Claude. Each meal photo is sent to Anthropic's API "
                + "with your own key (create one at console.anthropic.com). Photos otherwise stay "
                + "on this phone. Estimates are rough, so tap a meal to correct it.");
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setTextColor(a.getColor(R.color.ink_soft));
        note.setLineSpacing(0, 1.3f);
        note.setPadding(0, pad / 2, 0, 0);
        box.addView(note);
        new AlertDialog.Builder(a)
                .setTitle("AI calorie estimates")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.edit().putString(KEY_API, in.getText().toString().trim()).apply();
                    Toast.makeText(a, in.getText().toString().trim().isEmpty() ? "Key removed" : "Key saved",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- helpers ----------

    private EditText field(int type, String hint, String value) {
        EditText e = new EditText(a);
        e.setInputType(type);
        e.setHint(hint);
        e.setText(value);
        e.setSelection(e.getText().length());
        return e;
    }

    private LinearLayout wrap(View v) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(v);
        return box;
    }

    private String key(Calendar c) { return Days.key(c); }

    private int parse(EditText e) {
        try { return Math.max(0, Integer.parseInt(e.getText().toString().trim())); }
        catch (NumberFormatException x) { return 0; }
    }

    private void bounce(View v) {
        v.animate().cancel();
        v.setScaleX(0.92f);
        v.setScaleY(0.92f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(320)
                .setInterpolator(new OvershootInterpolator(3f)).start();
    }

    private int dp(int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    private void haptic(View v) { v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); }

    private void toast(String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }
}
