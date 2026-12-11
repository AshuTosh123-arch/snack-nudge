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

/** The Journal tab: daily weight, meal photos and AI calorie estimates. */
final class Journal {

    static final int REQ_CAMERA = 201;
    static final int REQ_GALLERY = 202;
    private static final String KEY_API = NudgeScheduler.KEY_API;
    private static final String KEY_PENDING = "pending_photo";
    private static final String KEY_PENDING_DAY = "pending_day";

    private final Activity a;
    private final Db db;
    private final SharedPreferences prefs;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final Calendar selected = Calendar.getInstance();

    private final TextView title, weightValue, weightDelta, weightHint, kcalTotal, platesCount, empty;
    private final WeightChart chart;
    private final LinearLayout weekStrip, mealList;

    Journal(Activity activity) {
        a = activity;
        db = Db.get(a);
        prefs = NudgeScheduler.prefs(a);

        title = a.findViewById(R.id.journal_title);
        weightValue = a.findViewById(R.id.weight_value);
        weightDelta = a.findViewById(R.id.weight_delta);
        weightHint = a.findViewById(R.id.weight_hint);
        kcalTotal = a.findViewById(R.id.kcal_total);
        platesCount = a.findViewById(R.id.plates_count);
        empty = a.findViewById(R.id.meals_empty);
        chart = a.findViewById(R.id.weight_chart);
        weekStrip = a.findViewById(R.id.week_strip);
        mealList = a.findViewById(R.id.meal_list);

        a.findViewById(R.id.weight_card).setOnClickListener(v -> { haptic(v); editWeight(); });
        a.findViewById(R.id.add_meal).setOnClickListener(v -> { haptic(v); chooseSource(); });
        a.findViewById(R.id.api_key).setOnClickListener(v -> { haptic(v); editKey(); });
    }

    // ---------- rendering ----------

    void refresh() {
        String day = key(selected);
        renderTitle();
        renderWeek();
        renderWeight(day);
        renderMeals(day);
    }

    private void renderTitle() {
        boolean today = key(selected).equals(key(Calendar.getInstance()));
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
        Calendar today = Calendar.getInstance();
        Calendar start = (Calendar) today.clone();
        start.add(Calendar.DAY_OF_MONTH, -6);
        Set<String> withData = db.daysWithData(key(start), key(today));
        String sel = key(selected);
        SimpleDateFormat letter = new SimpleDateFormat("EEEEE", Locale.getDefault());

        Calendar d = (Calendar) start.clone();
        for (int i = 0; i < 7; i++) {
            final Calendar day = (Calendar) d.clone();
            String k = key(day);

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
            d.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    private void renderWeight(String day) {
        Double w = db.weight(day);
        Double prev = db.weightBefore(day);
        weightValue.setText(w == null ? "—" : fmt1(w));
        weightHint.setText(w == null ? "Tap to log" : "");
        if (w != null && prev != null) {
            double diff = w - prev;
            weightDelta.setText(Math.abs(diff) < 0.05 ? "same as last entry"
                    : String.format(Locale.getDefault(), "%+.1f vs last entry", diff));
        } else {
            weightDelta.setText("");
        }
        chart.setData(db.recentWeights(day, 14));
    }

    private void renderMeals(String day) {
        List<Db.Meal> meals = db.meals(day);
        mealList.removeAllViews();
        int total = 0;
        boolean anyPending = false;
        for (Db.Meal m : meals) {
            total += m.kcal;
            if ("pending".equals(m.status)) anyPending = true;
            mealList.addView(mealRow(m));
        }
        kcalTotal.setText(String.format(Locale.getDefault(), "%,d", total));
        String plates = meals.size() == 1 ? "1 plate" : meals.size() + " plates";
        platesCount.setText(anyPending ? plates + " · estimating…" : plates);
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
            case "nokey": sub = time + " · add an AI key, or tap to enter kcal"; break;
            case "error": sub = time + " · couldn't estimate, tap to retry"; break;
            default: sub = time;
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

    // ---------- weight ----------

    private void editWeight() {
        String day = key(selected);
        Double cur = db.weight(day);
        if (cur == null) cur = db.weightBefore(day);
        EditText in = field(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL,
                "kg", cur == null ? "" : fmt1(cur));
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("Weight for " + new SimpleDateFormat("d MMM", Locale.getDefault())
                        .format(selected.getTime()))
                .setView(wrap(in))
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        double kg = Double.parseDouble(in.getText().toString().replace(',', '.'));
                        if (kg < 20 || kg > 400) throw new NumberFormatException();
                        db.setWeight(day, kg);
                        refresh();
                    } catch (NumberFormatException e) {
                        toast("Enter a weight in kg, like 72.4");
                    }
                })
                .setNegativeButton("Cancel", null);
        if (db.weight(day) != null) {
            b.setNeutralButton("Clear", (d, w) -> { db.deleteWeight(day); refresh(); });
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
            db.updateMeal(id, r.label, r.kcal, "done", r.items);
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
        box.addView(label);
        box.addView(kcal);

        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("Edit meal")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    int k = 0;
                    try { k = Integer.parseInt(kcal.getText().toString().trim()); }
                    catch (NumberFormatException ignored) {}
                    String l = label.getText().toString().trim();
                    db.updateMeal(m.id, l.isEmpty() ? "Meal" : l, Math.max(0, k), "manual", null);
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

    private void editKey() {
        EditText in = field(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                "sk-ant-…", prefs.getString(KEY_API, ""));
        LinearLayout box = wrap(in);
        TextView note = new TextView(a);
        note.setText("Calorie estimates come from Claude. Each meal photo is sent to Anthropic's API "
                + "with your own key (create one at console.anthropic.com). Photos otherwise stay "
                + "on this phone. Estimates are rough, so tap a meal to correct it.");
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setTextColor(a.getColor(R.color.ink_soft));
        note.setLineSpacing(0, 1.3f);
        note.setPadding(0, dp(12), 0, 0);
        box.addView(note);
        new AlertDialog.Builder(a)
                .setTitle("AI calorie estimates")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.edit().putString(KEY_API, in.getText().toString().trim()).apply();
                    toast(in.getText().toString().trim().isEmpty() ? "Key removed" : "Key saved");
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

    private String key(Calendar c) { return keyFmt.format(c.getTime()); }

    private String fmt1(double v) { return String.format(Locale.getDefault(), "%.1f", v); }

    private int dp(int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    private void haptic(View v) { v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); }

    private void toast(String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }
}
