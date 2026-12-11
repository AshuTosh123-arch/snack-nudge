package com.snacknudge.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Local storage. Days are "yyyy-MM-dd" strings. */
final class Db extends SQLiteOpenHelper {

    static final String WIN_CRAVING = "craving";
    static final String WIN_WORKOUT = "workout";

    static final class Meal {
        long id;
        long ts;
        String day;
        String photo;
        String label;
        int kcal;
        int protein;
        String status; // pending, done, nokey, error, manual
        String items;
    }

    static final class Weight {
        String day;
        double kg;
        Weight(String d, double k) { day = d; kg = k; }
    }

    private static Db instance;

    static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) {
        super(c, "journal.db", null, 2);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE weights (day TEXT PRIMARY KEY, kg REAL NOT NULL)");
        db.execSQL("CREATE TABLE meals (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, "
                + "day TEXT NOT NULL, photo TEXT, label TEXT, kcal INTEGER DEFAULT 0, "
                + "status TEXT, items TEXT, protein INTEGER DEFAULT 0)");
        db.execSQL("CREATE INDEX meals_day ON meals(day)");
        createV2(db);
    }

    private static void createV2(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS wins (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "day TEXT NOT NULL, kind TEXT NOT NULL, ts INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS wins_day ON wins(day)");
        db.execSQL("CREATE TABLE IF NOT EXISTS steps (day TEXT PRIMARY KEY, steps INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS reviews (day TEXT PRIMARY KEY, text TEXT NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        if (oldV < 2) {
            db.execSQL("ALTER TABLE meals ADD COLUMN protein INTEGER DEFAULT 0");
            createV2(db);
        }
    }

    private Cursor q(String sql, String... args) {
        return getReadableDatabase().rawQuery(sql, args);
    }

    // ---- weight ----

    void setWeight(String day, double kg) {
        ContentValues v = new ContentValues();
        v.put("day", day);
        v.put("kg", kg);
        getWritableDatabase().insertWithOnConflict("weights", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void deleteWeight(String day) {
        getWritableDatabase().delete("weights", "day = ?", new String[]{day});
    }

    Double weight(String day) {
        try (Cursor c = q("SELECT kg FROM weights WHERE day = ?", day)) {
            return c.moveToFirst() ? c.getDouble(0) : null;
        }
    }

    Double latestWeight() {
        try (Cursor c = q("SELECT kg FROM weights ORDER BY day DESC LIMIT 1")) {
            return c.moveToFirst() ? c.getDouble(0) : null;
        }
    }

    Weight firstWeight() {
        try (Cursor c = q("SELECT day, kg FROM weights ORDER BY day LIMIT 1")) {
            return c.moveToFirst() ? new Weight(c.getString(0), c.getDouble(1)) : null;
        }
    }

    /** Weights between from and to inclusive, oldest first. */
    List<Weight> weights(String from, String to) {
        List<Weight> out = new ArrayList<>();
        try (Cursor c = q("SELECT day, kg FROM weights WHERE day BETWEEN ? AND ? ORDER BY day", from, to)) {
            while (c.moveToNext()) out.add(new Weight(c.getString(0), c.getDouble(1)));
        }
        return out;
    }

    List<Weight> allWeights() {
        return weights("0000-00-00", "9999-99-99");
    }

    // ---- meals ----

    long addMeal(String day, long ts, String photo) {
        ContentValues v = new ContentValues();
        v.put("day", day);
        v.put("ts", ts);
        v.put("photo", photo);
        v.put("label", "Meal");
        v.put("kcal", 0);
        v.put("protein", 0);
        v.put("status", "pending");
        return getWritableDatabase().insert("meals", null, v);
    }

    void updateMeal(long id, String label, int kcal, int protein, String status, String items) {
        ContentValues v = new ContentValues();
        v.put("label", label);
        v.put("kcal", kcal);
        v.put("protein", protein);
        v.put("status", status);
        if (items != null) v.put("items", items);
        getWritableDatabase().update("meals", v, "id = ?", new String[]{String.valueOf(id)});
    }

    void setStatus(long id, String status) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        getWritableDatabase().update("meals", v, "id = ?", new String[]{String.valueOf(id)});
    }

    void deleteMeal(long id) {
        getWritableDatabase().delete("meals", "id = ?", new String[]{String.valueOf(id)});
    }

    List<Meal> meals(String day) {
        return mealsWhere("day = ?", day);
    }

    List<Meal> allMeals() {
        return mealsWhere("1 = 1");
    }

    private List<Meal> mealsWhere(String where, String... args) {
        List<Meal> out = new ArrayList<>();
        try (Cursor c = q("SELECT id, ts, day, photo, label, kcal, status, items, protein FROM meals "
                + "WHERE " + where + " ORDER BY ts", args)) {
            while (c.moveToNext()) {
                Meal m = new Meal();
                m.id = c.getLong(0);
                m.ts = c.getLong(1);
                m.day = c.getString(2);
                m.photo = c.getString(3);
                m.label = c.getString(4);
                m.kcal = c.getInt(5);
                m.status = c.getString(6);
                m.items = c.getString(7);
                m.protein = c.getInt(8);
                out.add(m);
            }
        }
        return out;
    }

    /** {kcal, protein} totals for a day. */
    int[] totals(String day) {
        try (Cursor c = q("SELECT COALESCE(SUM(kcal),0), COALESCE(SUM(protein),0) FROM meals WHERE day = ?", day)) {
            c.moveToFirst();
            return new int[]{c.getInt(0), c.getInt(1)};
        }
    }

    /** {avg kcal, avg protein, days} across days that have at least one estimated meal. */
    double[] dailyAverages(String from, String to) {
        try (Cursor c = q("SELECT AVG(k), AVG(p), COUNT(*) FROM (SELECT SUM(kcal) k, SUM(protein) p "
                + "FROM meals WHERE day BETWEEN ? AND ? GROUP BY day HAVING SUM(kcal) > 0)", from, to)) {
            c.moveToFirst();
            return new double[]{c.getDouble(0), c.getDouble(1), c.getInt(2)};
        }
    }

    /** Meal timestamps in a range, for spotting snack hours. */
    List<Long> mealTimes(String from, String to) {
        List<Long> out = new ArrayList<>();
        try (Cursor c = q("SELECT ts FROM meals WHERE day BETWEEN ? AND ?", from, to)) {
            while (c.moveToNext()) out.add(c.getLong(0));
        }
        return out;
    }

    // ---- wins ----

    void addWin(String day, String kind) {
        ContentValues v = new ContentValues();
        v.put("day", day);
        v.put("kind", kind);
        v.put("ts", System.currentTimeMillis());
        getWritableDatabase().insert("wins", null, v);
    }

    void removeLastWin(String day, String kind) {
        getWritableDatabase().execSQL("DELETE FROM wins WHERE id = (SELECT id FROM wins WHERE day = ? "
                + "AND kind = ? ORDER BY ts DESC LIMIT 1)", new Object[]{day, kind});
    }

    int winCount(String from, String to, String kind) {
        try (Cursor c = q("SELECT COUNT(*) FROM wins WHERE day BETWEEN ? AND ? AND kind = ?", from, to, kind)) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    int winDays(String from, String to, String kind) {
        try (Cursor c = q("SELECT COUNT(DISTINCT day) FROM wins WHERE day BETWEEN ? AND ? AND kind = ?",
                from, to, kind)) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    /** Consecutive days with any win, ending today (or yesterday if today has none yet). */
    int streak(String today) {
        Set<String> days = new HashSet<>();
        try (Cursor c = q("SELECT DISTINCT day FROM wins WHERE day <= ?", today)) {
            while (c.moveToNext()) days.add(c.getString(0));
        }
        String d = days.contains(today) ? today : Days.plus(today, -1);
        int n = 0;
        while (days.contains(d)) {
            n++;
            d = Days.plus(d, -1);
        }
        return n;
    }

    // ---- steps ----

    void setSteps(String day, int steps) {
        ContentValues v = new ContentValues();
        v.put("day", day);
        v.put("steps", steps);
        getWritableDatabase().insertWithOnConflict("steps", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    Integer steps(String day) {
        try (Cursor c = q("SELECT steps FROM steps WHERE day = ?", day)) {
            return c.moveToFirst() ? c.getInt(0) : null;
        }
    }

    /** {avg steps, days} */
    double[] stepAverage(String from, String to) {
        try (Cursor c = q("SELECT AVG(steps), COUNT(*) FROM steps WHERE day BETWEEN ? AND ? AND steps > 0",
                from, to)) {
            c.moveToFirst();
            return new double[]{c.getDouble(0), c.getInt(1)};
        }
    }

    // ---- reviews ----

    void saveReview(String day, String text) {
        ContentValues v = new ContentValues();
        v.put("day", day);
        v.put("text", text);
        getWritableDatabase().insertWithOnConflict("reviews", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    String[] latestReview() {
        try (Cursor c = q("SELECT day, text FROM reviews ORDER BY day DESC LIMIT 1")) {
            return c.moveToFirst() ? new String[]{c.getString(0), c.getString(1)} : null;
        }
    }

    // ---- misc ----

    Set<String> daysWithData(String from, String to) {
        Set<String> out = new HashSet<>();
        try (Cursor c = q("SELECT day FROM weights WHERE day BETWEEN ?1 AND ?2 "
                + "UNION SELECT day FROM meals WHERE day BETWEEN ?1 AND ?2 "
                + "UNION SELECT day FROM wins WHERE day BETWEEN ?1 AND ?2", from, to)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    List<String[]> allSteps() {
        List<String[]> out = new ArrayList<>();
        try (Cursor c = q("SELECT day, steps FROM steps ORDER BY day")) {
            while (c.moveToNext()) out.add(new String[]{c.getString(0), String.valueOf(c.getInt(1))});
        }
        return out;
    }

    List<String[]> allWins() {
        List<String[]> out = new ArrayList<>();
        try (Cursor c = q("SELECT day, kind, ts FROM wins ORDER BY ts")) {
            while (c.moveToNext()) out.add(new String[]{c.getString(0), c.getString(1), String.valueOf(c.getLong(2))});
        }
        return out;
    }
}
