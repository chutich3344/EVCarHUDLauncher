package com.evcar.launcher.auto;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Hình của một app thật chạy trong ô. Mọi lệnh đi qua luồng nền của PaneHost theo đúng thứ tự. */
@SuppressLint("ViewConstructor")
final class HostedView extends SurfaceView implements SurfaceHolder.Callback, Fingers.Out {
    interface Host { void onOpen(HostedView v); void onGone(HostedView v, String error); }

    private static final int CHECK = 3000;
    private final PaneHost host;
    private final String component;
    private final int dpi;
    private final Host owner;
    final Fingers fingers = new Fingers(this);
    private long downAt;
    /** Chỉ luồng nền ghi; 0 là chưa mở. */
    private volatile int id;
    private volatile boolean closed, visible;

    HostedView(Context c, PaneHost host, String component, Host owner) {
        super(c);
        this.host = host;
        this.component = component;
        this.owner = owner;
        dpi = c.getResources().getDisplayMetrics().densityDpi;
        getHolder().addCallback(this);
    }

    @Override public void surfaceCreated(SurfaceHolder h) { }

    @Override public void surfaceChanged(SurfaceHolder h, int format, final int w, final int height) {
        final Surface s = h.getSurface();
        // Ô hẹp hơn 360 dp thì app điện thoại vỡ bố cục, nên hạ mật độ điểm ảnh cho đủ chỗ.
        final int d = Math.max(80, Math.min(dpi, w * 160 / 360));
        visible = true;
        fingers.size(w, height);
        host.work.post(new Runnable() { @Override public void run() {
            if (closed || !visible) return;
            if (id != 0) { host.size(id, w, height, d); host.surface(id, s); return; }
            PaneHost.Result r = host.open(component, w, height, d, s);
            if (r.error != null || r.value == 0) { gone(r.error == null ? "" : r.error); return; }
            id = r.value;
            post(new Runnable() { @Override public void run() { if (!closed) owner.onOpen(HostedView.this); } });
            host.work.postDelayed(settle, 700);
            host.work.postDelayed(check, CHECK);
        } });
    }

    /** Hệ thống thu lại Surface ngay sau hàm này, nên chờ dịch vụ buông ra, nhưng không để treo màn hình. */
    @Override public void surfaceDestroyed(SurfaceHolder h) {
        visible = false;
        final CountDownLatch done = new CountDownLatch(1);
        host.work.postAtFrontOfQueue(new Runnable() { @Override public void run() { if (id != 0) host.surface(id, null); done.countDown(); } });
        try { done.await(400, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private final Runnable settle = new Runnable() { @Override public void run() { if (!closed && id != 0) host.settle(id); } };

    private final Runnable check = new Runnable() { @Override public void run() {
        if (closed || id == 0) return;
        if (visible && !host.alive(id)) { gone(null); return; }
        host.work.postDelayed(this, CHECK);
    } };

    private void gone(final String error) {
        post(new Runnable() { @Override public void run() { if (!closed) owner.onGone(HostedView.this, error); } });
    }

    void close() {
        if (closed) return;
        closed = true;
        host.work.removeCallbacks(settle);
        host.work.removeCallbacks(check);
        host.work.post(new Runnable() { @Override public void run() { if (id != 0) host.close(id); id = 0; } });
    }

    void back() { if (id != 0) host.back(id); }

    /** Chỉ bản cài tay nhận chạm thật từ màn xe. Dựng lại sự kiện theo toạ độ của ô. */
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (id == 0) return true;
        int n = e.getPointerCount();
        MotionEvent.PointerProperties[] who = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] at = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            e.getPointerProperties(i, who[i] = new MotionEvent.PointerProperties());
            at[i] = new MotionEvent.PointerCoords();
            at[i].x = e.getX(i); at[i].y = e.getY(i); at[i].pressure = e.getPressure(i); at[i].size = e.getSize(i);
        }
        MotionEvent out = MotionEvent.obtain(e.getDownTime(), e.getEventTime(), e.getAction(), n, who, at, e.getMetaState(), 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        host.touch(id, out);
        out.recycle();
        return true;
    }

    @Override public void send(int action, int n, float x0, float y0, float x1, float y1) {
        if (id == 0) return;
        long now = SystemClock.uptimeMillis();
        if (action == Fingers.DOWN) downAt = now;
        MotionEvent.PointerProperties[] who = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] at = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            who[i] = new MotionEvent.PointerProperties();
            who[i].id = i;
            who[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            at[i] = new MotionEvent.PointerCoords();
            at[i].x = i == 0 ? x0 : x1; at[i].y = i == 0 ? y0 : y1;
            at[i].pressure = 1; at[i].size = 1;
        }
        MotionEvent e = MotionEvent.obtain(downAt, now, action, n, who, at, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        host.touch(id, e);
        e.recycle();
    }
}
