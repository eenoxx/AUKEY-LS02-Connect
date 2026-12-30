package com.nox.aukeyls02;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class DashboardActivity extends Activity {
    private static final int BG = 0xFF0C1418, CARD = 0xFF17242B, TEXT = 0xFFF2F7F8, MUTED = 0xFF93A9B2, ACCENT = 0xFF35D0BA;
    private boolean sample;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); }
    @Override protected void onResume() { super.onResume(); draw(); }

    private void draw() {
        LinearLayout root = column();
        root.setPadding(32, 72, 32, 48);
        root.addView(text("AUKEY LS02 Connect", 24, TEXT));
        root.addView(text(FitnessRepository.battery(this), 14, MUTED));
        Button watch = new Button(this);
        watch.setText("Connect watch");
        watch.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
        root.addView(watch);
        Switch s = new Switch(this);
        s.setText("Show sample data");
        s.setTextColor(TEXT);
        s.setChecked(sample);
        s.setOnCheckedChangeListener((v, on) -> { sample = on; draw(); });
        root.addView(s);
        if (sample) root.addView(text("SAMPLE DATA, not from your watch", 16, 0xFFFFC857));
        card(root, "Steps", "6,420");
        card(root, "Distance", "4.6 km");
        card(root, "Calories", "210 kcal");
        card(root, "Heart rate", "72 BPM");
        card(root, "Sleep", "7 h 15 min");
        card(root, "Weather", "24 \u00B0C, sunny");
        root.addView(text("Steps, last 7 days", 18, TEXT));
        if (sample) chart(root, new int[]{4200, 7600, 5100, 9000, 3800, 8200, 6420});
        else root.addView(text("No history yet", 14, MUTED));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, 8, 0, 8);
        return t;
    }

    private void card(LinearLayout parent, String name, String example) {
        LinearLayout c = column();
        c.setPadding(32, 20, 32, 20);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(24);
        c.setBackground(bg);
        c.addView(text(name, 14, MUTED));
        c.addView(text(sample ? example : "No data yet", sample ? 28 : 18, ACCENT));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 12, 0, 12);
        parent.addView(c, p);
    }

    private void chart(LinearLayout parent, int[] values) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.BOTTOM);
        for (int v : values) {
            View bar = new View(this);
            bar.setBackgroundColor(ACCENT);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, v / 25, 1);
            p.setMargins(8, 0, 8, 0);
            row.addView(bar, p);
        }
        parent.addView(row, new LinearLayout.LayoutParams(-1, 400));
    }
}
