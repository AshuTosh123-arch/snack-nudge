package com.snacknudge.app;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Day keys are "yyyy-MM-dd" strings in local time. */
final class Days {
    private static final SimpleDateFormat F = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private Days() {}

    static synchronized String key(Calendar c) { return F.format(c.getTime()); }

    static String today() { return key(Calendar.getInstance()); }

    static synchronized Calendar parse(String k) {
        Calendar c = Calendar.getInstance();
        try {
            c.setTime(F.parse(k));
        } catch (ParseException ignored) {}
        return c;
    }

    static String plus(String k, int days) {
        Calendar c = parse(k);
        c.add(Calendar.DAY_OF_MONTH, days);
        return key(c);
    }

    /** Whole days from a to b. */
    static int between(String a, String b) {
        return (int) Math.round((parse(b).getTimeInMillis() - parse(a).getTimeInMillis()) / 86400000.0);
    }
}
