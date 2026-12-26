package com.evcar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Vẽ biển báo theo loại cảnh báo của Waze Mod. */
final class SignIcon extends View {
    private static final int RED = 0xFFD3202F, YELLOW = 0xFFFFD21F, BLUE = 0xFF1660B8, INK = 0xFF111111;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int type, value;

    SignIcon(Context c) { super(c); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true); }

    void show(int type, int value) {
        if (this.type == type && this.value == value) return;
        this.type = type; this.value = value;
        invalidate();
    }

    static String name(Context c, int type) {
        String[] all = c.getResources().getStringArray(R.array.signs);
        return type > 1 && type <= all.length ? all[type - 1] : c.getString(R.string.sign_other);
    }

    /** Hướng bị cấm của từng biển: L trái, R phải, S thẳng, U quay đầu. */
    private static String banned(int type) {
        switch (type) {
            case 28: case 72: return "L";
            case 29: case 73: return "R";
            case 30: case 74: return "U";
            case 31: return "S";
            case 39: case 68: return "LR";
            case 65: return "SR";
            case 66: case 69: return "LU";
            case 67: return "LS";
            case 70: case 71: return "RU";
            default: return null;
        }
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 48f;
        c.save();
        c.scale(s, s);
        p.setStyle(Paint.Style.FILL);
        String no = banned(type);
        if (type == 8) { ring(c); text(c, value < 0 ? "--" : String.valueOf(value), value > 99 ? 15 : 19, INK, 24); }
        else if (type == 7 || type == 38) { disc(c, RED); p.setColor(0xFFFFFFFF); c.drawRect(11, 20, 37, 28, p); }
        else if (type == 9) { ring(c); p.setColor(RED); c.drawRoundRect(13, 19, 22, 31, 2, 2, p); p.setColor(INK); c.drawRoundRect(26, 19, 35, 31, 2, 2, p); }
        else if (type == 10 || type == 22 || type == 25) { disc(c, 0xFFFFFFFF); slash(c, 0xFF555555, true); }
        else if (no != null || type == 26 || type == 27) {
            ring(c);
            if (no == null) text(c, type == 26 ? "Ô tô" : "XM", 11, INK, 24);
            else for (int i = 0; i < no.length(); i++) {
                c.save();
                if (no.length() > 1) { c.translate(i == 0 ? -8 : 8, 0); c.scale(.8f, .8f, 24, 24); }
                way(c, no.charAt(i), INK);
                c.restore();
            }
            slash(c, RED, false);
        }
        else if (type >= 32 && type <= 34) { disc(c, BLUE); way(c, type == 32 ? 'S' : type == 33 ? 'R' : 'L', 0xFFFFFFFF); }
        else if (type == 2 || type == 3 || type >= 40 && type <= 46) {
            board(c); p.setColor(0xFFFFFFFF); c.drawRoundRect(17, 12, 31, 24, 3, 3, p); c.drawRoundRect(10, 16, 38, 35, 4, 4, p);
            p.setColor(type == 3 || type == 46 ? RED : BLUE); c.drawCircle(24, 25.5f, 6, p);
        }
        else if (type == 37 || type == 58) { board(c); way(c, 'S', 0xFFFFFFFF); }
        else if (type == 12 || type >= 19 && type <= 24 || type == 35 || type == 36) {
            board(c);
            text(c, type == 12 ? "Phí" : type == 19 ? "Ra" : type <= 21 ? "P" : type <= 24 ? "KDC" : type == 35 ? "Ô tô" : "XM", 14, 0xFFFFFFFF, 24);
            if (type == 24) slash(c, RED, true);
        }
        else { triangle(c); if (type == 59) arrow(c, 40, INK); else text(c, "!", 24, INK, 28); }
        c.restore();
    }

    private void slash(Canvas c, int color, boolean up) {
        p.setColor(color); p.setStrokeWidth(4);
        c.drawLine(11, up ? 37 : 11, 37, up ? 11 : 37, p);
    }

    private void way(Canvas c, char k, int color) { TurnIcon.arrow(c, p, k == 'L' ? -90 : k == 'R' ? 90 : k == 'U' ? 180 : 0, 24, 24, .62f, color); }

    private void disc(Canvas c, int color) { p.setColor(color); c.drawCircle(24, 24, 22, p); }
    private void ring(Canvas c) { disc(c, RED); p.setColor(0xFFFFFFFF); c.drawCircle(24, 24, 17, p); }
    private void board(Canvas c) { p.setColor(BLUE); c.drawRoundRect(3, 3, 45, 45, 7, 7, p); }
    private void text(Canvas c, String t, float size, int color, float y) { p.setColor(color); p.setTextSize(size); c.drawText(t, 24, y - (p.ascent() + p.descent()) / 2, p); }

    private void triangle(Canvas c) {
        Path t = new Path();
        t.moveTo(24, 6); t.lineTo(44, 41); t.lineTo(4, 41); t.close();
        p.setColor(YELLOW); c.drawPath(t, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(RED); c.drawPath(t, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void arrow(Canvas c, float turn, int color) {
        c.save(); c.rotate(turn, 24, 25);
        p.setColor(color); p.setStrokeWidth(4); c.drawLine(24, 34, 24, 20, p);
        Path h = new Path(); h.moveTo(24, 13); h.lineTo(31, 22); h.lineTo(17, 22); h.close(); c.drawPath(h, p);
        c.restore();
    }
}
