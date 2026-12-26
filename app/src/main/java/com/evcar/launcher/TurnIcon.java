package com.evcar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Mũi tên chỉ đường và hàng làn đường, theo mã của Waze Mod. */
final class TurnIcon extends View {
    private static final int INK = 0xFFFFFFFF, DIM = 0xFFAAB4BA, DARK = 0xFF06210F, GOOD = 0xFF4BE08F, CELL = 0x1FFFFFFF;
    /** Góc của từng bit hướng trong một làn: 1 thẳng, 2 chếch trái, 4 trái, 8 ngoặt trái, 16, 32, 64 là bên phải, 128 quay đầu. */
    private static final int[] BITS = {0, -45, -90, -135, 45, 90, 135, 180};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int turn, exit;
    private int[][] lanes;

    TurnIcon(Context c) { super(c); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true); }

    void turn(int turn, int exit) {
        if (this.turn == turn && this.exit == exit) return;
        this.turn = turn; this.exit = exit;
        invalidate();
    }

    void lanes(int[][] l) {
        if (lanes != null && java.util.Arrays.deepEquals(lanes, l)) return;
        boolean size = lanes == null || lanes.length != l.length;
        lanes = l;
        if (size) requestLayout();
        invalidate();
    }

    /** Góc rẽ theo mã, vòng xoay cũng dùng góc của lối ra. */
    static int angle(int turn) {
        switch (turn) {
            case 2: case 11: return -90;
            case 3: case 12: return 90;
            case 4: case 13: case 15: return -45;
            case 5: case 14: case 16: return 45;
            case 6: return -135;
            case 7: return 135;
            case 8: case 20: return 180;
            default: return 0;
        }
    }

    static boolean round(int turn) { return turn >= 10 && turn <= 12 || turn == 19 || turn == 20; }

    @Override protected void onMeasure(int w, int h) {
        if (lanes == null) { super.onMeasure(w, h); return; }
        float d = getResources().getDisplayMetrics().density;
        setMeasuredDimension(Math.round((lanes.length * 39 - 5) * d), Math.round(34 * d));
    }

    @Override protected void onDraw(Canvas c) {
        if (lanes != null) { drawLanes(c); return; }
        float s = Math.min(getWidth(), getHeight()) / 48f;
        c.save();
        c.scale(s, s);
        if (turn == 17) {
            p.setStyle(Paint.Style.FILL); p.setColor(INK);
            Path f = new Path(); f.moveTo(16, 8); f.lineTo(38, 16); f.lineTo(16, 24); f.close();
            c.drawPath(f, p); c.drawRect(12, 8, 16, 42, p);
        } else if (round(turn)) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setColor(INK);
            c.drawCircle(24, 24, 10, p); c.drawLine(24, 34, 24, 45, p);
            c.save(); c.rotate(angle(turn), 24, 24); c.drawLine(24, 14, 24, 9, p); head(c, p, 24, 2, 1); c.restore();
            if (exit > 0) { p.setStyle(Paint.Style.FILL); p.setTextSize(14); c.drawText(String.valueOf(exit), 24, 29, p); }
        } else arrow(c, p, angle(turn), 24, 24, 1, INK);
        c.restore();
    }

    private void drawLanes(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < lanes.length; i++) {
            int can = lanes[i][0], best = lanes[i][1];
            c.save();
            c.scale(d, d);
            c.translate(i * 39, 0);
            p.setStyle(Paint.Style.FILL);
            p.setColor(best != 0 ? GOOD : CELL);
            c.drawRoundRect(0, 0, 34, 34, 8, 8, p);
            // Làn nên đi thì chỉ vẽ hướng nên đi, cho dễ đọc khi liếc qua.
            int show = best != 0 ? best : can;
            for (int b = 0; b < BITS.length; b++) if ((show & 1 << b) != 0) arrow(c, p, BITS[b], 17, 17, .56f, best != 0 ? DARK : DIM, Integer.bitCount(show) > 1);
            c.restore();
        }
    }

    /** Mũi tên đi từ dưới lên rồi rẽ theo góc, quanh tâm x, y, khung 48 đơn vị nhân với z. */
    static void arrow(Canvas c, Paint p, int angle, float x, float y, float z, int color) { arrow(c, p, angle, x, y, z, color, false); }

    /** stem: nhiều hướng trong một làn thì dùng chung một thân ở giữa. */
    private static void arrow(Canvas c, Paint p, int angle, float x, float y, float z, int color, boolean stem) {
        c.save();
        c.translate(x, y);
        c.scale(z, z);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path l = new Path();
        if (angle == 180) {
            l.moveTo(9, 20); l.lineTo(9, -6);
            l.arcTo(-9, -15, 9, 3, 0, -180, false);
            l.lineTo(-9, 6);
            c.drawPath(l, p);
            c.rotate(180, -9, 6);
            head(c, p, -9, -4, 1);
        } else if (angle == 0) {
            c.drawLine(0, 20, 0, -8, p);
            head(c, p, 0, -19, 1);
        } else {
            double a = Math.toRadians(angle);
            boolean sharp = Math.abs(angle) > 90;
            float side = stem ? 0 : angle > 0 ? sharp ? -10 : -7 : sharp ? 10 : 7, len = sharp ? 20 : 15, ex = side + (float) Math.sin(a) * len, top = sharp ? -14 : stem ? 4 : -2, ey = top - (float) Math.cos(a) * len;
            l.moveTo(side, 20); l.lineTo(side, top); l.lineTo(ex, ey);
            c.drawPath(l, p);
            c.rotate(angle, ex, ey);
            head(c, p, ex, ey - 9, 1);
        }
        c.restore();
        p.setStyle(Paint.Style.FILL);
    }

    /** Đầu mũi tên hướng lên, đỉnh tại x, y. */
    private static void head(Canvas c, Paint p, float x, float y, float z) {
        Paint.Style was = p.getStyle();
        p.setStyle(Paint.Style.FILL);
        Path h = new Path();
        h.moveTo(x, y); h.lineTo(x + 9 * z, y + 12 * z); h.lineTo(x - 9 * z, y + 12 * z); h.close();
        c.drawPath(h, p);
        p.setStyle(was);
    }
}
