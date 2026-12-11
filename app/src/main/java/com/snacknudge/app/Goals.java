package com.snacknudge.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Profile, daily calorie and protein targets (Mifflin-St Jeor). */
final class Goals {
    static final String SEX = "g_sex";          // "m" or "f"
    static final String AGE = "g_age";
    static final String HEIGHT = "g_height";    // cm
    static final String ACTIVITY = "g_activity"; // 0 sitting, 1 light, 2 active
    static final String GOAL = "g_goal";        // kg (float)
    static final String PACE = "g_pace";        // kg per week (float)
    static final String STEP_GOAL = "g_steps";

    static final float[] ACTIVITY_FACTOR = {1.2f, 1.375f, 1.55f};

    private Goals() {}

    static SharedPreferences p(Context c) { return NudgeScheduler.prefs(c); }

    static boolean hasProfile(Context c) { return p(c).getInt(AGE, 0) > 0; }

    static int stepGoal(Context c) { return p(c).getInt(STEP_GOAL, 8000); }

    static float goalKg(Context c) { return p(c).getFloat(GOAL, 0f); }

    static float pace(Context c) { return p(c).getFloat(PACE, 0.5f); }

    /** Current body weight to base targets on: 7-day average, else latest entry. */
    static Double currentKg(Context c) {
        Double avg = Stats.avg7(Db.get(c), Days.today());
        return avg != null ? avg : Db.get(c).latestWeight();
    }

    static int maintenance(Context c) {
        Double w = currentKg(c);
        if (w == null || !hasProfile(c)) return 0;
        SharedPreferences p = p(c);
        double bmr = 10 * w + 6.25 * p.getInt(HEIGHT, 170) - 5 * p.getInt(AGE, 30)
                + ("f".equals(p.getString(SEX, "m")) ? -161 : 5);
        return (int) Math.round(bmr * ACTIVITY_FACTOR[Math.max(0, Math.min(2, p.getInt(ACTIVITY, 0)))]);
    }

    /** Daily calorie target, rounded to 10. Never below a safe floor. */
    static int targetKcal(Context c) {
        int tdee = maintenance(c);
        if (tdee == 0) return 0;
        double deficit = pace(c) * 7700 / 7.0;
        Double w = currentKg(c);
        float goal = goalKg(c);
        if (goal > 0 && w != null && w <= goal) deficit = 0; // at goal: maintain
        int floor = "f".equals(p(c).getString(SEX, "m")) ? 1200 : 1500;
        int t = (int) Math.max(floor, tdee - deficit);
        return Math.round(t / 10f) * 10;
    }

    /** About 1.4 g protein per kg, rounded to 5 g. */
    static int targetProtein(Context c) {
        Double w = currentKg(c);
        if (w == null || !hasProfile(c)) return 0;
        return (int) (Math.round(w * 1.4 / 5) * 5);
    }
}
