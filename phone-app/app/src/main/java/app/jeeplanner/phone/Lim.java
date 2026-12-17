package app.jeeplanner.phone;

import android.content.Context;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/** Daily limits per app. -1 = track only, 0 = blocked, otherwise minutes a day. A looser limit starts the next day. */
final class Lim {
    private Lim() {}

    static JSONObject load(Context c) {
        try {
            return new JSONObject(Api.prefs(c).getString("limits", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void save(Context c, JSONObject o) {
        Api.prefs(c).edit().putString("limits", o.toString()).apply();
    }

    private static String today() {
        return Usage.dayString(System.currentTimeMillis());
    }

    /** Moves a pending change into place once its day has passed. */
    private static boolean roll(JSONObject e) throws Exception {
        if (e.has("p") && !e.optString("on").equals(today())) {
            e.put("v", e.getInt("p"));
            e.remove("p");
            e.remove("on");
            return true;
        }
        return false;
    }

    static int effective(Context c, String pkg) {
        try {
            JSONObject o = load(c);
            JSONObject e = o.optJSONObject(pkg);
            if (e == null) return -1;
            if (roll(e)) {
                if (e.getInt("v") == -1) o.remove(pkg);
                save(c, o);
            }
            return e.optInt("v", -1);
        } catch (Exception ex) {
            return -1;
        }
    }

    /** Pending value or null. */
    static Integer pending(Context c, String pkg) {
        try {
            JSONObject e = load(c).optJSONObject(pkg);
            if (e != null && e.has("p") && e.optString("on").equals(today())) return e.getInt("p");
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Returns a short message saying when the change applies. */
    static String set(Context c, String pkg, int val) {
        try {
            JSONObject o = load(c);
            JSONObject e = o.optJSONObject(pkg);
            if (e == null) e = new JSONObject().put("v", -1);
            roll(e);
            int cur = e.optInt("v", -1);
            String msg;
            if (val == cur) {
                e.remove("p");
                e.remove("on");
                msg = "Limit unchanged.";
            } else if (val != -1 && (cur == -1 || val < cur)) {
                e.put("v", val);
                e.remove("p");
                e.remove("on");
                msg = "Stricter limit is on now.";
            } else {
                e.put("p", val);
                e.put("on", today());
                msg = "A looser limit starts tomorrow.";
            }
            if (e.optInt("v", -1) == -1 && !e.has("p")) o.remove(pkg);
            else o.put(pkg, e);
            save(c, o);
            return msg;
        } catch (Exception ex) {
            return "Could not save the limit.";
        }
    }

    /** Apps with a limit that is on right now. */
    static Set<String> limited(Context c) {
        Set<String> out = new HashSet<>();
        JSONObject o = load(c);
        Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (effective(c, k) >= 0) out.add(k);
        }
        return out;
    }

    /** Everything the student listed: ticked apps plus apps that still carry a limit. */
    static Set<String> tracked(Context c) {
        Set<String> out = new HashSet<>(Api.prefs(c).getStringSet("apps", new HashSet<String>()));
        Iterator<String> it = load(c).keys();
        while (it.hasNext()) out.add(it.next());
        return out;
    }

    static long lockUntil(Context c) {
        return Api.prefs(c).getLong("lockUntil", 0);
    }

    static boolean lockActive(Context c) {
        return System.currentTimeMillis() < lockUntil(c);
    }

    static void lockFor(Context c, int minutes) {
        long until = System.currentTimeMillis() + minutes * 60000L;
        Api.prefs(c).edit().putLong("lockUntil", Math.max(lockUntil(c), until)).apply();
    }
}
