package com.snacknudge.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Picks the next roast: a fresh one from Claude when an AI key is set, else from the local deck. */
final class NudgeWriter {

    private static final String MODEL = "claude-haiku-5-5";
    private static final String KEY_BAG = "roast_bag";
    private static final String KEY_RECENT = "roast_recent";
    private static final Random RNG = new Random();

    private static final String[] STYLES = {
        "a breaking-news headline", "live cricket commentary", "a passive-aggressive office email",
        "a dramatic Bollywood dialogue", "a weather forecast", "a courtroom verdict",
        "a nature documentary narrator", "a disappointed Indian aunty", "a stand-up comic's punchline",
        "a strict school principal", "a customer-care call", "a horoscope",
        "a WhatsApp forward", "a GPS voice recalculating", "a quiz-show host",
        "a fake product warning label", "a motivational poster gone wrong", "a sports referee"
    };

    private static final String[] TARGETS = {
        "the fridge", "food-delivery apps", "biscuits with chai", "boredom snacking",
        "procrastination", "late-night Maggi", "namkeen and bhujia", "sweets in the box",
        "'just one bite'", "eating while scrolling", "stress-eating", "the snack cupboard",
        "made-up excuses", "chips packets", "the guest-only mithai"
    };

    private NudgeWriter() {}

    /** Returns {title, message}. Safe to call off the main thread only. */
    static String[] next(Context c) {
        SharedPreferences p = NudgeScheduler.prefs(c);
        String title = Roasts.TITLES[RNG.nextInt(Roasts.TITLES.length)];
        List<String> recent = recent(p);

        String key = p.getString(NudgeScheduler.KEY_API, "");
        String msg = null;
        if (!key.isEmpty()) {
            try { msg = generate(key, recent); } catch (Exception ignored) {}
        }
        if (msg == null || msg.isEmpty()) msg = fromDeck(p);

        recent.add(msg);
        while (recent.size() > 15) recent.remove(0);
        p.edit().putString(KEY_RECENT, new JSONArray(recent).toString()).apply();
        return new String[]{title, msg};
    }

    private static String generate(String key, List<String> recent) throws Exception {
        String style = STYLES[RNG.nextInt(STYLES.length)];
        String target = TARGETS[RNG.nextInt(TARGETS.length)];
        StringBuilder avoid = new StringBuilder();
        for (String r : recent) avoid.append("- ").append(r).append("\n");

        String prompt = "Write ONE phone notification, max 22 words, telling me not to snack right now. "
                + "Tone: savagely sarcastic and rude, roast comedy, like a brutally honest best friend. "
                + "Write it in the style of " + style + ", roasting " + target + ". "
                + "Indian everyday context is welcome. "
                + "Roast the habit, the snack and my excuses. Never mention my body, weight, size or looks, "
                + "never attack my self-worth, and no swear words. "
                + "It must be totally different from these recent ones:\n" + avoid
                + "Reply with only the message text, no quotes.";

        JSONObject body = new JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 120)
                .put("messages", new JSONArray().put(new JSONObject()
                        .put("role", "user").put("content", prompt)));

        String out = ClaudeApi.send(key, body, 5000, 8000).trim();
        if (out.startsWith("\"") && out.endsWith("\"") && out.length() > 1) {
            out = out.substring(1, out.length() - 1);
        }
        return out.length() > 220 ? null : out;
    }

    /** Shuffled deck: every line is used once before any repeats. */
    private static String fromDeck(SharedPreferences p) {
        List<Integer> bag = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString(KEY_BAG, "[]"));
            for (int i = 0; i < a.length(); i++) {
                int v = a.getInt(i);
                if (v >= 0 && v < Roasts.LINES.length) bag.add(v);
            }
        } catch (Exception ignored) {}
        if (bag.isEmpty()) {
            for (int i = 0; i < Roasts.LINES.length; i++) bag.add(i);
            Collections.shuffle(bag, RNG);
        }
        int idx = bag.remove(0);
        p.edit().putString(KEY_BAG, new JSONArray(bag).toString()).apply();
        return Roasts.LINES[idx];
    }

    private static List<String> recent(SharedPreferences p) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString(KEY_RECENT, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (Exception ignored) {}
        return out;
    }
}
