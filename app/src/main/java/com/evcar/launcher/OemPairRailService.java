package com.evcar.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** User-controlled overlay; OEM launcher retains ownership of the two native tasks. */
public final class OemPairRailService extends Service {
    private static final String OEM = "com.android.launcher3";
    private static final String CHANNEL = "oem_pair_rail", STOP = "stop";
    private WindowManager wm;
    private LinearLayout rail;
    private WindowManager.LayoutParams params;
    private boolean right, collapsed;

    static Intent stock(Context c) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(OEM);
        if (home.resolveActivity(c.getPackageManager()) == null)
            home = c.getPackageManager().getLaunchIntentForPackage(OEM);
        return home == null ? null : home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    static boolean start(Activity a) {
        if (!Settings.canDrawOverlays(a)) return false;
        try { a.startForegroundService(new Intent(a, OemPairRailService.class)); return true; }
        catch (RuntimeException e) { return false; }
    }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        if (!foreground()) { stopSelf(); return START_NOT_STICKY; }
        if (rail != null) return START_NOT_STICKY;
        wm = getSystemService(WindowManager.class);
        right = new Store(this).railRight;
        params = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.CENTER_VERTICAL | (right ? Gravity.RIGHT : Gravity.LEFT);
        rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(dp(3), dp(3), dp(3), dp(3));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xff20272a); bg.setCornerRadius(dp(12)); rail.setBackground(bg);
        populate();
        try { wm.addView(rail, params); }
        catch (RuntimeException e) {
            rail = null; Toast.makeText(this, "Không hiển thị được menu nổi V36", Toast.LENGTH_LONG).show(); stopSelf();
        }
        return START_NOT_STICKY;
    }
    private boolean foreground() {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "EVLauncher Dual Native", NotificationManager.IMPORTANCE_LOW));
            PendingIntent close = PendingIntent.getService(this, 1, new Intent(this, OemPairRailService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_home)
                .setContentTitle("EVLauncher V36 • menu nổi").setContentText("Launcher zin quản lý hai app. Bấm Dừng để đóng menu.")
                .addAction(new Notification.Action.Builder(null, "Dừng", close).build()).setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= 34) startForeground(36, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(36, n);
            return true;
        } catch (RuntimeException e) { return false; }
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private void key(String label, String description, Runnable click) {
        TextView b = new TextView(this);
        b.setText(label); b.setTextSize(16); b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER); b.setContentDescription(description);
        b.setOnClickListener(v -> click.run());
        rail.addView(b, new LinearLayout.LayoutParams(dp(54), dp(48)));
    }
    private void populate() {
        rail.removeAllViews();
        key(collapsed ? "EV +" : "EV −", collapsed ? "Mở menu" : "Thu menu", () -> {
            collapsed = !collapsed; populate();
        });
        if (collapsed) return;
        key("ZIN", "Mở màn hình chính Carlinkit", () -> {
            Intent i = stock(this);
            if (i != null) launch(i, false);
            else Toast.makeText(this, "Không tìm thấy launcher zin", Toast.LENGTH_SHORT).show();
        });
        key("↔", "Đổi bên menu", () -> {
            right = !right; params.gravity = Gravity.CENTER_VERTICAL | (right ? Gravity.RIGHT : Gravity.LEFT);
            try { wm.updateViewLayout(rail, params); } catch (RuntimeException ignored) {}
        });
        key("+", "Tăng âm lượng", () -> volume(AudioManager.ADJUST_RAISE));
        key("−", "Giảm âm lượng", () -> volume(AudioManager.ADJUST_LOWER));
        key("HOME", "Về EVLauncher và đóng menu", () -> launch(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), true));
        key("×", "Đóng menu nổi", this::stopSelf);
    }
    private void volume(int direction) {
        try { getSystemService(AudioManager.class).adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI); }
        catch (RuntimeException ignored) {}
    }
    private void launch(Intent i, boolean close) {
        try { startActivity(i); if (close) stopSelf(); }
        catch (RuntimeException e) { Toast.makeText(this, "Hệ thống không mở được app", Toast.LENGTH_SHORT).show(); }
    }
    @Override public void onDestroy() {
        if (rail != null && wm != null) {
            try { wm.removeViewImmediate(rail); } catch (RuntimeException ignored) {}
            rail = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
