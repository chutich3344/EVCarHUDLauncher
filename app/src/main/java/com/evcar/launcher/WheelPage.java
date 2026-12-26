package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Trang nút vô lăng, vẽ theo vô lăng VF7: chạm nút trên hình, bấm nút thật trên xe, 3 giây sau tự lưu. */
@SuppressLint("ViewConstructor")
final class WheelPage extends LinearLayout implements MediaKeys.Learner {
    interface Host { boolean tell(String action); void onClose(); }

    static final long SAVE = 3000, WAIT = 10_000;
    private static final int IDLE = 0, ASKING = 1, GOT = 2, SAVED = 3, NONE = 4;
    /** Tâm từng nút trên hình 366 × 286. Thứ tự theo MediaKeys.BUTTONS. */
    private static final int[][] AT = {{98, 100}, {250, 100}, {174, 100}, {205, 240}, {174, 50}, {174, 150}, {103, 240}, {307, 240}};
    static final int[] NAMES = {R.string.key_prev, R.string.key_next, R.string.key_ok, R.string.key_voice, R.string.key_up, R.string.key_down, R.string.key_tel, R.string.key_src};
    private static final int[] SHOWN = {0, 1, 2, 3, 7};
    private static final String[] ACTS = {MediaKeys.PREV, MediaKeys.NEXT, MediaKeys.TOGGLE, MediaKeys.VOICE, MediaKeys.FIND, MediaKeys.PANE, MediaKeys.NOTHING};
    private static final int[] ACT_NAMES = {R.string.wheel_prev, R.string.wheel_next, R.string.wheel_toggle, R.string.wheel_voice, R.string.wheel_find, R.string.wheel_pane, R.string.wheel_nothing};

    private final Ui u;
    private final MediaKeys keys;
    private final Host host;
    private final FrameLayout pad;
    private final LinearLayout side, foot;
    private int chosen = -1, state, code, heard;
    private long heardAt, gap;

    WheelPage(Context c, Theme t, MediaKeys keys, boolean wide, Host host) {
        super(c);
        this.keys = keys;
        this.host = host;
        u = new Ui(c, t);
        setOrientation(VERTICAL);
        LinearLayout body = new LinearLayout(c);
        body.setOrientation(wide ? HORIZONTAL : VERTICAL);
        body.setPadding(u.dp(8), u.dp(4), u.dp(8), 0);
        pad = new FrameLayout(c);
        pad.setBackground(new Rim());
        body.addView(pad, new LayoutParams(u.dp(366), u.dp(286)));
        side = new LinearLayout(c);
        side.setOrientation(VERTICAL);
        LayoutParams lp = wide ? new LayoutParams(0, -2, 1) : new LayoutParams(-1, -2);
        if (wide) lp.leftMargin = u.dp(18); else lp.topMargin = u.dp(10);
        body.addView(side, lp);
        addView(body);
        foot = new LinearLayout(c);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(u.dp(10), u.dp(12), u.dp(10), u.dp(6));
        addView(foot);
        draw();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); keys.learn(this); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(save); removeCallbacks(none); keys.learn(null); super.onDetachedFromWindow(); }

    static int name(String action) {
        for (int i = 0; i < ACTS.length; i++) if (ACTS[i].equals(action)) return ACT_NAMES[i];
        return MediaKeys.PLAY.equals(action) ? R.string.wheel_play : MediaKeys.PAUSE.equals(action) ? R.string.wheel_pause : R.string.wheel_car;
    }

    /** Nút thật vừa được bấm. Bấm nút khác trong 3 giây thì đếm lại theo nút mới. */
    @Override public void onCode(final int c) {
        final long now = android.os.SystemClock.uptimeMillis();
        post(new Runnable() { @Override public void run() {
            if (!isAttachedToWindow()) return;
            if (chosen < 0) {
                String does = keys.action(c);
                boolean two = c == heard && (MediaKeys.NEXT.equals(does) || MediaKeys.PREV.equals(does));
                gap = two && keys.pace(now - heardAt) ? now - heardAt : 0;
                heard = c;
                heardAt = now;
                draw();
                return;
            }
            code = c;
            state = GOT;
            removeCallbacks(none);
            removeCallbacks(save);
            postDelayed(save, SAVE);
            draw();
        } });
    }

    private void choose(int i) {
        chosen = i;
        state = ASKING;
        removeCallbacks(save);
        removeCallbacks(none);
        postDelayed(none, WAIT);
        draw();
    }

    private final Runnable none = new Runnable() { @Override public void run() { state = NONE; draw(); } };
    private final Runnable save = new Runnable() { @Override public void run() { keys.bind(MediaKeys.BUTTONS[chosen], code); state = SAVED; draw(); } };

    private String s(int res) { return getContext().getString(res); }

    private void face(FrameLayout f, int i, int color, float size) {
        int icon = i == 0 ? R.drawable.ic_back : i == 1 ? R.drawable.ic_next : i == 3 ? R.drawable.ic_say : i == 6 ? R.drawable.ic_tel : 0;
        if (icon != 0) {
            ImageView v = new ImageView(getContext());
            v.setImageResource(icon);
            v.setColorFilter(color);
            f.addView(v, new FrameLayout.LayoutParams(u.dp(26 * size), u.dp(26 * size), Gravity.CENTER));
        } else {
            TextView v = u.text(i == 2 ? "OK" : i == 4 ? "+" : i == 5 ? "−" : "SRC", Math.round((i == 4 || i == 5 ? 30 : 21) * size), color);
            v.setTypeface(Typeface.DEFAULT_BOLD);
            v.setIncludeFontPadding(false);
            f.addView(v, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        }
    }

    private void draw() {
        Theme t = u.t;
        pad.removeAllViews();
        for (int i = 0; i < AT.length; i++) {
            final int n = i;
            boolean low = i == 3 || i == 6 || i == 7;
            String act = keys.act(MediaKeys.BUTTONS[i]);
            boolean set = !MediaKeys.CAR.equals(act) && !MediaKeys.NOTHING.equals(act);
            int w = u.dp(low ? 90 : i == 2 ? 76 : 72), h = u.dp(56);
            FrameLayout b = new FrameLayout(getContext());
            GradientDrawable g = u.shape(chosen == i ? 0xFF3A3E42 : low ? 0xFF1B1D20 : 0, 14);
            if (chosen == i) g.setStroke(u.dp(3), state == SAVED ? 0xFF4BE08F : 0xFFFFC021);
            else if (low || i == 2) g.setStroke(u.dp(low ? 1 : 2), low ? 0xFF3A3E42 : 0xFF54595E);
            b.setBackground(g);
            b.setContentDescription(s(NAMES[i]) + ", " + s(name(act)));
            face(b, i, 0xFFFFFFFF, 1);
            if (set) {
                View dot = new View(getContext());
                dot.setBackground(u.shape(0xFF4BE08F, 4));
                FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(u.dp(8), u.dp(8), Gravity.TOP | Gravity.END);
                dp.setMargins(0, u.dp(8), u.dp(9), 0);
                b.addView(dot, dp);
            }
            Ui.click(b, new Runnable() { @Override public void run() { choose(n); } });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
            lp.leftMargin = u.dp(AT[i][0]) - w / 2;
            lp.topMargin = u.dp(AT[i][1]) - h / 2;
            pad.addView(b, lp);
        }
        side.removeAllViews();
        if (chosen < 0) list(); else one();
        foot();
    }

    private void title(String v) {
        TextView x = u.text(v, 20, u.t.ink);
        x.setTypeface(Typeface.DEFAULT_BOLD);
        x.setPadding(0, u.dp(4), 0, u.dp(8));
        side.addView(x);
    }

    /** Chưa chọn nút nào: bảng nhắc nút nào đang làm gì. */
    private void list() {
        title(s(R.string.wheel_pick));
        for (int i : SHOWN) {
            LinearLayout l = new LinearLayout(getContext());
            l.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout f = new FrameLayout(getContext());
            f.setBackground(u.shape(u.t.bg, 9));
            face(f, i, u.t.ink, .75f);
            l.addView(f, new LayoutParams(u.dp(46), u.dp(34)));
            String does = keys.act(MediaKeys.BUTTONS[i]);
            LinearLayout w = new LinearLayout(getContext());
            w.setOrientation(VERTICAL);
            w.setPadding(u.dp(12), 0, 0, 0);
            w.addView(u.text(s(name(does)), 17, u.t.ink));
            int fast = !keys.twice() ? 0 : MediaKeys.PREV.equals(does) ? R.string.wheel_fast_pause : MediaKeys.NEXT.equals(does) ? R.string.wheel_fast_play : 0;
            if (MediaKeys.BUTTONS[i].equals("ok") && MediaKeys.TOGGLE.equals(does) && keys.code("ok") == 23) fast = R.string.wheel_ok_quiet;
            if (fast != 0) w.addView(u.text(s(fast), 13, u.t.quiet));
            l.addView(w);
            side.addView(l, new LayoutParams(-1, u.dp(42)));
        }
        twice();
        maps();
        if (heard == 0) return;
        String b = keys.button(heard), does = keys.action(heard);
        int at = -1;
        for (int i = 0; i < MediaKeys.BUTTONS.length; i++) if (MediaKeys.BUTTONS[i].equals(b)) at = i;
        TextView x = u.text(gap > 0 ? getContext().getString(R.string.wheel_pace, gap / 1000f) : at >= 0 || does != null ? getContext().getString(R.string.wheel_does, heard, does == null ? s(R.string.wheel_nothing) : s(name(does)))
                : getContext().getString(R.string.wheel_free, heard), 16, u.t.accent);
        x.setPadding(0, u.dp(8), 0, 0);
        side.addView(x);
    }

    private void one() {
        title(s(NAMES[chosen]));
        LinearLayout say = new LinearLayout(getContext());
        say.setGravity(Gravity.CENTER_VERTICAL);
        say.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        say.setMinimumHeight(u.dp(60));
        say.setBackground(u.shape(state == SAVED ? Ui.mix(u.t.accent, u.t.pane, .24f) : u.t.bg, 14));
        if (state == GOT) {
            LayoutParams lp = new LayoutParams(u.dp(40), u.dp(40));
            lp.rightMargin = u.dp(10);
            say.addView(new Ring(getContext(), u.t.accent), lp);
        }
        say.addView(u.text(state == ASKING ? s(R.string.wheel_press) : state == GOT ? getContext().getString(R.string.wheel_got, code)
                : state == SAVED ? getContext().getString(R.string.wheel_saved, code) : s(R.string.wheel_none), 17, u.t.ink), new LayoutParams(0, -2, 1));
        side.addView(say);
        TextView use = u.text(s(R.string.wheel_use), 15, u.t.quiet);
        use.setPadding(0, u.dp(10), 0, u.dp(2));
        side.addView(use);
        final String b = MediaKeys.BUTTONS[chosen], now = keys.act(b);
        LinearLayout line = null;
        for (int i = 0; i < ACTS.length; i++) {
            if (i % 2 == 0) side.addView(line = new LinearLayout(getContext()));
            final String a = ACTS[i];
            boolean on = a.equals(now);
            TextView v = u.text(s(ACT_NAMES[i]), 16, on ? u.t.onAccent : u.t.ink);
            v.setGravity(Gravity.CENTER);
            v.setSelected(on);
            v.setBackground(u.touch(on ? u.t.accent : u.t.bg, 12));
            Ui.click(v, new Runnable() { @Override public void run() { keys.act(b, a); draw(); } });
            LayoutParams lp = new LayoutParams(0, u.dp(46), 1);
            lp.setMargins(i % 2 == 0 ? 0 : u.dp(8), u.dp(6), 0, 0);
            line.addView(v, lp);
        }
        line.addView(new View(getContext()), new LayoutParams(0, 1, 1));
        if (chosen == 2) twice();
    }

    /** Lối khác cho nút OK, vì có xe không gửi nút đó sang box. */
    private void twice() {
        final boolean on = keys.twice();
        TextView v = u.text(s(on ? R.string.wheel_twice_on : R.string.wheel_twice), 16, on ? u.t.onAccent : u.t.ink);
        v.setGravity(Gravity.CENTER);
        v.setPadding(u.dp(12), 0, u.dp(12), 0);
        v.setBackground(u.touch(on ? u.t.accent : u.t.bg, 12));
        Ui.click(v, new Runnable() { @Override public void run() { keys.twice(!on); draw(); } });
        LayoutParams lp = new LayoutParams(-1, u.dp(46));
        lp.topMargin = u.dp(8);
        side.addView(v, lp);
    }

    /** Đang chọn ô Google Maps thì ‹ › điều khiển bản đồ. */
    private void maps() {
        final boolean on = keys.maps();
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
        l.setBackground(u.touch(on ? u.t.accent : u.t.bg, 12));
        l.addView(u.text(s(on ? R.string.wheel_maps_on : R.string.wheel_maps), 16, on ? u.t.onAccent : u.t.ink));
        l.addView(u.text(s(R.string.wheel_maps_how), 13, on ? u.t.onAccent : u.t.quiet));
        Ui.click(l, new Runnable() { @Override public void run() { keys.maps(!on); draw(); } });
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.topMargin = u.dp(8);
        side.addView(l, lp);
    }

    /** Bấm thử trên màn: ở đây ăn mà vô lăng không ăn thì xe hoặc box đang giữ nút. */
    private void foot() {
        foot.removeAllViews();
        foot.addView(u.text(s(keys.real() == 2 ? R.string.wheel_playing : keys.real() == 1 ? R.string.wheel_paused : R.string.wheel_idle), 15, u.t.quiet), new LayoutParams(0, -2, 1));
        if (keys.real() > 0) for (final int i : new int[]{0, 2, 1}) {
            TextView v = u.text(s(ACT_NAMES[i]), 16, u.t.ink);
            v.setGravity(Gravity.CENTER);
            v.setPadding(u.dp(14), 0, u.dp(14), 0);
            v.setBackground(u.touch(u.t.bg, 12));
            v.setContentDescription(getContext().getString(R.string.wheel_try, s(ACT_NAMES[i])));
            Ui.click(v, new Runnable() { @Override public void run() { host.tell(ACTS[i]); } });
            LayoutParams lp = new LayoutParams(-2, u.dp(48));
            lp.leftMargin = u.dp(8);
            foot.addView(v, lp);
        }
        if (!keys.assigned()) return;
        TextView v = u.text(s(R.string.wheel_reset), 16, u.t.accent);
        v.setGravity(Gravity.CENTER);
        v.setPadding(u.dp(14), 0, u.dp(6), 0);
        Ui.click(v, new Runnable() { @Override public void run() { keys.forget(); removeCallbacks(save); removeCallbacks(none); chosen = -1; state = IDLE; heard = 0; draw(); } });
        foot.addView(v, new LayoutParams(-2, u.dp(48)));
    }

    /** Vòng đếm 3 giây. */
    private static final class Ring extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final long from = SystemClock.uptimeMillis();
        Ring(Context c, int color) { super(c); p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), s = w * .13f, part = Math.min(1, (SystemClock.uptimeMillis() - from) / (float) SAVE);
            p.setStrokeWidth(s);
            c.drawArc(s, s, w - s, w - s, -90, 360 * (1 - part), false, p);
            if (part < 1) postInvalidateDelayed(33);
        }
    }

    /** Nền: chấu vô lăng bên phải của VF7, viền đồng, cụm bốn hướng. */
    private final class Rim extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path round(RectF r, float... q) {
            float[] c = new float[8];
            for (int i = 0; i < 8; i++) c[i] = u.dp(q[i]);
            Path o = new Path();
            o.addRoundRect(r, c, Path.Direction.CW);
            return o;
        }
        @Override public void draw(Canvas c) {
            RectF r = new RectF(getBounds());
            r.inset(u.dp(2), u.dp(2));
            Path all = round(r, 110, 110, 26, 26, 28, 28, 90, 90);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, 0, r.width(), r.height(), 0xFF2B2E31, 0xFF131517, Shader.TileMode.CLAMP));
            c.drawPath(all, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u.dp(4));
            p.setColor(0xFF8D6B57);
            c.drawPath(all, p);
            RectF in = new RectF(u.dp(58), u.dp(20), u.dp(290), u.dp(180));
            Path cross = round(in, 52, 52, 36, 36, 36, 36, 46, 46);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF1B1D20);
            c.drawPath(cross, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u.dp(2));
            p.setColor(0xFF3A3E42);
            c.drawPath(cross, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
