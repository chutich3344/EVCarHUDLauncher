package com.evcar.launcher.gf;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Màn cấp quyền và danh sách chữ đọc được. */
public final class Setup extends Activity {
    private LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView s = new ScrollView(this);
        s.setFitsSystemWindows(true);
        s.setBackgroundColor(0xFF101214);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(24));
        s.addView(box);
        setContentView(s);
    }

    @Override protected void onResume() { super.onResume(); box.post(draw); }
    @Override protected void onPause() { box.removeCallbacks(draw); super.onPause(); }

    private final Runnable draw = new Runnable() { @Override public void run() {
        Eyes e = Heard.eyes;
        if (e != null) e.scan();
        box.removeAllViews();
        text(getString(R.string.app), 24, 0xFFF4F6F6);
        text(getString(R.string.about), 17, 0xFFA8B0B4);
        button(R.string.s1, Heard.notes != null, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        button(R.string.s2, e != null, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        if (e == null || Heard.notes == null) button(R.string.s3, null, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        button(R.string.s4, null, getPackageManager().getLaunchIntentForPackage(Heard.GOFA));
        int l = Heard.limit();
        text(l > 0 ? getString(R.string.limit, l) : getString(R.string.no_limit), 18, l > 0 ? 0xFF3DBE8B : 0xFFF4F6F6);
        text(getString(R.string.read), 17, 0xFFF4F6F6);
        java.util.List<String> all = Heard.lines();
        if (all.isEmpty()) text(getString(R.string.empty), 16, 0xFFA8B0B4);
        for (String x : all) text(x, 16, 0xFFA8B0B4);
        box.postDelayed(this, 2000);
    } };

    private void button(int name, Boolean on, final Intent to) {
        TextView v = text(getString(name) + (on == null ? "" : "\n" + getString(on ? R.string.ok : R.string.off)), 18, Boolean.TRUE.equals(on) ? 0xFF3DBE8B : 0xFFF4F6F6);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF202326);
        g.setCornerRadius(dp(14));
        v.setBackground(g);
        v.setPadding(dp(16), dp(14), dp(16), dp(14));
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) {
            if (to == null) { Toast.makeText(Setup.this, R.string.gofa, Toast.LENGTH_SHORT).show(); return; }
            try { startActivity(to); } catch (RuntimeException e) { Toast.makeText(Setup.this, R.string.none, Toast.LENGTH_SHORT).show(); }
        } });
    }

    private TextView text(String s, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(12));
        box.addView(v, lp);
        return v;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
