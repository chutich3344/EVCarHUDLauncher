package com.evcar.launcher.auto;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.LinearLayout;

/**
 * Màn hai ô chạy thẳng trên màn hình xe, là app chạy lúc đỗ xe của Android Auto. Nhận chạm thật, kể cả nhiều ngón và nhấn giữ.
 * Xe lăn bánh thì Android Auto che màn này lại.
 */
public final class CarActivity extends Activity implements PaneHost.Watcher {
    private PaneHost host;
    private LinearLayout row;
    private final Slot[] slots = new Slot[2];
    private int active, ratio;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        host = PaneHost.get(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout all = new LinearLayout(this);
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER);
        button(rail, R.drawable.back, R.string.back, new View.OnClickListener() { @Override public void onClick(View v) { slots[active].box.back(); } });
        button(rail, R.drawable.swap, R.string.swap, new View.OnClickListener() { @Override public void onClick(View v) {
            row.setLayoutDirection(row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        } });
        button(rail, R.drawable.ratio, R.string.ratio, new View.OnClickListener() { @Override public void onClick(View v) { ratio = ratio == 0 ? active + 1 : 0; weigh(); } });
        all.addView(rail, new LinearLayout.LayoutParams(dp(56), -1));
        row = new LinearLayout(this);
        slots[0] = new Slot(this, 0, new PaneBox(this, host, "com.google.android.apps.maps", R.string.maps));
        slots[1] = new Slot(this, 1, new PaneBox(this, host, "com.google.android.youtube", R.string.youtube));
        for (Slot s : slots) row.addView(s);
        weigh();
        all.addView(row, new LinearLayout.LayoutParams(0, -1, 1));
        setContentView(all);
        choose(0);
        hideBars();
        measure();
        host.watch(this);
        host.connect();
        onHostState();
    }

    /** Xe chuyển sang app khác thì hai app vẫn giữ nguyên, đóng hẳn màn này mới đóng chúng. */
    @Override protected void onDestroy() {
        host.unwatch(this);
        for (Slot s : slots) s.box.close();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on) hideBars(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); measure(); }
    @Override public void onHostState() { for (Slot s : slots) s.box.refresh(); }

    /** Nút quay lại của xe đi vào app trong ô, không thoát màn hai ô. */
    @SuppressWarnings("deprecation")
    @SuppressLint({"MissingSuperCall", "GestureBackNavigation"})
    @Override public void onBackPressed() { slots[active].box.back(); }

    private void hideBars() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsets.Type.systemBars());
    }

    private void measure() { DisplayMetrics m = getResources().getDisplayMetrics(); Seen.w = m.widthPixels; Seen.h = m.heightPixels; Seen.dpi = m.densityDpi; }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void button(LinearLayout to, int icon, int text, View.OnClickListener go) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setContentDescription(getString(text));
        b.setOnClickListener(go);
        to.addView(b, new LinearLayout.LayoutParams(-1, dp(64)));
    }

    private void weigh() { for (int i = 0; i < 2; i++) slots[i].setLayoutParams(new LinearLayout.LayoutParams(0, -1, ratio == i + 1 ? 2 : 1)); }
    private void choose(int i) { active = i; for (int k = 0; k < 2; k++) slots[k].box.active(k == i); }

    /** Vỏ của một ô: nhìn trước mọi chạm để biết ô nào đang được dùng, rồi để chạm đi tiếp vào app. */
    @SuppressLint("ViewConstructor")
    private final class Slot extends android.widget.FrameLayout {
        final PaneBox box;
        private final int index;
        Slot(Context c, int index, final PaneBox box) {
            super(c);
            this.index = index;
            this.box = box;
            addView(box, new LayoutParams(-1, -1));
            // Chạm vào chỗ không có app: chỉ có tác dụng khi app vừa đóng hoặc lỗi.
            box.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { box.tap(0, 0); } });
        }
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { choose(index); Seen.taps++; }
            else if (a == MotionEvent.ACTION_POINTER_DOWN) Seen.pinches++;
            return super.dispatchTouchEvent(e);
        }
    }
}
