package com.lane.dualtest;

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

public final class WazeLink {
    public static final int MISSING = 0, WAITING = 1, NEED_ACCESS = 2, LIVE = 3;
    private static final String DATA = "com.wazemod.api.IWazeModData";
    private static final String LISTENER = "com.wazemod.api.IWazeModListener";
    private static final String BIND = "com.wazemod.api.action.BIND";
    private static final String ACCESS = "com.wazemod.api.action.REQUEST_ACCESS";

    public static final class Sign {
        public final int type, value, meters, late;
        public Sign(int type, int value, int meters, int late) {
            this.type = type; this.value = value; this.meters = meters; this.late = late;
        }
    }

    public static final class Route {
        public int turn, then, meters = -1, exit, minutes = -1, left = -1;
        public String street = "", clock = "";
        public int[][] lanes = {};
    }

    public static final class Zone {
        public int left, advise;
    }

    public interface Host { void onWaze(); }

    private static final long RETRY = 10_000L;
    public int state = MISSING;
    public int limit = 0;
    public int speed = -1;
    public int heard = 0;
    public Route route = null;
    public Zone zone = null;
    public boolean over = false;
    public List<Sign> signs = new ArrayList<>();

    private final Context c;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    private IBinder remote;
    private boolean bound;
    private long at, next;

    public WazeLink(Context c, Host host) {
        this.c = c.getApplicationContext();
        this.host = host;
    }

    public boolean silent() { return state == LIVE && at == 0; }

    public static List<String> hosts(Context c) {
        List<String> all = new ArrayList<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentServices(new Intent(BIND), 0)) {
            if (!all.contains(r.serviceInfo.packageName)) all.add(r.serviceInfo.packageName);
        }
        return all;
    }

    public static String provider(Context c) {
        List<String> all = hosts(c);
        String picked = LauncherPrefs.INSTANCE.getWazeHost(c);
        return all.isEmpty() ? null : (all.contains(picked) ? picked : all.get(0));
    }

    public static Intent accessIntent(Context c) {
        String p = provider(c);
        return p == null ? null : new Intent(ACCESS).setPackage(p);
    }

    public void start() {
        if (bound) return;
        String p = provider(c);
        if (p == null) { state = MISSING; return; }
        state = WAITING;
        try { bound = c.bindService(new Intent(BIND).setPackage(p), link, Context.BIND_AUTO_CREATE); }
        catch (SecurityException e) { state = NEED_ACCESS; }
        if (!bound && state == WAITING) { state = NEED_ACCESS; unbind(); }
    }

    public void check() {
        long now = SystemClock.elapsedRealtime();
        if (state == LIVE || now < next) return;
        next = now + RETRY;
        if (remote != null) { fetch(); return; }
        if (bound) { unbind(); bound = false; }
        start();
    }

    public int freshSpeed() { return state == LIVE && SystemClock.elapsedRealtime() - at < 4000L ? speed : -1; }

    public void stop() {
        if (state == LIVE) state = WAITING;
        if (remote != null) { try { call(5, true).recycle(); } catch (Exception ignored) { } }
        if (bound) unbind();
        remote = null; bound = false; heard = 0; clear();
    }

    private void unbind() { try { c.unbindService(link); } catch (Exception ignored) { } }
    private void clear() { limit = 0; speed = -1; route = null; zone = null; over = false; signs = new ArrayList<>(); }

    private final ServiceConnection link = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) { remote = b; fetch(); }
        @Override public void onServiceDisconnected(ComponentName n) { remote = null; heard = 0; clear(); state = WAITING; host.onWaze(); }
        @Override public void onNullBinding(ComponentName n) { state = NEED_ACCESS; host.onWaze(); }
    };

    private void fetch() {
        try {
            Parcel r = call(3, false);
            try { read(r.readInt() != 0 ? Bundle.CREATOR.createFromParcel(r) : null); } finally { r.recycle(); }
            call(4, true).recycle();
            state = LIVE;
        } catch (SecurityException e) { state = NEED_ACCESS; }
        catch (Exception e) { Log.w("EVLauncher", "Waze Mod bind error", e); state = WAITING; }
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
        } catch (RuntimeException | android.os.RemoteException e) { out.recycle(); throw e; }
        finally { in.recycle(); }
    }

    private final Binder listener = new Binder() {
        { attachInterface(null, LISTENER); }
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
            if (code != 2 && code != 3) return super.onTransact(code, in, out, flags);
            in.enforceInterface(LISTENER);
            final Bundle b = code == 2 && in.readInt() != 0 ? Bundle.CREATOR.createFromParcel(in) : null;
            final boolean revoked = code == 3;
            main.post(() -> {
                if (remote == null) return;
                if (revoked) { clear(); state = NEED_ACCESS; } else { state = LIVE; heard++; read(b); }
                host.onWaze();
            });
            return true;
        }
    };

    private static Route parseRoute(Bundle b) {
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
            for (Parcelable a : all) {
                if (a instanceof Bundle && l.size() < 8) {
                    Bundle lb = (Bundle) a;
                    l.add(new int[]{lb.getInt("directions", 0), lb.getInt("recommended", 0)});
                }
            }
            r.lanes = l.toArray(new int[0][]);
        }
        return r;
    }

    private void read(Bundle b) {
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
            if (b.getBoolean("navigating", false)) route = parseRoute(b);
            Parcelable[] all = b.getParcelableArray("alerts");
            if (all != null) {
                for (Parcelable a : all) {
                    if (a instanceof Bundle) {
                        Bundle x = (Bundle) a;
                        int type = x.getInt("type", 0);
                        if (type > 1) {
                            signs.add(new Sign(type, x.getInt("value", 0), x.getInt("distance_m", -1), x.getInt("jam_delay_min", 0)));
                        }
                    }
                }
            }
        } catch (RuntimeException e) { Log.w("EVLauncher", "Waze Mod payload error", e); }
    }
}
