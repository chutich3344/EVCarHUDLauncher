package com.evcar.launcher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.TextView;

/** Vài món dùng chung để dựng bảng bằng mã. */
final class Ui {
    final Context c;
    final Theme t;

    Ui(Context c, Theme t) { this.c = c; this.t = t; }

    int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    /** Nền có hiệu ứng khi chạm. */
    RippleDrawable touch(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(t.light ? 0x33000000 : 0x44FFFFFF), color == 0 ? null : shape(color, radius), shape(Color.WHITE, radius));
    }

    TextView text(String v, int sp, int color) {
        TextView x = new TextView(c);
        x.setText(v);
        x.setTextSize(sp);
        x.setTextColor(color);
        return x;
    }

    /** Trộn part phần của a vào b. */
    static int mix(int a, int b, float part) {
        return Color.rgb(Math.round(Color.red(a) * part + Color.red(b) * (1 - part)), Math.round(Color.green(a) * part + Color.green(b) * (1 - part)),
                Math.round(Color.blue(a) * part + Color.blue(b) * (1 - part)));
    }

    static void click(View v, final Runnable run) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { run.run(); } });
    }
}
