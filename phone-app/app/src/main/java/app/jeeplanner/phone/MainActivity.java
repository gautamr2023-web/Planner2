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

    private static final String[] LIM_LABELS = {"Track only", "Block completely", "15 min a day", "30 min a day", "45 min a day", "1 hour a day", "1.5 hours a day", "2 hours a day", "3 hours a day"};
    private static final int[] LIM_VALUES = {-1, 0, 15, 30, 45, 60, 90, 120, 180};

    private boolean blockerOn() {
        String en = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return en != null && en.contains(getPackageName() + "/" + BlockService.class.getName());
    }

    private String limText(String pkg) {
        int v = Lim.effective(this, pkg);
        Integer pend = Lim.pending(this, pkg);
        String now = v < 0 ? "no limit" : v == 0 ? "blocked" : v + " min a day";
        if (pend == null) return "Now: " + now;
        String nx = pend < 0 ? "no limit" : pend == 0 ? "blocked" : pend + " min a day";
        return "Now: " + now + ". From tomorrow: " + nx;
    }

    private void buildHome() {
        root.addView(text("Signed in as " + Api.prefs(this).getString("email", ""), 14, false));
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

        root.addView(text("Blocking", 17, true));
        if (!blockerOn()) {
            root.addView(text("To block apps or enforce limits, switch on the blocker: Settings, Accessibility, Installed apps, Planner Phone Time blocker. It only sees which app is open, not what is on screen. If the switch is greyed out, open this app's info page, tap the three dots and choose \"Allow restricted settings\" first.", 14, false));
            root.addView(button("Open accessibility settings", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        } else {
            root.addView(text("Blocker is on.", 14, false));
        }
        root.addView(text("Focus lock: blocks every app on your list on this phone. There is no unlock button.", 14, false));
        LinearLayout lk = new LinearLayout(this);
        lk.setOrientation(LinearLayout.HORIZONTAL);
        final int[] mins = {25, 60, 120};
        String[] names = {"25 min", "1 hour", "2 hours"};
        for (int i = 0; i < 3; i++) {
            final int m = mins[i];
            lk.addView(button(names[i], v -> {
                Lim.lockFor(this, m);
                build();
            }));
        }
        root.addView(lk);
        if (Lim.lockActive(this)) {
            long left = (Lim.lockUntil(this) - System.currentTimeMillis()) / 60000L + 1;
            root.addView(text("Locked for " + left + " more min.", 14, true));
        }

        root.addView(text("Which apps count as distractions?", 17, true));
        root.addView(text("Tick only the ones that waste your time, like games. Apps you also study with, such as Google or Chrome, stay unticked and are never sent or limited. A stricter limit starts at once; a looser one starts tomorrow.", 14, false));

        final Set<String> picked = new HashSet<>(Api.prefs(this).getStringSet("apps", new HashSet<String>()));
        List<Usage.AppRow> apps = Usage.apps(this);
        for (final Usage.AppRow a : apps) {
            final boolean listed = picked.contains(a.pkg) || Lim.effective(this, a.pkg) >= 0 || Lim.pending(this, a.pkg) != null;
            final LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            CheckBox cb = new CheckBox(this);
            long m = a.secondsToday / 60;
            cb.setText(a.label + (a.secondsToday >= 60 ? "   \u00b7   " + m + " min today" : ""));
            cb.setTextSize(16);
            cb.setChecked(listed);
            box.addView(cb);
            final LinearLayout opts = new LinearLayout(this);
            opts.setOrientation(LinearLayout.VERTICAL);
            opts.setPadding(dp(32), 0, 0, dp(6));
            final TextView info = new TextView(this);
            info.setTextSize(13);
            info.setText(limText(a.pkg));
            final android.widget.Spinner sp = new android.widget.Spinner(this);
            sp.setAdapter(new android.widget.ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, LIM_LABELS));
            int pos = 0;
            int ev = Lim.effective(this, a.pkg);
            for (int i = 0; i < LIM_VALUES.length; i++) if (LIM_VALUES[i] == ev) pos = i;
            sp.setSelection(pos, false);
            sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    String msg = Lim.set(MainActivity.this, a.pkg, LIM_VALUES[position]);
                    info.setText(limText(a.pkg));
                    android.widget.Toast.makeText(MainActivity.this, msg, android.widget.Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onNothingSelected(android.widget.AdapterView<?> parent) {
                }
            });
            opts.addView(sp);
            opts.addView(info);
            opts.setVisibility(listed ? View.VISIBLE : View.GONE);
            box.addView(opts);
            cb.setOnCheckedChangeListener((v, on) -> {
                Set<String> cur = new HashSet<>(Api.prefs(this).getStringSet("apps", new HashSet<String>()));
                if (on) {
                    cur.add(a.pkg);
                    opts.setVisibility(View.VISIBLE);
                } else {
                    cur.remove(a.pkg);
                    if (Lim.effective(this, a.pkg) >= 0) {
                        android.widget.Toast.makeText(this, Lim.set(this, a.pkg, -1), android.widget.Toast.LENGTH_SHORT).show();
                        info.setText(limText(a.pkg));
                    } else {
                        opts.setVisibility(View.GONE);
                    }
                }
                Api.prefs(this).edit().putStringSet("apps", cur).apply();
            });
            root.addView(box);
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
