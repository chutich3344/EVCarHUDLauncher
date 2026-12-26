package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** Sơ đồ thu nhỏ của các ô, có số thứ tự. Ô đang chọn được tô màu. */
@SuppressLint("ViewConstructor")
final class PaneMap extends View {
    interface Host { void onSelect(int position); }

    private final int mode, bg, on, onInk, off, offInk;
    private final float[] ratios;
    private final Host host;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int active;

    /** host null: chỉ để xem, ví dụ trong bảng chọn cách xếp. active âm: không tô ô nào. */
    PaneMap(Context c, int mode, float[] ratios, int active, Theme t, int bg, int off, Host host) {
        super(c);
        this.mode = mode;
        this.ratios = ratios;
        this.host = host;
        this.bg = bg;
        this.off = off;
        on = t.accent;
        onInk = t.onAccent;
        offInk = t.ink;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        setActive(active);
    }

    void setActive(int position) {
        active = position;
        if (host != null) setContentDescription(getResources().getString(R.string.map, position + 1));
        invalidate();
    }

    private LayoutMath math() { return LayoutMath.compute(mode, ratios, Math.max(1, getWidth()), Math.max(1, getHeight()), dp(3)); }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(bg);
        LayoutMath m = math();
        for (int i = 0; i < m.panes.length; i++) {
            int[] q = m.panes[i];
            paint.setColor(i == active ? on : off);
            c.drawRoundRect(q[0], q[1], q[2], q[3], dp(4), dp(4), paint);
            paint.setColor(i == active ? onInk : offInk);
            paint.setTextSize(Math.min(dp(16), Math.min(q[2] - q[0], q[3] - q[1]) * 0.8f));
            c.drawText(String.valueOf(i + 1), (q[0] + q[2]) / 2f,
                    (q[1] + q[3]) / 2f - (paint.ascent() + paint.descent()) / 2, paint);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (host == null) return false;
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        // Lấy ô gần ngón tay nhất, vì mỗi hình trong sơ đồ khá nhỏ.
        int[][] p = math().panes;
        int best = 0;
        float near = Float.MAX_VALUE;
        for (int i = 0; i < p.length; i++) {
            float dx = Math.max(0, Math.max(p[i][0] - e.getX(), e.getX() - p[i][2]));
            float dy = Math.max(0, Math.max(p[i][1] - e.getY(), e.getY() - p[i][3]));
            if (dx + dy < near) { near = dx + dy; best = i; }
        }
        host.onSelect(best);
        return true;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
