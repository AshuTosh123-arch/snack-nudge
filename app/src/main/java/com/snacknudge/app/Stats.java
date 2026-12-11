package com.snacknudge.app;

import java.util.List;

/** Weight trend maths. */
final class Stats {
    private Stats() {}

    /** Average of entries in the 7 days ending on day. */
    static Double avg7(Db db, String day) {
        List<Db.Weight> w = db.weights(Days.plus(day, -6), day);
        if (w.isEmpty()) return null;
        double s = 0;
        for (Db.Weight x : w) s += x.kg;
        return s / w.size();
    }

    /** kg per week from a least-squares line over the last 28 days. Null if not enough data. */
    static Double weeklyRate(Db db, String day) {
        List<Db.Weight> w = db.weights(Days.plus(day, -27), day);
        if (w.size() < 4 || Days.between(w.get(0).day, w.get(w.size() - 1).day) < 7) return null;
        String origin = w.get(0).day;
        double n = w.size(), sx = 0, sy = 0, sxx = 0, sxy = 0;
        for (Db.Weight x : w) {
            double t = Days.between(origin, x.day);
            sx += t; sy += x.kg; sxx += t * t; sxy += t * x.kg;
        }
        double den = n * sxx - sx * sx;
        if (den == 0) return null;
        return (n * sxy - sx * sy) / den * 7;
    }
}
