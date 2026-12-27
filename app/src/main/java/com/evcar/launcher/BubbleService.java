package com.evcar.launcher;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import java.util.HashMap;
import java.util.Map;

/** Bong bóng nổi trên app khác khi app đó mở toàn màn hình. Tự tắt khi quay lại EVLauncher. */
public final class BubbleService extends Service implements Bubbles.Stage {
    private static final String CHANNEL = "bubbles", APP = "app";
    private WindowManager wm;
    private Bubbles bubbles;
    private final Map<View, WindowManager.LayoutParams> windows = new HashMap<>();
    private View grid;

    /** Không cần Shizuku, chỉ cần quyền "Hiển thị trên ứng dụng khác". */
    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }

    static void show(Activity a, String app) {
        if (!allowed(a) || !new BubblePrefs(a).on(BubblePrefs.OVER)) return;
        try { a.startService(new Intent(a, BubbleService.class).putExtra(APP, app)); }
        catch (IllegalStateException e) { Log.w("EVLauncher", "bong bóng", e); }
    }

    static void hide(Context c) { c.stopService(new Intent(c, BubbleService.class)); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (!allowed(this) || !foreground()) { stopSelf(); return START_NOT_STICKY; }
        if (bubbles == null) {
            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            Configuration now = getResources().getConfiguration(), fit = new Configuration(now);
            fit.densityDpi = ScreenFit.dpi(now.densityDpi, now.screenWidthDp, now.screenHeightDp, new Store(this).size);
            bubbles = new Bubbles(createConfigurationContext(fit), this, "over");
        }
        String app = i == null ? null : i.getStringExtra(APP);
        cached = null;
        bubbles.covering = app == null ? "" : app;
        if (bubbles.running()) bubbles.sync(); else bubbles.start();
        return START_NOT_STICKY;
    }

    private boolean foreground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.bubbles), NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_home)
                .setContentTitle(getString(R.string.bubble_note)).setContentText(getString(R.string.bubble_home))
                .setContentIntent(PendingIntent.getActivity(this, 0, home(), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, Drive.allowed(this)
                    ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1, n);
            return true;
        } catch (RuntimeException e) { Log.w("EVLauncher", "bong bóng", e); return false; }
    }

    private Intent home() { return new Intent(this, DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }

    @Override public void onConfigurationChanged(Configuration now) {
        super.onConfigurationChanged(now);
        cached = null;
        if (bubbles != null) bubbles.seat(false);
    }

    @Override public void onDestroy() {
        if (bubbles != null) bubbles.stop();
        if (grid != null) hideGrid(grid);
        super.onDestroy();
    }

    private Rect cached;

    private Rect area() {
        if (cached == null) cached = measure();
        return cached;
    }

    /** Vùng không bị thanh hệ thống che. Hỏi hệ thống khá chậm nên chỉ đo khi mở app hoặc màn đổi cỡ. */
    private Rect measure() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics m = wm.getMaximumWindowMetrics();
            android.graphics.Insets in = m.getWindowInsets().getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Rect b = m.getBounds();
            Rect free = new Rect(in.left, in.top, b.width() - in.right, b.height() - in.bottom);
            if (free.width() > 0 && free.height() > 0) return free;
        }
        android.graphics.Point p = new android.graphics.Point();
        wm.getDefaultDisplay().getRealSize(p);
        return new Rect(0, 0, p.x, p.y);
    }

    @Override public int width() { return area().width(); }
    @Override public int height() { return area().height(); }
    @Override public int[][] rects() { return new int[][]{{0, 0, width(), height()}}; }
    @Override public int[][] usual() { return rects(); }
    @Override public boolean shrinks() { return false; }

    @Override public void keys(java.util.List<SlotMath.Item> hard, java.util.List<SlotMath.Item> soft) { /* Không biết nút của app khác nằm đâu. */ }

    private WindowManager.LayoutParams params(int w, int h, int extra) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | extra, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        Rect a = area();
        p.x = a.left;
        p.y = a.top;
        return p;
    }

    @Override public void add(BubbleView v) {
        WindowManager.LayoutParams p = params(-2, -2, 0);
        try { wm.addView(v, p); windows.put(v, p); }
        catch (RuntimeException e) { Log.w("EVLauncher", "không vẽ được bong bóng", e); }
    }

    @Override public void remove(BubbleView v) { if (windows.remove(v) != null) wm.removeViewImmediate(v); }

    @Override public void move(BubbleView v, int x, int y, boolean animate) {
        WindowManager.LayoutParams p = windows.get(v);
        if (p == null) return;
        Rect a = area();
        p.x = a.left + x;
        p.y = a.top + y;
        wm.updateViewLayout(v, p);
    }

    /** Không nhận chạm, nên ngón tay vẫn đang giữ bong bóng. */
    @Override public void showGrid(View v) {
        WindowManager.LayoutParams p = params(width(), height(), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        try { wm.addView(v, p); grid = v; } catch (RuntimeException e) { Log.w("EVLauncher", "lưới", e); }
    }

    @Override public void hideGrid(View v) { if (grid == v && v != null) { wm.removeViewImmediate(v); grid = null; } }

    @Override public void onHome() { startActivity(home()); }
    @Override public Runnable askWaze() { return null; }
}
