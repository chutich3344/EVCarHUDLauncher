package com.evcar.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ResolveInfo;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.SystemClock;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/**
 * Đọc giới hạn tốc độ và biển báo từ Waze Mod (V14 trở lên) qua dịch vụ com.wazemod.api của nó.
 * Waze Mod tự hỏi người dùng có cho phép hay không. Chưa được thử trên box thật.
 */
final class WazeLink {
    static final int MISSING = 0, WAITING = 1, NEED_ACCESS = 2, LIVE = 3;
    private static final String DATA = "com.wazemod.api.IWazeModData", LISTENER = "com.wazemod.api.IWazeModListener";
    private static final String BIND = "com.wazemod.api.action.BIND", ACCESS = "com.wazemod.api.action.REQUEST_ACCESS";

    static final class Sign {
        final int type, value, meters, late;
        Sign(int type, int value, int meters, int late) { this.type = type; this.value = value; this.meters = meters; this.late = late; }
    }

    /** Chỉ dẫn của lộ trình đang chạy. Làn: {các hướng được đi, hướng nên đi}, mỗi bit một hướng. */
    static final class Route {
        int turn, then, meters = -1, exit, minutes = -1, left = -1;
        String street = "", clock = "";
        int[][] lanes = {};
    }

    /** Đoạn đo tốc độ trung bình. */
    static final class Zone { int left, advise; }

    interface Host { void onWaze(); }

    private static final long RETRY = 10_000;
    int state = MISSING, limit, speed = -1;
    /** Số bản tin Waze Mod tự gửi từ lúc nối. 0 là Waze chưa thật sự chạy. */
    int heard;
    Route route;
    Zone zone;
    boolean over;
    List<Sign> signs = new ArrayList<>();
    private final Context c;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    private IBinder remote;
    private boolean bound;
    private long at, next;
    /** Waze có trên máy nhưng không có cổng dữ liệu, null nếu không có Waze. */
    String plain;

    /** Đã nối nhưng Waze Mod chưa gửi bản tin nào. */
    boolean silent() { return state == LIVE && at == 0; }

    WazeLink(Context c, Host host) { this.c = c; this.host = host; }

    /** Các bản Waze Mod có chia sẻ dữ liệu trên máy: bản thường và bản Dual có thể cùng cài. */
    static List<String> hosts(Context c) {
        List<String> all = new ArrayList<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentServices(new Intent(BIND), 0))
            if (!all.contains(r.serviceInfo.packageName)) all.add(r.serviceInfo.packageName);
        return all;
    }

    static String provider(Context c) {
        List<String> all = hosts(c);
        String picked = new BubblePrefs(c).wazeHost();
        return all.isEmpty() ? null : all.contains(picked) ? picked : all.get(0);
    }

    /** App Waze trên máy: Waze Mod đang nối trước, rồi tới Waze thường. null nếu không có. */
    static String app(Context c) {
        String p = provider(c);
        if (p != null) return p;
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if (r.activityInfo.packageName.contains("waze")) return r.activityInfo.packageName;
        return null;
    }

    /** Tên và số bản của app Waze trên máy, để nói rõ khi nó không chia sẻ dữ liệu. null nếu máy không có Waze. */
    private static String plain(Context c) {
        android.content.pm.PackageManager pm = c.getPackageManager();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String p = r.activityInfo.packageName, name = String.valueOf(r.loadLabel(pm));
            if (!p.contains("waze") && !name.toLowerCase(java.util.Locale.US).contains("waze")) continue;
            try { return name + " " + pm.getPackageInfo(p, 0).versionName; }
            catch (android.content.pm.PackageManager.NameNotFoundException e) { /* Vừa bị gỡ. */ }
        }
        return null;
    }

    /** Màn xin phép của Waze Mod, null nếu máy chưa cài bản có chia sẻ dữ liệu. */
    static Intent access(Context c) {
        String p = provider(c);
        return p == null ? null : new Intent(ACCESS).setPackage(p);
    }

    void start() {
        if (bound) return;
        String p = provider(c);
        if (p == null) { state = MISSING; plain = plain(c); return; }
        state = WAITING;
        try { bound = c.bindService(new Intent(BIND).setPackage(p), link, Context.BIND_AUTO_CREATE); }
        catch (SecurityException e) { state = NEED_ACCESS; }
        if (!bound && state == WAITING) { state = NEED_ACCESS; unbind(); }
    }

    /** Gọi đều đặn: Waze Mod có thể được cài, mở hoặc cấp quyền sau khi EVLauncher đã chạy. */
    void check() {
        long now = SystemClock.elapsedRealtime();
        if (state == LIVE) { if (at > 0 && !current()) { clear(); at = 0; host.onWaze(); } return; }
        if (now < next) return;
        next = now + RETRY;
        if (remote != null) { fetch(); return; }
        if (bound) { unbind(); bound = false; }
        start();
    }

    /** km/h Waze Mod vừa gửi, -1 nếu không có hoặc đã cũ. */
    boolean current() { return at > 0 && SystemClock.elapsedRealtime()-at < 4000; }
    int freshSpeed() { return state == LIVE && SystemClock.elapsedRealtime() - at < 4000 ? speed : -1; }

    void stop() {
        if (state == LIVE) state = WAITING;
        if (remote != null) try { call(5, true).recycle(); } catch (Exception e) { /* Waze Mod đã tắt. */ }
        if (bound) unbind();
        remote = null;
        bound = false;
        heard = 0;
        clear();
    }

    private void unbind() { try { c.unbindService(link); } catch (IllegalArgumentException e) { /* Chưa gắn. */ } }

    private void clear() { at=0; limit = 0; speed = -1; route = null; zone = null; over = false; signs = new ArrayList<>(); }

    private final ServiceConnection link = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            remote = b;
            fetch();
        }
        @Override public void onServiceDisconnected(ComponentName n) { remote = null; heard = 0; clear(); state = WAITING; host.onWaze(); }
        @Override public void onNullBinding(ComponentName n) { state = NEED_ACCESS; host.onWaze(); }
    };

    private void fetch() {
        try {
            Parcel r = call(3, false);
            try { read(r.readInt() != 0 ? Bundle.CREATOR.createFromParcel(r) : null); } finally { r.recycle(); }
            call(4, true).recycle();
            state = LIVE;
        } catch (SecurityException e) {
            state = NEED_ACCESS;
        } catch (Exception e) {
            Log.w("EVLauncher", "Waze Mod", e);
            state = WAITING;
        }
        host.onWaze();
    }

    private Parcel call(int code, boolean withListener) throws android.os.RemoteException {
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(DATA);
            if (withListener) in.writeStrongBinder(listener);
            remote.transact(code, in, out, 0);
            out.readException();
            return out;
        } catch (RuntimeException | android.os.RemoteException e) {
            out.recycle();
            throw e;
        } finally { in.recycle(); }
    }

    private final Binder listener = new Binder() {
        { attachInterface(null, LISTENER); }
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
            if (code != 2 && code != 3) return super.onTransact(code, in, out, flags);
            in.enforceInterface(LISTENER);
            final Bundle b = code == 2 && in.readInt() != 0 ? Bundle.CREATOR.createFromParcel(in) : null;
            final boolean revoked = code == 3;
            main.post(new Runnable() { @Override public void run() {
                if (remote == null) return;
                if (revoked) { clear(); state = NEED_ACCESS; } else { state = LIVE; heard++; read(b); }
                host.onWaze();
            } });
            return true;
        }
    };

    private static Route route(Bundle b) {
        Route r = new Route();
        r.turn = b.getInt("turn", 0);
        r.then = b.getInt("then_turn", 0);
        r.meters = b.getInt("turn_distance_m", -1);
        r.exit = b.getInt("roundabout_exit", 0);
        r.street = b.getString("next_street", "");
        r.clock = b.getString("eta_clock", "");
        r.minutes = b.getInt("eta_minutes", -1);
        r.left = b.getInt("remaining_m", -1);
        Parcelable[] all = b.getParcelableArray("lanes");
        if (all != null) {
            List<int[]> l = new ArrayList<>();
            for (Parcelable a : all) if (a instanceof Bundle && l.size() < 8)
                l.add(new int[]{((Bundle) a).getInt("directions", 0), ((Bundle) a).getInt("recommended", 0)});
            r.lanes = l.toArray(new int[0][]);
        }
        return r;
    }

    void read(Bundle b) {
        clear();
        if (b == null) return;
        at = SystemClock.elapsedRealtime();
        try {
            limit = Math.max(0, b.getInt("speed_limit", 0));
            over = b.getBoolean("overspeed", false);
            speed = b.getInt("speed", -1);
            if (b.getBoolean("avg_zone", false)) {
                zone = new Zone();
                zone.left = b.getInt("avg_remaining_m", -1);
                zone.advise = b.getInt("avg_recommended_speed", 0);
            }
            if (b.getBoolean("navigating", false)) route = route(b);
            Parcelable[] all = b.getParcelableArray("alerts");
            if (all != null) for (Parcelable a : all) if (a instanceof Bundle) {
                Bundle x = (Bundle) a;
                int type = x.getInt("type", 0);
                if (type > 1) signs.add(new Sign(type, x.getInt("value", 0), x.getInt("distance_m", -1), x.getInt("jam_delay_min", 0)));
            }
        } catch (RuntimeException e) { Log.w("EVLauncher", "bản tin Waze Mod", e); }
    }
}

