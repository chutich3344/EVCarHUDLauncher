package com.evcar.launcher.auto;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Màn trên điện thoại: thiết lập một lần và xem xe báo gì về. */
public final class MainActivity extends Activity implements PaneHost.Watcher {
    private final Handler ui = new Handler();
    private PaneHost host;
    private TextView shizuku, apps, car;
    private Button act;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        host = PaneHost.get(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int p = Math.round(20 * getResources().getDisplayMetrics().density);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(p, p, p, p);
        head(list, R.string.app_name, 24);
        head(list, R.string.step_shizuku, 18);
        shizuku = text(list);
        act = new Button(this);
        act.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (host.state() == PaneHost.ASK) { host.ask(); return; }
            Intent i = getPackageManager().getLaunchIntentForPackage(PaneHost.SHIZUKU);
            if (i != null) startActivity(i);
        } });
        list.addView(act);
        head(list, R.string.step_apps, 18);
        apps = text(list);
        head(list, R.string.step_awake, 18);
        text(list).setText(R.string.awake_text);
        head(list, R.string.step_car, 18);
        car = text(list);
        ScrollView s = new ScrollView(this);
        s.setFitsSystemWindows(true);
        s.addView(list);
        setContentView(s);
    }

    private void head(LinearLayout l, int text, int size) {
        TextView t = text(l);
        t.setText(text); t.setTextSize(size); t.setTextColor(Color.WHITE);
        t.setPadding(0, Math.round(18 * getResources().getDisplayMetrics().density), 0, 0);
    }

    private TextView text(LinearLayout l) { TextView t = new TextView(this); t.setTextSize(16); t.setTextColor(0xFFB8C6CC); l.addView(t); return t; }

    @Override protected void onStart() { super.onStart(); host.watch(this); host.connect(); tick.run(); }
    @Override protected void onStop() { host.unwatch(this); ui.removeCallbacks(tick); super.onStop(); }

    private final Runnable tick = new Runnable() { @Override public void run() { onHostState(); ui.postDelayed(this, 1000); } };

    @Override public void onHostState() {
        int s = host.state();
        shizuku.setText(s == PaneHost.READY ? R.string.shizuku_ready : s == PaneHost.STARTING ? R.string.pane_starting
                : s == PaneHost.STOPPED ? R.string.pane_stopped : s == PaneHost.MISSING ? R.string.pane_missing : R.string.shizuku_allow);
        act.setVisibility(s == PaneHost.ASK || s == PaneHost.STOPPED ? View.VISIBLE : View.GONE);
        act.setText(s == PaneHost.ASK ? R.string.shizuku_allow : R.string.shizuku_open);
        apps.setText(app("com.google.android.apps.maps", R.string.maps) + "\n" + app("com.google.android.youtube", R.string.youtube));
        car.setText(CarDeck.carW == 0 ? getString(R.string.car_none) : getString(R.string.car_info, CarDeck.carW, CarDeck.carH, CarDeck.carDpi,
                CarDeck.api, CarDeck.taps, CarDeck.drags, CarDeck.flings, CarDeck.pinches));
    }

    private String app(String pkg, int name) {
        return getString(getPackageManager().getLaunchIntentForPackage(pkg) == null ? R.string.not_installed : R.string.installed, getString(name));
    }
}
