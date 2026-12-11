package com.snacknudge.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.util.TypedValue;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** One-screen profile + goal setup. */
final class Setup {
    private Setup() {}

    static void show(Activity a, Runnable done) {
        SharedPreferences p = Goals.p(a);
        Db db = Db.get(a);
        int pad = dp(a, 24);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, dp(a, 4), pad, dp(a, 8));

        RadioGroup sex = group(a, new String[]{"Male", "Female"},
                "f".equals(p.getString(Goals.SEX, "m")) ? 1 : 0, true);
        EditText age = num(a, "Age", p.getInt(Goals.AGE, 0), false);
        EditText height = num(a, "Height (cm)", p.getInt(Goals.HEIGHT, 0), false);
        Double latest = db.latestWeight();
        EditText weight = num(a, "Current weight (kg)", latest == null ? 0 : latest, true);
        RadioGroup activity = group(a, new String[]{"Mostly sitting", "Lightly active (walks, some exercise)",
                "Active (exercise most days)"}, p.getInt(Goals.ACTIVITY, 0), false);
        EditText goal = num(a, "Goal weight (kg)", Goals.goalKg(a), true);
        float pace = Goals.pace(a);
        RadioGroup paceG = group(a, new String[]{"Gentle · 0.25 kg a week", "Steady · 0.5 kg a week",
                "Faster · 0.75 kg a week"}, pace < 0.4f ? 0 : pace < 0.6f ? 1 : 2, false);

        box.addView(label(a, "You"));
        box.addView(sex);
        box.addView(age);
        box.addView(height);
        box.addView(weight);
        box.addView(label(a, "How active are you?"));
        box.addView(activity);
        box.addView(label(a, "Goal"));
        box.addView(goal);
        box.addView(paceG);

        ScrollView sv = new ScrollView(a);
        sv.addView(box);

        new AlertDialog.Builder(a)
                .setTitle("Your goal")
                .setView(sv)
                .setPositiveButton("Save", (d, w) -> {
                    int ag = intOf(age), h = intOf(height);
                    double kg = dblOf(weight), gk = dblOf(goal);
                    if (ag < 14 || ag > 100 || h < 120 || h > 230 || kg < 30 || kg > 300) {
                        Toast.makeText(a, "Check your age, height and weight", Toast.LENGTH_LONG).show();
                        return;
                    }
                    float[] paces = {0.25f, 0.5f, 0.75f};
                    p.edit().putString(Goals.SEX, index(sex) == 1 ? "f" : "m")
                            .putInt(Goals.AGE, ag).putInt(Goals.HEIGHT, h)
                            .putInt(Goals.ACTIVITY, index(activity))
                            .putFloat(Goals.GOAL, gk > 0 ? (float) gk : 0f)
                            .putFloat(Goals.PACE, paces[index(paceG)]).apply();
                    if (latest == null || Math.abs(latest - kg) > 0.05) db.setWeight(Days.today(), kg);
                    Toast.makeText(a, String.format(Locale.getDefault(), "Daily target: %,d kcal · %d g protein",
                            Goals.targetKcal(a), Goals.targetProtein(a)), Toast.LENGTH_LONG).show();
                    done.run();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static TextView label(Activity a, String s) {
        TextView t = new TextView(a);
        t.setText(s.toUpperCase(Locale.getDefault()));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t.setLetterSpacing(0.2f);
        t.setTextColor(a.getColor(R.color.ink_soft));
        t.setPadding(0, dp(a, 18), 0, dp(a, 4));
        return t;
    }

    private static EditText num(Activity a, String hint, double value, boolean decimal) {
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setHint(hint);
        if (value > 0) e.setText(decimal ? String.format(Locale.US, "%.1f", value) : String.valueOf((int) value));
        return e;
    }

    private static RadioGroup group(Activity a, String[] options, int checked, boolean horizontal) {
        RadioGroup g = new RadioGroup(a);
        g.setOrientation(horizontal ? RadioGroup.HORIZONTAL : RadioGroup.VERTICAL);
        for (int i = 0; i < options.length; i++) {
            RadioButton b = new RadioButton(a);
            b.setText(options[i]);
            b.setId(1000 + i);
            g.addView(b);
        }
        g.check(1000 + checked);
        return g;
    }

    private static int index(RadioGroup g) { return Math.max(0, g.getCheckedRadioButtonId() - 1000); }

    private static int intOf(EditText e) {
        try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return 0; }
    }

    private static double dblOf(EditText e) {
        try { return Double.parseDouble(e.getText().toString().trim().replace(',', '.')); } catch (Exception x) { return 0; }
    }

    private static int dp(Activity a, int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }
}
