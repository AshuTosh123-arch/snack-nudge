package com.snacknudge.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** The Sunday review: last 7 days in numbers, plus one thing to try next week. */
final class WeeklyReview {
    private WeeklyReview() {}

    static void schedule(Context c) {
        Calendar t = Calendar.getInstance();
        t.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY);
        t.set(Calendar.HOUR_OF_DAY, 19);
        t.set(Calendar.MINUTE, 30);
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        while (!t.after(Calendar.getInstance())) t.add(Calendar.DAY_OF_MONTH, 7);
        PendingIntent pi = PendingIntent.getBroadcast(c, 7, new Intent(c, WeeklyReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(AlarmManager.class)
                .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), pi);
    }

    static final class Numbers {
        int daysLogged, avgKcal, avgProtein, targetKcal, targetProtein, cravings, workouts, avgSteps;
        Double avgWeight, prevAvgWeight, rate;
        int peakHour = -1;
    }

    static Numbers numbers(Context c) {
        Db db = Db.get(c);
        String today = Days.today(), from = Days.plus(today, -6);
        Numbers n = new Numbers();
        double[] a = db.dailyAverages(from, today);
        n.daysLogged = (int) a[2];
        n.avgKcal = (int) Math.round(a[0]);
        n.avgProtein = (int) Math.round(a[1]);
        n.targetKcal = Goals.targetKcal(c);
        n.targetProtein = Goals.targetProtein(c);
        n.cravings = db.winCount(from, today, Db.WIN_CRAVING);
        n.workouts = db.winDays(from, today, Db.WIN_WORKOUT);
        double[] s = db.stepAverage(from, today);
        n.avgSteps = (int) Math.round(s[0]);
        n.avgWeight = avgOf(db.weights(from, today));
        n.prevAvgWeight = avgOf(db.weights(Days.plus(today, -13), Days.plus(today, -7)));
        n.rate = Stats.weeklyRate(db, today);

        // The hour that most often has a 4th+ meal of the day, i.e. a snack.
        int[] hours = new int[24];
        String day = null;
        int count = 0;
        for (Long ts : db.mealTimes(from, today)) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(ts);
            String d = Days.key(cal);
            count = d.equals(day) ? count + 1 : 1;
            day = d;
            if (count > 3) hours[cal.get(Calendar.HOUR_OF_DAY)]++;
        }
        int best = 0;
        for (int h = 0; h < 24; h++) if (hours[h] > best) { best = hours[h]; n.peakHour = h; }
        return n;
    }

    private static Double avgOf(List<Db.Weight> w) {
        if (w.isEmpty()) return null;
        double s = 0;
        for (Db.Weight x : w) s += x.kg;
        return s / w.size();
    }

    /** Writes, saves and returns this week's review. Network if an AI key is set; call off the main thread. */
    static String write(Context c) {
        Numbers n = numbers(c);
        String text = null;
        String key = NudgeScheduler.prefs(c).getString(NudgeScheduler.KEY_API, "");
        if (!key.isEmpty()) {
            try { text = fromClaude(key, n); } catch (Exception ignored) {}
        }
        if (text == null || text.isEmpty()) text = local(n);
        Db.get(c).saveReview(Days.today(), text);
        return text;
    }

    static String local(Numbers n) {
        StringBuilder s = new StringBuilder();
        if (n.daysLogged > 0) {
            s.append(String.format(Locale.getDefault(), "You averaged %,d kcal on %d logged days", n.avgKcal, n.daysLogged));
            if (n.targetKcal > 0) s.append(String.format(Locale.getDefault(), " against a %,d target", n.targetKcal));
            s.append(String.format(Locale.getDefault(), ", with %d g protein a day. ", n.avgProtein));
        } else {
            s.append("No meals logged this week, so the calorie picture is blank. ");
        }
        if (n.avgWeight != null && n.prevAvgWeight != null) {
            double d = n.avgWeight - n.prevAvgWeight;
            s.append(Math.abs(d) < 0.05 ? "Weight average held steady. "
                    : String.format(Locale.getDefault(), "Weight average %s %.1f kg on last week. ",
                    d < 0 ? "down" : "up", Math.abs(d)));
        }
        s.append(String.format(Locale.getDefault(), "%d cravings beaten, %d workout days", n.cravings, n.workouts));
        if (n.avgSteps > 0) s.append(String.format(Locale.getDefault(), ", about %,d steps a day", n.avgSteps));
        s.append(".\n\nNext week: ").append(suggestion(n));
        return s.toString();
    }

    private static String suggestion(Numbers n) {
        if (n.daysLogged < 4) return "log at least 5 days of meals so the numbers mean something.";
        if (n.targetProtein > 0 && n.avgProtein < n.targetProtein * 0.75)
            return "add a protein to breakfast: eggs, paneer, curd or a besan chilla.";
        if (n.targetKcal > 0 && n.avgKcal > n.targetKcal * 1.05) {
            return n.peakHour >= 0
                    ? String.format(Locale.getDefault(), "most extra eating lands around %s. Plan a filling snack before then.", hour(n.peakHour))
                    : "trim one snack a day. That alone closes most of the gap.";
        }
        if (n.avgSteps > 0 && n.avgSteps < 7000) return "add a 15-minute walk after dinner.";
        if (n.workouts < 3) return "aim for 3 workouts, even 20-minute ones count.";
        return "keep doing exactly this. It's working.";
    }

    private static String hour(int h) {
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return h12 + (h < 12 ? " am" : " pm");
    }

    private static String fromClaude(String key, Numbers n) throws Exception {
        JSONObject stats = new JSONObject()
                .put("days_with_meals_logged", n.daysLogged)
                .put("avg_kcal_per_logged_day", n.avgKcal)
                .put("daily_kcal_target", n.targetKcal)
                .put("avg_protein_g", n.avgProtein)
                .put("protein_target_g", n.targetProtein)
                .put("weight_avg_this_week_kg", n.avgWeight == null ? JSONObject.NULL : Math.round(n.avgWeight * 10) / 10.0)
                .put("weight_avg_last_week_kg", n.prevAvgWeight == null ? JSONObject.NULL : Math.round(n.prevAvgWeight * 10) / 10.0)
                .put("trend_kg_per_week", n.rate == null ? JSONObject.NULL : Math.round(n.rate * 100) / 100.0)
                .put("cravings_resisted", n.cravings)
                .put("workout_days", n.workouts)
                .put("avg_steps", n.avgSteps)
                .put("most_common_snack_hour", n.peakHour < 0 ? JSONObject.NULL : hour(n.peakHour));
        String prompt = "You are a sharp, wry, warm coach in a weight-loss app. Using these stats from my "
                + "last 7 days, write my weekly review in at most 70 words: what went well, what didn't, "
                + "then one concrete, doable thing to try next week (start that sentence with 'Next week:'). "
                + "Be honest, a little funny, never shaming about body or weight, no crash-diet advice, "
                + "no going below the calorie target. Plain text only.\n" + stats;
        JSONObject body = new JSONObject()
                .put("model", "claude-haiku-5-5")
                .put("max_tokens", 300)
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt)));
        return ClaudeApi.send(key, body, 10000, 30000).trim();
    }

    static void notify(Context c, String text) {
        NudgeScheduler.ensureChannel(c);
        PendingIntent open = PendingIntent.getActivity(c, 3,
                new Intent(c, MainActivity.class).putExtra("tab", 2),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, NudgeScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_nudge)
                .setColor(0xFFFF5A36)
                .setContentTitle("Your Sunday review")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        c.getSystemService(NotificationManager.class).notify(43, n);
    }
}
