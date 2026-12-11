package com.snacknudge.app;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Minimal client for Anthropic's Messages API. Returns the first text block. */
final class ClaudeApi {
    private ClaudeApi() {}

    static String send(String apiKey, JSONObject body, int connectMs, int readMs) throws Exception {
        HttpURLConnection con = (HttpURLConnection)
                new URL("https://api.anthropic.com/v1/messages").openConnection();
        con.setRequestMethod("POST");
        con.setConnectTimeout(connectMs);
        con.setReadTimeout(readMs);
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
            try { msg = new JSONObject(resp).getJSONObject("error").getString("message"); }
            catch (Exception ignored) {}
            if (code == 401) msg = "That API key was rejected";
            throw new Exception(msg);
        }
        return new JSONObject(resp).getJSONArray("content").getJSONObject(0).getString("text");
    }

    static byte[] readAll(InputStream in) throws java.io.IOException {
        try (InputStream i = in; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = i.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }
}
