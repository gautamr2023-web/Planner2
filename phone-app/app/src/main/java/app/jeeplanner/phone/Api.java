package app.jeeplanner.phone;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Talks to the same Supabase project as the planner website. The anon key is public by design; row-level security protects the data. */
final class Api {
    static final String URL = "https://eqcncmhbiqsawwpdqggb.supabase.co";
    static final String ANON = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImVxY25jbWhiaXFzYXd3cGRxZ2diIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODMxNTEwODYsImV4cCI6MjA5ODcyNzA4Nn0.GMLgRV9OXukWgjaYOTkMHfsHMkvNyx181AV-FINaG8E";

    private Api() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("jp", Context.MODE_PRIVATE);
    }

    private static String call(String method, String path, String body, String bearer, String prefer) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(URL + path).openConnection();
        h.setRequestMethod(method);
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        h.setRequestProperty("apikey", ANON);
        h.setRequestProperty("Authorization", "Bearer " + (bearer == null ? ANON : bearer));
        h.setRequestProperty("Content-Type", "application/json");
        if (prefer != null) h.setRequestProperty("Prefer", prefer);
        if (body != null) {
            h.setDoOutput(true);
            try (OutputStream o = h.getOutputStream()) {
                o.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = h.getResponseCode();
        InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
        String text = "";
        if (in != null) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            text = b.toString("UTF-8");
            in.close();
        }
        if (code >= 400) {
            String msg = text;
            try {
                JSONObject j = new JSONObject(text);
                msg = j.optString("msg", j.optString("message", j.optString("error_description", text)));
            } catch (Exception ignored) {
            }
            throw new Exception(msg.isEmpty() ? ("HTTP " + code) : msg);
        }
        return text;
    }

    private static void saveSession(Context c, String json, String email) throws Exception {
        JSONObject j = new JSONObject(json);
        SharedPreferences.Editor e = prefs(c).edit();
        e.putString("access", j.getString("access_token"));
        e.putString("refresh", j.getString("refresh_token"));
        e.putLong("expires", System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000L);
        if (email != null) e.putString("email", email);
        e.apply();
    }

    static void signIn(Context c, String email, String password) throws Exception {
        JSONObject b = new JSONObject();
        b.put("email", email);
        b.put("password", password);
        saveSession(c, call("POST", "/auth/v1/token?grant_type=password", b.toString(), null, null), email);
    }

    static void signOut(Context c) {
        prefs(c).edit().remove("access").remove("refresh").remove("expires").remove("email").apply();
    }

    static boolean signedIn(Context c) {
        return prefs(c).getString("refresh", null) != null;
    }

    private static String token(Context c) throws Exception {
        SharedPreferences p = prefs(c);
        String refresh = p.getString("refresh", null);
        if (refresh == null) throw new Exception("Not signed in");
        if (System.currentTimeMillis() > p.getLong("expires", 0) - 60000L) {
            JSONObject b = new JSONObject();
            b.put("refresh_token", refresh);
            try {
                saveSession(c, call("POST", "/auth/v1/token?grant_type=refresh_token", b.toString(), null, null), null);
            } catch (Exception e) {
                throw new Exception("Please sign in again (" + e.getMessage() + ")");
            }
        }
        return p.getString("access", null);
    }

    /** Rows: day (yyyy-MM-dd), pkg, label, seconds. */
    static void upload(Context c, JSONArray rows) throws Exception {
        if (rows.length() == 0) return;
        String now = iso(new Date());
        for (int i = 0; i < rows.length(); i++) rows.getJSONObject(i).put("updated_at", now);
        call("POST", "/rest/v1/phone_usage?on_conflict=user_id,day,pkg", rows.toString(), token(c), "resolution=merge-duplicates,return=minimal");
    }

    private static String iso(Date d) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(d);
    }
}
