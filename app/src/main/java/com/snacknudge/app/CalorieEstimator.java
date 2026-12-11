package com.snacknudge.app;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Sends a meal photo to Claude and asks for a calorie estimate. */
final class CalorieEstimator {

    static final String MODEL = "claude-sonnet-5-5";

    static final class Result {
        String label;
        int kcal;
        String items; // "Dal · 180, Rice · 260"
    }

    private static final String PROMPT =
            "Estimate the calories in this meal photo. Identify each food item and a realistic "
            + "portion size from what is visible (Indian home food is common). Reply with JSON only, "
            + "no other text: {\"label\": \"short meal name, max 4 words\", \"total_kcal\": integer, "
            + "\"items\": [{\"name\": string, \"kcal\": integer}]}. If the photo shows no food, "
            + "use label \"Not food\" and total_kcal 0.";

    private CalorieEstimator() {}

    static Result estimate(File photo, String apiKey) throws Exception {
        String b64 = Base64.encodeToString(readAll(new FileInputStream(photo)), Base64.NO_WRAP);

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

        HttpURLConnection con = (HttpURLConnection)
                new URL("https://api.anthropic.com/v1/messages").openConnection();
        con.setRequestMethod("POST");
        con.setConnectTimeout(20000);
        con.setReadTimeout(60000);
        con.setDoOutput(true);
        con.setRequestProperty("content-type", "application/json");
        con.setRequestProperty("x-api-key", apiKey.trim());
        con.setRequestProperty("anthropic-version", "2023-06-01");
        try (OutputStream os = con.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }

        int code = con.getResponseCode();
        InputStream is = code >= 200 && code < 300 ? con.getInputStream() : con.getErrorStream();
        String resp = is == null ? "" : new String(readAll(is), StandardCharsets.UTF_8);
        con.disconnect();

        if (code < 200 || code >= 300) {
            String msg = "HTTP " + code;
            try {
                msg = new JSONObject(resp).getJSONObject("error").getString("message");
            } catch (Exception ignored) {}
            if (code == 401) msg = "That API key was rejected";
            throw new Exception(msg);
        }

        String out = new JSONObject(resp).getJSONArray("content").getJSONObject(0).getString("text");
        int a = out.indexOf('{'), b = out.lastIndexOf('}');
        if (a < 0 || b <= a) throw new Exception("Unexpected reply");
        JSONObject j = new JSONObject(out.substring(a, b + 1));

        Result r = new Result();
        r.label = j.optString("label", "Meal");
        r.kcal = Math.max(0, j.optInt("total_kcal", 0));
        JSONArray items = j.optJSONArray("items");
        StringBuilder sb = new StringBuilder();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.getJSONObject(i);
                if (sb.length() > 0) sb.append("\n");
                sb.append(it.optString("name")).append(" · ").append(it.optInt("kcal")).append(" kcal");
            }
        }
        r.items = sb.toString();
        return r;
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        try (InputStream i = in; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = i.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }
}
