package com.evcar.launcher;

import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** V26 surface protocol hosted inside an ordinary Launcher pane. Cooperative guest only. */
final class SurfaceGuestPane extends FrameLayout {
    private SurfaceView frame;
    private TextView status;
    private Runnable touched;
    private Messenger remote;
    private final String clientId = java.util.UUID.randomUUID().toString();
    private boolean bound, ready, requested, allowed, closed;
    private int width, height, lastW, lastH, generation;
    private final Messenger replies = new Messenger(new Handler(Looper.getMainLooper(), m -> {
        if (m.what == 10) {
            try {
                Bundle b = m.getData();
                b.setClassLoader(SurfaceControlViewHost.SurfacePackage.class.getClassLoader());
                SurfaceControlViewHost.SurfacePackage p = b.getParcelable("surface");
                if (p != null) {
                    if (!closed && ready && allowed && requested && m.arg1==generation) {
                        frame.setChildSurfacePackage(p);
                        status.setVisibility(GONE);
                    } else { p.release(); }
                } else fail("Guest không gửi SurfacePackage");
            } catch (Exception e) { fail("Surface attach: " + e.getMessage()); }
        } else if (m.what == 11 && m.arg1==generation) fail(m.getData().getString("status","Guest lỗi"));
        else if (m.what == 12 && m.arg1==generation && allowed) touched.run();
        return true;
    }));
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName c, IBinder binder) {
            if (closed || !bound) return;
            remote = new Messenger(binder);
            status.setText("Đã nối LANE Guest");
            sendSize();
        }
        @Override public void onServiceDisconnected(ComponentName c) {
            remote = null; requested = false; fail("Guest mất kết nối • chạm để thử lại");
        }
        @Override public void onBindingDied(ComponentName c) {
            unbind(); fail("Guest đã dừng • chạm để nối lại");
        }
        @Override public void onNullBinding(ComponentName c) {
            unbind(); fail("Guest không hỗ trợ kết nối");
        }
    };

    SurfaceGuestPane(Context c, Runnable touched) {
        super(c); this.touched = touched;
        setBackgroundColor(0xff162635);
        status = new TextView(c); status.setTextColor(0xffffffff); status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        status.setText("LANE Surface Guest\nĐang chuẩn bị frame...");
        status.setOnClickListener(v -> retry());
        addView(status, new LayoutParams(-1,-1));
        frame = new SurfaceView(c);
        frame.setZOrderOnTop(true);
        frame.setVisibility(INVISIBLE);
        addView(frame, new LayoutParams(-1,-1));
        frame.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder h) { ready = true; frame.post(() -> sendSize()); }
            @Override public void surfaceChanged(SurfaceHolder h,int format,int w,int ht) { width=w; height=ht; sendSize(); }
            @Override public void surfaceDestroyed(SurfaceHolder h) { ready=false; releaseRemote(); }
        });
    }

    void setEnabledInPane(boolean enabled) {
        if (closed || allowed == enabled) return;
        allowed = enabled;
        if (enabled) retry();
        else {
            releaseRemote();
            frame.setVisibility(INVISIBLE);
            status.setText("LANE Surface Guest");
            status.setVisibility(VISIBLE);
        }
    }

    void retry() {
        if (closed || !allowed || !isAttachedToWindow()) return;
        if (!bound) {
            try {
                Intent i = new Intent().setComponent(new ComponentName(Apps.SURFACE_GUEST, Apps.SURFACE_CLASS + ".FrameService"));
                bound = getContext().bindService(i, connection, Context.BIND_AUTO_CREATE);
                if (!bound) { fail("Cài LANE Surface Guest V38 • chạm để nối lại"); return; }
            } catch (Exception e) { fail("Không nối được Guest: "+e.getMessage()); return; }
        }
        frame.setVisibility(VISIBLE);
        sendSize();
    }

    private void sendSize() {
        if (closed || !allowed || remote == null || !ready || width<=0 || height<=0) return;
        if (requested && width==lastW && height==lastH) return;
        try {
            IBinder token=frame.getHostToken();
            if (token==null || frame.getDisplay()==null) return;
            Message m=Message.obtain(null,requested?2:1); m.arg1=generation;
            Bundle b=new Bundle(); b.putBinder("token",token); b.putString("client",clientId);
            b.putInt("display",frame.getDisplay().getDisplayId()); b.putInt("w",width); b.putInt("h",height);
            m.setData(b);m.replyTo=replies;remote.send(m);requested=true;lastW=width;lastH=height;
        } catch (Exception e) { fail("Guest frame lỗi: "+e.getMessage()); }
    }
    private void releaseRemote() {
        if (remote!=null && requested) try { Message m=Message.obtain(null,3); m.arg1=generation; Bundle b=new Bundle(); b.putString("client",clientId);m.setData(b);remote.send(m); } catch(Exception ignored) {}
        requested=false;lastW=lastH=0;generation++;
    }
    private void fail(String why) {
        releaseRemote();
        frame.setVisibility(INVISIBLE);
        status.setText(why+"\nChạm để thử lại");status.setVisibility(VISIBLE);
    }
    private void unbind() {
        releaseRemote();
        if (bound) { try { getContext().unbindService(connection); } catch(Exception ignored) {} bound=false; }
        remote=null;
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); if(allowed) retry(); }
    @Override protected void onDetachedFromWindow() { unbind();super.onDetachedFromWindow(); }
    void close() { closed=true;unbind(); }
}