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

/** Local storage for weights and meal photos. Days are "yyyy-MM-dd" strings. */
final class Db extends SQLiteOpenHelper {

    static final class Meal {
        long id;
        long ts;
        String day;
        String photo;
        String label;
        int kcal;
        String status; // pending, done, nokey, error, manual
        String items;
    }

    private static Db instance;

    static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) {
        super(c, "journal.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE weights (day TEXT PRIMARY KEY, kg REAL NOT NULL)");
        db.execSQL("CREATE TABLE meals (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, "
                + "day TEXT NOT NULL, photo TEXT, label TEXT, kcal INTEGER DEFAULT 0, "
                + "status TEXT, items TEXT)");
        db.execSQL("CREATE INDEX meals_day ON meals(day)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {}

    // ---- weight ----

    void setWeight(String day, double kg) {
        ContentValues v = new ContentValues();
        v.put("day", day);
        v.put("kg", kg);
        getWritableDatabase().insertWithOnConflict("weights", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    void deleteWeight(String day) {
        getWritableDatabase().delete("weights", "day = ?", new String[]{day});
    }

    Double weight(String day) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT kg FROM weights WHERE day = ?", new String[]{day})) {
            return c.moveToFirst() ? c.getDouble(0) : null;
        }
    }

    Double weightBefore(String day) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT kg FROM weights WHERE day < ? ORDER BY day DESC LIMIT 1",
                new String[]{day})) {
            return c.moveToFirst() ? c.getDouble(0) : null;
        }
    }

    /** Up to n most recent weights on or before day, oldest first. */
    List<Double> recentWeights(String day, int n) {
        List<Double> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT kg FROM weights WHERE day <= ? ORDER BY day DESC LIMIT " + n,
                new String[]{day})) {
            while (c.moveToNext()) out.add(c.getDouble(0));
        }
        Collections.reverse(out);
        return out;
    }

    // ---- meals ----

    long addMeal(String day, long ts, String photo) {
        ContentValues v = new ContentValues();
        v.put("day", day);
        v.put("ts", ts);
        v.put("photo", photo);
        v.put("label", "Meal");
        v.put("kcal", 0);
        v.put("status", "pending");
        return getWritableDatabase().insert("meals", null, v);
    }

    void updateMeal(long id, String label, int kcal, String status, String items) {
        ContentValues v = new ContentValues();
        v.put("label", label);
        v.put("kcal", kcal);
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
        List<Meal> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, ts, day, photo, label, kcal, status, items FROM meals "
                        + "WHERE day = ? ORDER BY ts", new String[]{day})) {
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
                out.add(m);
            }
        }
        return out;
    }

    /** Days between from and to (inclusive) that have a weight or a meal. */
    Set<String> daysWithData(String from, String to) {
        Set<String> out = new HashSet<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT day FROM weights WHERE day BETWEEN ? AND ? "
                        + "UNION SELECT day FROM meals WHERE day BETWEEN ? AND ?",
                new String[]{from, to, from, to})) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }
}
