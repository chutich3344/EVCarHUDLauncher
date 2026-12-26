package com.evcar.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

/**
 * Waze Mod chỉ có số liệu sau khi màn hình của nó đã được mở một lần, và Android không cho mở app khác mà không hiện ra.
 * Nên EVLauncher mở Waze Mod lên, chờ số liệu tới rồi tự quay về. Cần quyền "Hiển thị trên ứng dụng khác" để tự quay về được.
 */
final class WazeWake implements Drive.Watcher {
    /** STEP: nhịp kiểm tra. SHORTEST: Waze cần ít nhất chừng này để khởi động. SETTLE: có bản tin nhưng chưa có biển thì đợi tới đây. LONGEST: quá lâu thì vẫn quay về. */
    static final long WAIT = 5000, STEP = 500, SHORTEST = 3000, SETTLE = 8000, LONGEST = 15_000, AGAIN = 30 * 60_000L;
    private static WazeWake running;
    private static long last;
    /** Lần gần nhất ra sao, để hiện trong Quản lý bong bóng. 0 là chưa có gì để nói. */
    static int result;
    private final Context c;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final long began = SystemClock.elapsedRealtime();
    private final int before;
    /** Đang chờ người lái bấm đi trong Waze, có chỉ đường thì mới quay về. */
    private boolean guide;
    /** Đang chờ app Google Maps bắt đầu dẫn. */
    private boolean maps;
    /** Google Maps cần chừng này để tìm vị trí, vẽ đường và bắt đầu dẫn. */
    static final long MAPS = 10_000;
    private long since;
    static final long GUIDE = 120_000, LOOK = 2500;

    private WazeWake(Context c) { this.c = c; before = Drive.get(c).waze.heard; }

    /** Có cần mở Waze Mod không: đã cài, đang bật, chưa bị từ chối và chưa có số liệu nào. */
    static boolean needed(Context c) {
        BubblePrefs p = new BubblePrefs(c);
        if (running != null || last > 0 && SystemClock.elapsedRealtime() - last < AGAIN) return false;
        if (!p.shows(BubblePrefs.WAKE) || WazeLink.provider(c) == null) return false;
        WazeLink w = Drive.get(c).waze;
        // Chỉ nối vào thôi Waze Mod cũng gửi bản tin (tốc độ 0, không biển) dù chưa thật sự chạy, nên không tính là có số liệu.
        boolean need = w.state != WazeLink.NEED_ACCESS && !live(w);
        if (!need) result = w.state == WazeLink.NEED_ACCESS ? R.string.wake_denied : R.string.wake_ready;
        return need;
    }

    private static boolean live(WazeLink w) { return w.limit > 0 || w.speed > 0 || w.route != null; }

    static boolean start(Activity a) {
        String p = WazeLink.provider(a);
        Intent i = p == null ? null : a.getPackageManager().getLaunchIntentForPackage(p);
        if (i == null) return false;
        last = SystemClock.elapsedRealtime();
        WazeWake w = new WazeWake(a.getApplicationContext());
        // Giữ đường nối trong lúc EVLauncher bị Waze che.
        Drive.get(a).watch(w);
        try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); }
        catch (RuntimeException e) { Log.w("EVLauncher", "mở Waze Mod", e); Drive.get(a).unwatch(w); return false; }
        running = w;
        result = R.string.wake_empty;
        w.main.postDelayed(w.check, STEP);
        return true;
    }

    /** Mở Waze tới một nơi. Khi Waze bắt đầu dẫn thì tự về EVLauncher, chỉ đường hiện bằng bong bóng. false khi không mở được. */
    static boolean guide(Activity a, String url) {
        String p = WazeLink.app(a);
        if (p == null) return false;
        stop();
        boolean ok = false;
        // Có bản Waze sửa chỉ nhận một trong hai kiểu địa chỉ.
        for (String u : new String[]{url, url.replace("https://waze.com/ul?", "waze://?")}) {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); ok = true; break; }
            catch (RuntimeException e) { Log.w("EVLauncher", "mở Waze tới nơi", e); }
        }
        if (!ok) return false;
        last = SystemClock.elapsedRealtime();
        // Đang dẫn sẵn một đường khác thì không biết lúc nào đường mới bắt đầu, để người lái tự quay về.
        if (Drive.get(a).waze.route != null || !new BubblePrefs(a).using(BubblePrefs.WAZE)) return true;
        WazeWake w = new WazeWake(a.getApplicationContext());
        w.guide = true;
        Drive.get(a).watch(w);
        running = w;
        w.main.postDelayed(w.check, STEP);
        return true;
    }

    /** App Google Maps vừa được mở để dẫn: chờ nó bắt đầu rồi quay về, nó dẫn tiếp ở phía sau. */
    static void guideMaps(Context c) {
        stop();
        WazeWake w = new WazeWake(c.getApplicationContext());
        w.maps = true;
        Drive.get(c).watch(w);
        running = w;
        w.main.postDelayed(w.check, STEP);
    }

    /** Người lái đã tự quay về EVLauncher. */
    static void stop() { if (running != null) running.end(); }

    static boolean active() { return running != null; }

    /** Dùng cho phép thử. */
    static void reset() { stop(); last = 0; result = 0; }

    private void end() {
        running = null;
        main.removeCallbacks(check);
        Drive.get(c).unwatch(this);
    }

    private final Runnable check = new Runnable() { @Override public void run() {
        long t = SystemClock.elapsedRealtime() - began;
        WazeLink z = Drive.get(c).waze;
        if (maps) {
            if (t < MAPS) { main.postDelayed(this, STEP); return; }
            back();
            return;
        }
        if (guide) {
            if (z.route == null) since = 0; else if (since == 0) since = t;
            if (since == 0 || t - since < LOOK) { if (t < GUIDE) main.postDelayed(this, STEP); else end(); return; }
            back();
            return;
        }
        boolean ready = t >= SHORTEST && live(z) || t >= SETTLE && z.heard != before || t >= LONGEST;
        if (!ready) { main.postDelayed(this, STEP); return; }
        if (live(z)) result = R.string.wake_done;
        back();
    } };

    private void back() {
        try {
            c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (RuntimeException e) { Log.w("EVLauncher", "quay về", e); }
        // Để màn chính nhận lại đường nối trước khi buông.
        main.postDelayed(new Runnable() { @Override public void run() { if (running == WazeWake.this) end(); } }, 3000);
    }

    @Override public void onDrive() { }
}
