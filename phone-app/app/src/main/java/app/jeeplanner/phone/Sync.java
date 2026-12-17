package app.jeeplanner.phone;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class Sync {
    private Sync() {}

    /** Sends today's and yesterday's time for the apps the student picked. Returns a short message for the screen. */
    static synchronized String run(Context c) {
        String msg;
        try {
            if (!Api.signedIn(c)) return "Sign in first.";
            if (!Usage.granted(c)) return "Usage access is off. Turn it on for this app.";
            Set<String> picked = new HashSet<>(Api.prefs(c).getStringSet("apps", new HashSet<String>()));
            if (picked.isEmpty()) return "Pick the apps that count as distractions first.";
            JSONArray rows = new JSONArray();
            long now = System.currentTimeMillis();
            long[][] spans = {{Usage.midnight(1), Usage.midnight(0)}, {Usage.midnight(0), now}};
            int total = 0;
            for (long[] s : spans) {
                Map<String, Long> m = Usage.foreground(c, s[0], s[1]);
                String day = Usage.dayString(s[0]);
                for (String p : picked) {
                    Long sec = m.get(p);
                    if (sec == null || sec <= 0) continue;
                    JSONObject r = new JSONObject();
                    r.put("day", day);
                    r.put("pkg", p);
                    r.put("label", Usage.labelOf(c, p));
                    r.put("seconds", (int) Math.min(86400L, sec));
                    rows.put(r);
                    if (s[1] == now) total += sec;
                }
            }
            Api.upload(c, rows);
            String t = new SimpleDateFormat("h:mm a", Locale.US).format(new Date());
            msg = "Synced at " + t + ". Today so far: " + (total / 60) + " min on your picked apps.";
        } catch (Exception e) {
            msg = "Sync failed: " + e.getMessage();
        }
        SharedPreferences.Editor ed = Api.prefs(c).edit();
        ed.putString("last", msg);
        ed.apply();
        return msg;
    }
}
