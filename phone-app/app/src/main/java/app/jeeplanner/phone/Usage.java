package app.jeeplanner.phone;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class Usage {
    private Usage() {}

    static boolean granted(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        @SuppressWarnings("deprecation")
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    static long midnight(int daysAgo) {
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, 0);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        k.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return k.getTimeInMillis();
    }

    static String dayString(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date(millis));
    }

    private static void add(Map<String, Long> m, String p, long ms) {
        if (ms <= 0) return;
        Long o = m.get(p);
        m.put(p, (o == null ? 0L : o) + ms);
    }

    /** Seconds each app was on screen between from and to. Event types: 1 = app to foreground, 2 = app to background, 16 = screen off, 17 = lock screen shown. */
    static Map<String, Long> foreground(Context c, long from, long to) {
        Map<String, Long> total = new HashMap<>();
        UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return total;
        UsageEvents events = usm.queryEvents(from, to);
        UsageEvents.Event e = new UsageEvents.Event();
        Map<String, Long> open = new HashMap<>();
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            String p = e.getPackageName();
            long t = e.getTimeStamp();
            int type = e.getEventType();
            if (type == 1) {
                open.put(p, t);
            } else if (type == 2) {
                Long s = open.remove(p);
                if (s != null) add(total, p, t - s);
            } else if (type == 16 || type == 17) {
                for (Map.Entry<String, Long> en : open.entrySet()) add(total, en.getKey(), t - en.getValue());
                open.clear();
            }
        }
        for (Map.Entry<String, Long> en : open.entrySet()) add(total, en.getKey(), to - en.getValue());
        Map<String, Long> secs = new HashMap<>();
        for (Map.Entry<String, Long> en : total.entrySet()) secs.put(en.getKey(), en.getValue() / 1000L);
        return secs;
    }

    static final class AppRow {
        String pkg;
        String label;
        long secondsToday;
    }

    /** Every app that has a launcher icon, with today's time. */
    static List<AppRow> apps(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(i, 0);
        Map<String, Long> today = granted(c) ? foreground(c, midnight(0), System.currentTimeMillis()) : new HashMap<String, Long>();
        Map<String, AppRow> byPkg = new HashMap<>();
        for (ResolveInfo r : found) {
            String p = r.activityInfo.packageName;
            if (p.equals(c.getPackageName()) || byPkg.containsKey(p)) continue;
            AppRow a = new AppRow();
            a.pkg = p;
            a.label = String.valueOf(r.loadLabel(pm));
            Long s = today.get(p);
            a.secondsToday = s == null ? 0 : s;
            byPkg.put(p, a);
        }
        List<AppRow> out = new ArrayList<>(byPkg.values());
        out.sort((x, y) -> {
            if (x.secondsToday != y.secondsToday) return x.secondsToday > y.secondsToday ? -1 : 1;
            return x.label.compareToIgnoreCase(y.label);
        });
        return out;
    }

    static String labelOf(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (Exception e) {
            return pkg;
        }
    }
}
