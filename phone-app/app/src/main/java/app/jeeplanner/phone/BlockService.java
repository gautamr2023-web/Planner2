package app.jeeplanner.phone;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

import java.util.Map;

/** Watches which app is in front (nothing else) and covers apps that are blocked or over their daily limit. */
public class BlockService extends AccessibilityService {
    private final Handler h = new Handler(Looper.getMainLooper());
    private String current = "";
    private Runnable pendingCheck;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent ev) {
        if (ev == null || ev.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence cs = ev.getPackageName();
        if (cs == null) return;
        String pkg = cs.toString();
        if (pkg.equals(getPackageName())) return;
        if (pkg.equals("com.android.systemui")) return;
        if (pkg.equals(current)) return;
        current = pkg;
        cancel();
        check(pkg);
    }

    private void cancel() {
        if (pendingCheck != null) h.removeCallbacks(pendingCheck);
        pendingCheck = null;
    }

    private void check(final String pkg) {
        if (!pkg.equals(current)) return;
        if (Lim.lockActive(this) && Lim.tracked(this).contains(pkg)) {
            block(pkg, "Focus lock is on. Back to your work.");
            return;
        }
        int lim = Lim.effective(this, pkg);
        if (lim < 0) return;
        if (lim == 0) {
            block(pkg, "This app is blocked.");
            return;
        }
        long left = lim * 60L;
        if (Usage.granted(this)) {
            Map<String, Long> m = Usage.foreground(this, Usage.midnight(0), System.currentTimeMillis());
            Long used = m.get(pkg);
            left = lim * 60L - (used == null ? 0 : used);
        }
        if (left <= 0) {
            block(pkg, "Today's time in this app is over. See you tomorrow.");
            return;
        }
        long wait = Math.max(1, Math.min(left, 30));
        pendingCheck = new Runnable() {
            @Override
            public void run() {
                check(pkg);
            }
        };
        h.postDelayed(pendingCheck, wait * 1000L);
    }

    private void block(String pkg, String why) {
        cancel();
        Intent i = new Intent(this, BlockActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra("label", Usage.labelOf(this, pkg));
        i.putExtra("why", why);
        startActivity(i);
        current = "";
    }

    @Override
    public void onInterrupt() {
        cancel();
    }

    @Override
    public void onDestroy() {
        cancel();
        super.onDestroy();
    }
}
