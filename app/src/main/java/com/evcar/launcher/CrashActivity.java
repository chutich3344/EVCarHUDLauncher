package com.evcar.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Cho xem lỗi của lần văng trước, chụp một ảnh là đủ để sửa. */
public final class CrashActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String what = Crash.last(this);
        if (what == null) { again(); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setFitsSystemWindows(true);
        box.setBackgroundColor(0xFF121412);
        box.setPadding(dp(24), dp(20), dp(24), dp(16));
        TextView title = text(R.string.crash_title, 24, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);
        TextView note = text(R.string.crash_note, 18, 0xFFC4CCC8);
        note.setPadding(0, dp(6), 0, dp(12));
        box.addView(note);
        TextView go = text(R.string.crash_again, 18, 0xFF08130E);
        go.setGravity(Gravity.CENTER);
        go.setPadding(dp(24), 0, dp(24), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF3DBE8B);
        g.setCornerRadius(dp(12));
        go.setBackground(g);
        go.setFocusable(true);
        go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { again(); } });
        box.addView(go, new LinearLayout.LayoutParams(-2, dp(56)));
        ScrollView in = new ScrollView(this);
        TextView err = text(0, 14, Color.WHITE);
        err.setText(what);
        err.setPadding(0, dp(14), 0, 0);
        in.addView(err);
        box.addView(in, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(box);
    }

    private void again() {
        Crash.clear(this);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private TextView text(int id, int sp, int color) {
        TextView t = new TextView(this);
        if (id != 0) t.setText(id);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
