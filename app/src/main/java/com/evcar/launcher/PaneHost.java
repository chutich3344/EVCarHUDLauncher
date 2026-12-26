package com.evcar.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.view.MotionEvent;
import android.view.Surface;

import rikka.shizuku.Shizuku;

/** Đầu gọi của {@link PaneHostService}: theo dõi Shizuku, xin quyền và gửi lệnh. */
final class PaneHost {
    static final int MISSING = 0, STOPPED = 1, ASK = 2, STARTING = 3, READY = 4;
    static final String SHIZUKU = "moe.shizuku.privileged.api";
    static final String SECURE = "android.permission.WRITE_SECURE_SETTINGS";
    /** Tăng khi sửa PaneHostService để Shizuku thay dịch vụ cũ. */
    private static final int VERSION = 12;
    private static PaneHost one;

    interface Watcher { void onHostState(); }

    private final Context app;
    private final Handler ui = new Handler(Looper.getMainLooper());
    final Handler work;
    private Watcher watcher;
    private IBinder binder;
    private boolean binding;

    static PaneHost get(Context c) {
        if (one == null) { one = new PaneHost(c.getApplicationContext()); one.listen(); }
        return one;
    }

    private PaneHost(Context app) {
        this.app = app;
        HandlerThread t = new HandlerThread("evl-panes");
        t.start();
        work = new Handler(t.getLooper());
    }

    /** Thư viện Shizuku hỏng trên máy này thì chỉ mất phần chạy app trong ô, launcher vẫn mở được. */
    private void listen() {
        try { listenShizuku(); } catch (RuntimeException | LinkageError e) { android.util.Log.e("EVLauncher", "Shizuku", e); }
    }

    private void listenShizuku() {
        Shizuku.addRequestPermissionResultListener(new Shizuku.OnRequestPermissionResultListener() {
            @Override public void onRequestPermissionResult(int code, int result) { connect(); }
        });
        Shizuku.addBinderDeadListener(new Shizuku.OnBinderDeadListener() {
            @Override public void onBinderDead() { attach(null); }
        });
        Shizuku.addBinderReceivedListenerSticky(new Shizuku.OnBinderReceivedListener() {
            @Override public void onBinderReceived() { connect(); }
        });
    }

    void watch(Watcher w) { watcher = w; }
    void unwatch(Watcher w) { if (watcher == w) watcher = null; }

    boolean ready() { return binder != null; }

    int state() {
        if (binder != null) return READY;
        try {
            if (Shizuku.pingBinder()) return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ? STARTING : ASK;
        } catch (RuntimeException | LinkageError e) { /* Shizuku vừa tắt. */ }
        try { app.getPackageManager().getPackageInfo(SHIZUKU, 0); return STOPPED; }
        catch (PackageManager.NameNotFoundException e) { return MISSING; }
    }

    void ask() {
        try { Shizuku.requestPermission(1); } catch (RuntimeException | LinkageError e) { tell(); }
    }

    /** Nối dịch vụ khi Shizuku đang chạy và đã được cho phép. Gọi nhiều lần cũng được. */
    void connect() {
        if (state() == STARTING && !binding) {
            try {
                binding = true;
                Shizuku.bindUserService(new Shizuku.UserServiceArgs(new ComponentName(app.getPackageName(), PaneHostService.class.getName()))
                        .daemon(false).processNameSuffix("panes").version(VERSION), link);
            } catch (RuntimeException | LinkageError e) { binding = false; }
        }
        tell();
    }

    private final ServiceConnection link = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) { binding = false; attach(b != null && b.pingBinder() ? b : null); }
        @Override public void onServiceDisconnected(ComponentName n) { binding = false; attach(null); }
    };

    /** Bài kiểm tra cũng dùng cửa này để thay dịch vụ thật. */
    void attach(IBinder b) {
        if (b == null) binding = false;
        binder = b;
        if (b != null && !kept()) work.post(new Runnable() { @Override public void run() { call(PaneHostService.KEEP, Parcel.obtain(), true); } });
        tell();
    }

    /** Lần thiết lập đầu đã xong và đã được giữ lại cho những lần sau. */
    boolean kept() {
        PackageManager pm = app.getPackageManager();
        return pm.checkPermission(SECURE, app.getPackageName()) == PackageManager.PERMISSION_GRANTED
                && pm.checkPermission(SECURE, SHIZUKU) == PackageManager.PERMISSION_GRANTED;
    }

    /** Bật sẵn Gỡ lỗi qua Wi-Fi để trong Shizuku chỉ còn một nút phải bấm. false nếu chưa có quyền. */
    boolean wake() {
        try {
            android.content.ContentResolver r = app.getContentResolver();
            return android.provider.Settings.Global.putInt(r, "adb_enabled", 1) & android.provider.Settings.Global.putInt(r, "adb_wifi_enabled", 1);
        } catch (SecurityException e) { return false; }
    }

    private void tell() { ui.post(new Runnable() { @Override public void run() { if (watcher != null) watcher.onHostState(); } }); }

    static final class Result { int value; String error; }

    private Result call(int code, Parcel in, boolean wait) {
        Result r = new Result();
        IBinder b = binder;
        Parcel out = wait ? Parcel.obtain() : null;
        try {
            if (b == null) { r.error = "Shizuku đã tắt"; return r; }
            if (!b.transact(code, in, out, wait ? 0 : IBinder.FLAG_ONEWAY)) r.error = "Dịch vụ không nhận lệnh " + code;
            else if (wait) { r.value = out.readInt(); r.error = out.readString(); }
        } catch (android.os.RemoteException | RuntimeException e) { r.error = String.valueOf(e); }
        finally { in.recycle(); if (out != null) out.recycle(); }
        return r;
    }

    private static Parcel args(int id) { Parcel p = Parcel.obtain(); p.writeInt(id); return p; }

    private static void put(Parcel p, Surface s) {
        boolean on = s != null && s.isValid();
        p.writeInt(on ? 1 : 0);
        if (on) s.writeToParcel(p, 0);
    }

    Result open(String component, int w, int h, int dpi, Surface s) {
        Parcel p = Parcel.obtain();
        p.writeString(component);
        p.writeInt(w); p.writeInt(h); p.writeInt(dpi);
        put(p, s);
        return call(PaneHostService.OPEN, p, true);
    }
    void surface(int id, Surface s) { Parcel p = args(id); put(p, s); call(PaneHostService.SURFACE, p, true); }
    void size(int id, int w, int h, int dpi) { Parcel p = args(id); p.writeInt(w); p.writeInt(h); p.writeInt(dpi); call(PaneHostService.SIZE, p, true); }
    void touch(int id, MotionEvent e) { Parcel p = args(id); e.writeToParcel(p, 0); call(PaneHostService.TOUCH, p, false); }
    void back(int id) { call(PaneHostService.BACK, args(id), false); }
    void close(int id) { call(PaneHostService.CLOSE, args(id), true); }
    void settle(int id) { call(PaneHostService.SETTLE, args(id), true); }
    /** Lỗi đường truyền không tính là app đã đóng. */
    boolean alive(int id) { Result r = call(PaneHostService.ALIVE, args(id), true); return r.error != null || r.value == 1; }
}
