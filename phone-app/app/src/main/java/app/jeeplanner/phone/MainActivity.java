package app.jeeplanner.phone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private LinearLayout root;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, pad + dp(8), pad, pad);
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
        if (Api.signedIn(this) && Usage.granted(this)) {
            SyncJob.schedule(this);
            runSync();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button x = new Button(this);
        x.setText(s);
        x.setAllCaps(false);
        x.setOnClickListener(l);
        return x;
    }

    private void build() {
        root.removeAllViews();
        root.addView(text("Planner Phone Time", 24, true));
        if (!Api.signedIn(this)) {
            buildLogin();
            return;
        }
        buildHome();
    }

    private void buildLogin() {
        root.addView(text("Sign in with the same email and password you use on your planner website. Your phone time goes to the same account.", 15, false));
        final EditText email = new EditText(this);
        email.setHint("Email");
        email.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final EditText pw = new EditText(this);
        pw.setHint("Password");
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(email);
        root.addView(pw);
        status = text("", 14, false);
        root.addView(button("Sign in", v -> {
            final String e = email.getText().toString().trim();
            final String p = pw.getText().toString();
            if (e.isEmpty() || p.isEmpty()) {
                status.setText("Type your email and password.");
                return;
            }
            status.setText("Signing in...");
            new Thread(() -> {
                String err = null;
                try {
                    Api.signIn(this, e, p);
                } catch (Exception ex) {
                    err = ex.getMessage();
                }
                final String fe = err;
                runOnUiThread(() -> {
                    if (fe != null) status.setText("Could not sign in: " + fe);
                    else build();
                });
            }).start();
        }));
        root.addView(status);
        root.addView(text("If you only use the magic-link email on the website, first set a password there (sign up with a password), then use it here.", 13, false));
    }

    private void buildHome() {
        root.addView(text("Signed in as " + Api.prefs(this).getString("email", "") , 14, false));
        if (!Usage.granted(this)) {
            root.addView(text("Step 1. Allow usage access", 17, true));
            root.addView(text("Android needs your permission before an app can see how long other apps were open. Find \"Planner Phone Time\" in the list and switch it on.", 14, false));
            root.addView(button("Open usage access settings", v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))));
            root.addView(button("Sign out", v -> {
                Api.signOut(this);
                build();
            }));
            return;
        }
        root.addView(text("Which apps count as distractions?", 17, true));
        root.addView(text("Tick only the ones that waste your time, like games. Apps you also study with, such as Google or Chrome, stay unticked and are never sent. The number is today's time in each app.", 14, false));
        status = text(Api.prefs(this).getString("last", ""), 14, false);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.addView(button("Sync now", v -> runSync()));
        bar.addView(button("Sign out", v -> {
            Api.signOut(this);
            build();
        }));
        root.addView(bar);
        root.addView(status);

        final Set<String> picked = new HashSet<>(Api.prefs(this).getStringSet("apps", new HashSet<String>()));
        List<Usage.AppRow> apps = Usage.apps(this);
        for (final Usage.AppRow a : apps) {
            CheckBox cb = new CheckBox(this);
            long m = a.secondsToday / 60;
            cb.setText(a.label + (a.secondsToday >= 60 ? "   ·   " + m + " min today" : ""));
            cb.setTextSize(16);
            cb.setChecked(picked.contains(a.pkg));
            cb.setOnCheckedChangeListener((v, on) -> {
                Set<String> cur = new HashSet<>(Api.prefs(this).getStringSet("apps", new HashSet<String>()));
                if (on) cur.add(a.pkg);
                else cur.remove(a.pkg);
                Api.prefs(this).edit().putStringSet("apps", cur).apply();
            });
            root.addView(cb);
        }
        root.addView(text("Time is sent about every 15 minutes and whenever you open this app. If your phone stops background work, allow \"Autostart\" and \"No restrictions\" battery for this app in Settings.", 13, false));
    }

    private void runSync() {
        if (status != null) status.setText("Syncing...");
        new Thread(() -> {
            final String msg = Sync.run(this);
            runOnUiThread(() -> {
                if (status != null) status.setText(msg);
            });
        }).start();
    }
}
