package com.evcar.launcher.auto;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;

/**
 * Bàn hai ô trên màn xe. Hình của xe là một màn hình ảo, trên đó có hai ô, mỗi ô lại là một màn hình ảo chạy app thật.
 * Xe thu lại hình khi chuyển sang app khác thì hai app vẫn chạy, quay lại là thấy ngay.
 */
final class CarDeck implements SurfaceCallback, PaneHost.Watcher {
    /** Số liệu cho màn trên điện thoại, để biết xe gửi được những thao tác nào. */
    static int carW, carH, carDpi, api, taps, drags, flings, pinches;

    private static final int LIFT = 160;
    private final CarContext car;
    private final PaneHost host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private VirtualDisplay display;
    private Presentation stage;
    private LinearLayout row;
    private final PaneBox[] panes = new PaneBox[2];
    private Dot dot;
    private int active, ratio;

    CarDeck(CarContext car) {
        this.car = car;
        host = PaneHost.get(car);
    }

    @Override public void onSurfaceAvailable(@NonNull SurfaceContainer c) {
        Surface s = c.getSurface();
        if (s == null || c.getWidth() <= 0 || c.getHeight() <= 0) return;
        carW = c.getWidth(); carH = c.getHeight(); carDpi = Math.max(80, c.getDpi());
        try { api = car.getCarAppApiLevel(); } catch (IllegalStateException e) { api = 0; }
        if (display != null) { display.resize(carW, carH, carDpi); display.setSurface(s); return; }
        display = car.getSystemService(DisplayManager.class).createVirtualDisplay("EVLauncher Auto", carW, carH, carDpi, s,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
        if (display == null) return;
        stage = new Presentation(car, display.getDisplay(), R.style.AppTheme);
        Context x = stage.getContext();
        FrameLayout root = new FrameLayout(x);
        row = new LinearLayout(x);
        panes[0] = new PaneBox(x, host, "com.google.android.apps.maps", R.string.maps);
        panes[1] = new PaneBox(x, host, "com.google.android.youtube", R.string.youtube);
        for (PaneBox p : panes) row.addView(p);
        weigh();
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));
        dot = new Dot(x);
        root.addView(dot, new FrameLayout.LayoutParams(-1, -1));
        stage.setContentView(root);
        stage.show();
        choose(0);
        host.watch(this);
        host.connect();
        onHostState();
    }

    @Override public void onSurfaceDestroyed(@NonNull SurfaceContainer c) { lift.run(); if (display != null) display.setSurface(null); }

    @Override public void onHostState() { if (stage != null) for (PaneBox p : panes) p.refresh(); }

    void close() {
        host.unwatch(this);
        ui.removeCallbacks(lift);
        if (stage != null) { for (PaneBox p : panes) p.close(); stage.dismiss(); stage = null; }
        if (display != null) { display.release(); display = null; }
    }

    void back() { if (stage != null) panes[active].back(); }

    void swap() {
        if (stage == null) return;
        lift.run();
        // Đưa ô bên trái sang phải mà không gỡ app đang chạy.
        row.setLayoutDirection(row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
    }

    /** 1:1, rồi ô đang chọn rộng gấp đôi, rồi lại 1:1. */
    void ratio() { if (stage == null) return; lift.run(); ratio = ratio == 0 ? active + 1 : 0; weigh(); }

    private void weigh() {
        for (int i = 0; i < 2; i++) panes[i].setLayoutParams(new LinearLayout.LayoutParams(0, -1, ratio == i + 1 ? 2 : 1));
    }

    private void choose(int i) { active = i; for (int k = 0; k < 2; k++) panes[k].active(k == i); }

    /** Nhấc ngón tay ảo khi xe thôi báo kéo hoặc chụm. */
    private final Runnable lift = new Runnable() { @Override public void run() {
        ui.removeCallbacks(this);
        if (stage != null) for (PaneBox p : panes) if (p.fingers() != null) p.fingers().end();
    } };

    private int at(float x) { for (int i = 0; i < 2; i++) if (x >= panes[i].getLeft() && x < panes[i].getRight()) return i; return active; }

    private Fingers hold() {
        ui.removeCallbacks(lift);
        ui.postDelayed(lift, LIFT);
        return panes[active].fingers();
    }

    @Override public void onClick(float x, float y) {
        if (stage == null) return;
        taps++;
        lift.run();
        dot.show(x, y);
        int i = at(x);
        choose(i);
        panes[i].tap(x - panes[i].getLeft(), y - panes[i].getTop());
    }

    @Override public void onScroll(float dx, float dy) {
        if (stage == null) return;
        drags++;
        Fingers f = hold();
        if (f != null) f.scroll(dx, dy);
    }

    @Override public void onFling(float vx, float vy) {
        if (stage == null) return;
        flings++;
        Fingers f = hold();
        if (f != null) f.fling(vx, vy);
    }

    @Override public void onScale(float x, float y, float factor) {
        if (stage == null) return;
        pinches++;
        if (x >= 0 && at(x) != active) { lift.run(); choose(at(x)); }
        Fingers f = hold();
        if (f != null) f.scale(factor);
    }

    /** Chấm sáng ở chỗ vừa chạm, để biết xe có báo đúng toạ độ không. */
    private static final class Dot extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x, y;
        private boolean on;
        private final Runnable hide = new Runnable() { @Override public void run() { on = false; invalidate(); } };
        Dot(Context c) { super(c); paint.setColor(0x9935D0BA); }
        void show(float px, float py) { x = px; y = py; on = true; invalidate(); removeCallbacks(hide); postDelayed(hide, 500); }
        @Override protected void onDraw(Canvas c) { if (on) c.drawCircle(x, y, 14 * getResources().getDisplayMetrics().density, paint); }
    }
}
