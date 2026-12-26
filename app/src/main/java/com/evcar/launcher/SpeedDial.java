package com.evcar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Mặt tốc độ: biển giới hạn ở giữa, cung tốc độ bao quanh, số tốc độ ở dưới. Chưa có giới hạn thì số nằm giữa cung. */
final class SpeedDial extends View {
    /** Cỡ gốc theo dp; hình được vẽ trên khung 120 × 172 rồi phóng 1,2 lần. */
    static final int WIDE = 144, HIGH = 206;
    private static final float TOP = 120, START = 135, SWEEP = 270;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF(10, 10, 110, 110);
    private final float unit;
    private int speed = -1;
    int limit;
    private boolean hot;

    SpeedDial(Context c, float zoom) {
        super(c);
        unit = 1.2f * zoom * c.getResources().getDisplayMetrics().density;
        p.setTextAlign(Paint.Align.CENTER);
        show(-1, 0, false);
    }

    void show(int speed, int limit, boolean hot) {
        if ((this.limit > 0) != (limit > 0)) requestLayout();
        this.speed = speed; this.limit = limit; this.hot = hot;
        setContentDescription(speed < 0 ? "--" : String.valueOf(speed));
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(Math.round(120 * unit), Math.round((limit > 0 ? 172 : 120) * unit)); }

    private static float part(int v) { return Math.max(0, Math.min(1, v / TOP)); }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.scale(unit, unit);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(7);
        p.setColor(0x2BFFFFFF);
        c.drawArc(arc, START, SWEEP, false, p);
        if (speed > 0) {
            p.setColor(hot ? 0xFFFFFFFF : 0xFF4BE08F);
            c.drawArc(arc, START, SWEEP * part(speed), false, p);
        }
        int soft = hot ? 0xFFFFFFFF : 0xFFC3CBD0;
        String under = hot && limit > 0 ? getContext().getString(R.string.speed_past, speed - limit) : getContext().getString(R.string.kmh);
        String now = speed < 0 ? "--" : String.valueOf(speed);
        if (limit > 0) {
            double a = Math.toRadians(START + SWEEP * part(limit));
            float x = (float) Math.cos(a), y = (float) Math.sin(a);
            p.setColor(hot ? 0xFFFFC021 : 0xFFFF4A3D);
            p.setStrokeWidth(5);
            c.drawLine(60 + 44.5f * x, 60 + 44.5f * y, 60 + 54.5f * x, 60 + 54.5f * y, p);
            p.setStyle(Paint.Style.FILL);
            if (hot) disc(c, 42, 0xFFFFFFFF);
            disc(c, 39.5f, 0xFFD3202F);
            disc(c, 31, 0xFFFFFFFF);
            text(c, String.valueOf(limit), limit > 99 ? 29 : 35, 72.5f, 0xFF111111, true);
            text(c, now, 44, 145, 0xFFFFFFFF, true);
            text(c, under, 14, 160, soft, hot);
        } else {
            p.setStyle(Paint.Style.FILL);
            text(c, now, 46, 69, 0xFFFFFFFF, true);
            text(c, under, 14, 88, soft, false);
        }
        c.restore();
    }

    private void disc(Canvas c, float r, int color) { p.setColor(color); c.drawCircle(60, 60, r, p); }

    private void text(Canvas c, String t, float size, float y, int color, boolean bold) {
        p.setColor(color);
        p.setTextSize(size);
        p.setFakeBoldText(false);
        p.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        c.drawText(t, 60, y, p);
    }
}
