package com.evcar.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ResolveInfo;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Log;
import java.util.List;

/**
 * Đọc khoảng cách tới xe trước từ xADAS, qua mục "Chia sẻ dữ liệu với ứng dụng khác" của app đó. Người lái phải cho phép
 * EVLauncher ngay trong xADAS. Chưa được thử với xADAS thật, nên mọi số lạ đều bị bỏ qua.
 */
final class XadasLink {
    interface Host { void onXadas(); }

    static final int MISSING = 0, WAITING = 1, NEED_ACCESS = 2, OFF = 3, OLD = 4, LIVE = 5;
    static final String APP = "com.kaibatech.drivedeck.xadas";
    private static final String LINK = APP + ".link.IXadasLink", LISTENER = APP + ".link.IXadasLinkListener";
    private static final String BIND = APP + ".action.BIND_LINK", MANAGE = APP + ".action.MANAGE_LINK";
    private static final long RETRY = 5000;
    private static final int VERSION = 1, JOIN = 2, LEAVE = 3, NOW = 4;
    private final Context c;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    int state = MISSING;
    /** null khi xADAS không đo hoặc không có xe phía trước nào đáng nói. */
    LaneLink.State now;
    private IBinder remote;
    private boolean bound, on;
    private long next;

    XadasLink(Context c, Host host) { this.c = c; this.host = host; }

    private static String provider(Context c) {
        List<ResolveInfo> all = c.getPackageManager().queryIntentServices(new Intent(BIND), 0);
        return all.isEmpty() ? null : all.get(0).serviceInfo.packageName;
    }

    /** Màn cho phép của xADAS, null khi máy chưa cài. */
    static Intent access(Context c) {
        Intent i = new Intent(MANAGE).setPackage(APP);
        return i.resolveActivity(c.getPackageManager()) != null ? i : c.getPackageManager().getLaunchIntentForPackage(APP);
    }

    void start() {
        on = true;
        if (bound) return;
        String p = provider(c);
        if (p == null) { state = MISSING; return; }
        state = WAITING;
        try { bound = c.bindService(new Intent(BIND).setPackage(p), link, Context.BIND_AUTO_CREATE); }
        catch (SecurityException e) { state = NEED_ACCESS; }
        if (!bound) unbind();
    }

    /** xADAS có thể được cài, mở hoặc cho phép sau khi EVLauncher đã chạy. */
    void check() {
        long t = SystemClock.elapsedRealtime();
        if (state == LIVE || t < next) return;
        next = t + RETRY;
        if (remote != null) { join(); return; }
        if (bound) { unbind(); bound = false; }
        start();
    }

    void stop() {
        on = false;
        if (remote != null) try { call(LEAVE, true).recycle(); } catch (Exception e) { /* xADAS đã tắt. */ }
        if (bound) unbind();
        bound = false;
        remote = null;
        now = null;
        if (state == LIVE) state = WAITING;
    }

    private void unbind() { try { c.unbindService(link); } catch (IllegalArgumentException e) { /* Chưa gắn. */ } }

    private final ServiceConnection link = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) { if (!on) return; remote = b; join(); }
        @Override public void onServiceDisconnected(ComponentName n) { remote = null; now = null; state = WAITING; host.onXadas(); }
        @Override public void onNullBinding(ComponentName n) { state = NEED_ACCESS; host.onXadas(); }
    };

    private void join() {
        try {
            Parcel r = call(VERSION, false);
            int version = r.readInt();
            r.recycle();
            if (version < 1) state = OLD;
            else {
                r = call(JOIN, true);
                int ok = r.readInt();
                r.recycle();
                access(ok);
            }
        } catch (SecurityException e) { state = NEED_ACCESS; now = null;
        } catch (Exception e) { Log.w("EVLauncher", "xADAS", e); state = WAITING; now = null; }
        host.onXadas();
    }

    /** 1 được phép, 4 mục chia sẻ đang tắt, còn lại là chưa cho phép. */
    private void access(int ok) throws Exception {
        state = ok == 1 ? LIVE : ok == 4 ? OFF : NEED_ACCESS;
        now = null;
        if (ok != 1) return;
        Parcel r = call(NOW, false);
        try { if (r.readInt() != 0) now = read(r); } finally { r.recycle(); }
    }

    /** Số byte, tình trạng (1 đang đo), khoảng cách m, một số chưa rõ, kết luận (1 an toàn, 2 quá gần), một số chưa rõ, khoảng cách tối thiểu m. */
    static LaneLink.State read(Parcel p) {
        int from = p.dataPosition(), size = p.readInt();
        int[] v = new int[6];
        for (int i = 0; i < v.length; i++) v[i] = p.dataPosition() - from + 4 <= size ? p.readInt() : 0;
        if (v[0] != 1 || v[1] <= 0 || v[1] > 300) return null;
        LaneLink.State s = new LaneLink.State();
        s.run = s.scan = true;
        s.dist = v[1];
        s.level = v[3] == 2 ? 2 : 0;
        s.gap = v[5] > 0 && v[5] <= 300 ? v[5] : 0;
        s.say = v[3] == 2 ? "Quá sát xe trước" : v[3] == 1 ? "Khoảng cách an toàn" : "Xe phía trước";
        return s;
    }

    private Parcel call(int code, boolean withListener) throws android.os.RemoteException {
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(LINK);
            if (withListener) in.writeStrongBinder(listener);
            remote.transact(code, in, out, 0);
            out.readException();
            return out;
        } catch (RuntimeException | android.os.RemoteException e) { out.recycle(); throw e;
        } finally { in.recycle(); }
    }

    private final Binder listener = new Binder() {
        { attachInterface(null, LISTENER); }
        @Override protected boolean onTransact(final int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
            if (code < 1 || code > 3) return super.onTransact(code, in, out, flags);
            in.enforceInterface(LISTENER);
            final int ok = code == 3 ? in.readInt() : 0;
            final LaneLink.State got = code == 1 && in.readInt() != 0 ? read(in) : null;
            // 2 là sự kiện khác, EVLauncher không dùng.
            if (code == 2) return true;
            main.post(new Runnable() { @Override public void run() {
                if (remote == null) return;
                if (code == 1) { state = LIVE; now = got; }
                else try { access(ok); } catch (Exception e) { state = WAITING; now = null; }
                host.onXadas();
            } });
            return true;
        }
    };
}
