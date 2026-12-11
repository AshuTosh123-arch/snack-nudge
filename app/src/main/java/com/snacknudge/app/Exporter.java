package com.snacknudge.app;

import android.content.Context;
import android.net.Uri;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Writes everything to one CSV: date, type, value, unit, details, time. */
final class Exporter {
    private Exporter() {}

    static int write(Context c, Uri uri) throws Exception {
        Db db = Db.get(c);
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.US);
        StringBuilder s = new StringBuilder("date,type,value,unit,details,time\n");
        int rows = 0;
        for (Db.Weight w : db.allWeights()) {
            s.append(w.day).append(",weight,").append(String.format(Locale.US, "%.1f", w.kg)).append(",kg,,\n");
            rows++;
        }
        for (Db.Meal m : db.allMeals()) {
            String details = (m.label == null ? "" : m.label) + " | protein " + m.protein + " g";
            s.append(m.day).append(",meal,").append(m.kcal).append(",kcal,")
                    .append(csv(details)).append(',').append(time.format(new Date(m.ts))).append('\n');
            rows++;
        }
        for (String[] st : db.allSteps()) {
            s.append(st[0]).append(",steps,").append(st[1]).append(",steps,,\n");
            rows++;
        }
        for (String[] w : db.allWins()) {
            s.append(w[0]).append(",win,1,").append(w[1]).append(",,")
                    .append(time.format(new Date(Long.parseLong(w[2])))).append('\n');
            rows++;
        }
        try (OutputStream os = c.getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new Exception("Couldn't open the file");
            os.write(s.toString().getBytes(StandardCharsets.UTF_8));
        }
        return rows;
    }

    private static String csv(String v) {
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
