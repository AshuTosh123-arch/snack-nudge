package com.snacknudge.app;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;

/** Sends a meal photo to Claude and asks for a calorie estimate. */
final class CalorieEstimator {

    static final String MODEL = "claude-sonnet-5-5";

    static final class Result {
        String label;
        int kcal;
        int protein;
        String items; // "Dal · 180, Rice · 260"
    }

    private static final String PROMPT =
            "Estimate the calories in this meal photo. Identify each food item and a realistic "
            + "portion size from what is visible (Indian home food is common). Reply with JSON only, "
            + "no other text: {\"label\": \"short meal name, max 4 words\", \"total_kcal\": integer, "
            + "\"protein_g\": integer, \"items\": [{\"name\": string, \"kcal\": integer, \"protein_g\": integer}]}. If the photo shows no food, "
            + "use label \"Not food\" and zeros.";

    private CalorieEstimator() {}

    static Result estimate(File photo, String apiKey) throws Exception {
        String b64 = Base64.encodeToString(ClaudeApi.readAll(new FileInputStream(photo)), Base64.NO_WRAP);

        JSONObject image = new JSONObject()
                .put("type", "image")
                .put("source", new JSONObject()
                        .put("type", "base64")
                        .put("media_type", "image/jpeg")
                        .put("data", b64));
        JSONObject text = new JSONObject().put("type", "text").put("text", PROMPT);
        JSONObject body = new JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 500)
                .put("messages", new JSONArray().put(new JSONObject()
                        .put("role", "user")
                        .put("content", new JSONArray().put(image).put(text))));

        String out = ClaudeApi.send(apiKey, body, 20000, 60000);
        int a = out.indexOf('{'), b = out.lastIndexOf('}');
        if (a < 0 || b <= a) throw new Exception("Unexpected reply");
        JSONObject j = new JSONObject(out.substring(a, b + 1));

        Result r = new Result();
        r.label = j.optString("label", "Meal");
        r.kcal = Math.max(0, j.optInt("total_kcal", 0));
        r.protein = Math.max(0, j.optInt("protein_g", 0));
        JSONArray items = j.optJSONArray("items");
        StringBuilder sb = new StringBuilder();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.getJSONObject(i);
                if (sb.length() > 0) sb.append("\n");
                sb.append(it.optString("name")).append(" · ").append(it.optInt("kcal")).append(" kcal · ")
                        .append(it.optInt("protein_g")).append(" g protein");
            }
        }
        r.items = sb.toString();
        return r;
    }
}
