package com.evcar.launcher.auto;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Một ô trên màn xe: app thật, hoặc dòng chữ nói vì sao chưa có app. */
@SuppressLint("ViewConstructor")
final class PaneBox extends FrameLayout implements HostedView.Host {
    private final PaneHost host;
    private final String pkg, name;
    private final TextView note;
    private HostedView view;
    /** App vừa đóng hoặc lỗi: chờ người dùng chạm, không tự mở lại liên tục. */
    private boolean stopped;

    PaneBox(Context c, PaneHost host, String pkg, int name) {
        super(c);
        this.host = host;
        this.pkg = pkg;
        this.name = c.getString(name);
        int edge = Math.round(2 * c.getResources().getDisplayMetrics().density);
        setPadding(edge, edge, edge, edge);
        note = new TextView(c);
        note.setTextColor(Color.WHITE);
        note.setTextSize(18);
        note.setGravity(Gravity.CENTER);
        note.setPadding(edge * 8, 0, edge * 8, 0);
        addView(note, new LayoutParams(-1, -1));
        active(false);
    }

    void active(boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF0B1418);
        g.setStroke(Math.round(2 * getResources().getDisplayMetrics().density), on ? 0xFF35D0BA : 0xFF26353C);
        setBackground(g);
    }

    void refresh() {
        int s = host.state();
        if (s != PaneHost.READY) { drop(); stopped = false; }
        switch (s) {
            case PaneHost.MISSING: say(R.string.pane_missing); return;
            case PaneHost.STOPPED: say(R.string.pane_stopped); return;
            case PaneHost.ASK: say(R.string.pane_ask); return;
            case PaneHost.STARTING: say(R.string.pane_starting); return;
        }
        if (view != null || stopped) return;
        Intent i = getContext().getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null || i.getComponent() == null) { say(R.string.pane_no_app); return; }
        say(R.string.pane_opening);
        view = new HostedView(getContext(), host, i.getComponent().flattenToString(), this);
        addView(view, 0, new LayoutParams(-1, -1));
    }

    private void say(int text) { say(getContext().getString(text)); }
    private void say(String text) { note.setText(name + "\n" + text); note.setVisibility(VISIBLE); }

    private void drop() { if (view != null) { view.close(); removeView(view); view = null; } }

    @Override public void onOpen(HostedView v) { if (v == view) note.setVisibility(GONE); }

    @Override public void onGone(HostedView v, String error) {
        if (v != view) return;
        drop();
        stopped = true;
        say(error == null ? getContext().getString(R.string.pane_closed) : getContext().getString(R.string.pane_error, error));
    }

    void tap(float x, float y) {
        if (stopped) { stopped = false; refresh(); }
        else if (view != null) view.fingers.tap(x - view.getLeft(), y - view.getTop());
    }

    Fingers fingers() { return view == null ? null : view.fingers; }
    void back() { if (view != null) view.back(); }
    void close() { drop(); }
}
