package com.lane.dualtest;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

public final class SpeedDialView extends View {
    private static final float TOP = 120f, START = 135f, SWEEP = 270f;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF(10, 10, 110, 110);
    private int speed = -1, limit = 0;
    private boolean hot = false;
    private int inkColor = 0xFFFFFFFF, accentColor = 0xFF3DBE8B;

    public SpeedDialView(Context c) { super(c); p.setTextAlign(Paint.Align.CENTER); }

    public void setColors(int ink, int accent) {
        if (inkColor == ink && accentColor == accent) return;
        inkColor = ink; accentColor = accent; invalidate();
    }

    public void show(int speed, int limit, boolean hot) {
        if (this.speed == speed && this.limit == limit && this.hot == hot) return;
        this.speed = speed; this.limit = limit; this.hot = hot; invalidate();
    }

    private static float part(int v) { return Math.max(0f, Math.min(1f, v / TOP)); }

    @Override protected void onDraw(Canvas c) {
        float scale = Math.min(getWidth() / 120f, getHeight() / 120f);
        if (scale <= 0f) return;
        c.save();
        c.translate((getWidth() - 120f * scale) / 2f, (getHeight() - 120f * scale) / 2f);
        c.scale(scale, scale);

        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(9f);
        p.setColor(0x2B888888); c.drawArc(arc, START, SWEEP, false, p);

        if (speed > 0) {
            p.setColor(hot ? 0xFFFF3B30 : accentColor);
            c.drawArc(arc, START, SWEEP * part(speed), false, p);
        }
        if (limit > 0) {
            double a = Math.toRadians(START + SWEEP * part(limit));
            float x = (float) Math.cos(a), y = (float) Math.sin(a);
            p.setColor(0xFFFF3B30); p.setStrokeWidth(5f);
            c.drawLine(60 + 43f * x, 60 + 43f * y, 60 + 55f * x, 60 + 55f * y, p);
        }

        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        p.setColor(hot ? 0xFFFF453A : inkColor);
        p.setTextSize(38f);
        c.drawText(speed < 0 ? "--" : String.valueOf(speed), 60f, 70f, p);

        p.setTypeface(android.graphics.Typeface.DEFAULT);
        p.setColor(hot ? 0xFFFF9F0A : 0xFF94A3B8);
        p.setTextSize(12f);
        String sub = (hot && limit > 0) ? ("+" + (speed - limit) + " km/h") : "km/h";
        c.drawText(sub, 60f, 92f, p);
        c.restore();
    }
}
