package app.jeeplanner.phone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full screen cover shown over a blocked app. */
public class BlockActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#111111"));
        int p = Math.round(28 * getResources().getDisplayMetrics().density);
        root.setPadding(p, p, p, p);

        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(26);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        String label = getIntent().getStringExtra("label");
        t.setText(label == null ? "Blocked" : label);
        root.addView(t);

        TextView w = new TextView(this);
        w.setTextColor(Color.parseColor("#cccccc"));
        w.setTextSize(18);
        w.setGravity(Gravity.CENTER);
        w.setPadding(0, p / 2, 0, p);
        String why = getIntent().getStringExtra("why");
        w.setText(why == null ? "Go back to your work." : why);
        root.addView(w);

        Button back = new Button(this);
        back.setText("Back to study");
        back.setAllCaps(false);
        back.setOnClickListener(v -> goHome());
        root.addView(back);
        setContentView(root);
    }

    @Override
    public void onBackPressed() {
        goHome();
    }

    private void goHome() {
        Intent h = new Intent(Intent.ACTION_MAIN);
        h.addCategory(Intent.CATEGORY_HOME);
        h.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(h);
        finish();
    }
}
