package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Ô LANE: hình camera đã vẽ làn và khung vật cản từ điện thoại phủ kín ô, câu cảnh báo nổi trên hình. */
@SuppressLint("ViewConstructor")
final class LaneView extends FrameLayout implements Drive.Watcher, LaneLink.Viewer {
    private static final int CALM = 0xFF151A1C, CARE = 0xFFFFC107, DANGER = 0xFFC3121B;
    private final Drive drive;
    private final TextView say, note, pair;
    private final Shot shot;
    private final LinearLayout wait;
    private final LanePad pad;
    /** Báo khi chỗ nhập mã hiện ra hoặc cất đi, để bong bóng tránh. */
    private final Runnable changed;
    /** Người dùng đang đổi mã dù mã cũ chưa sai. */
    private boolean change;
    private boolean on;

    LaneView(Context c, final Runnable changed) {
        super(c);
        this.changed = changed;
        drive = Drive.get(c);
        setBackgroundColor(CALM);
        addView(shot = new Shot(c), new LayoutParams(-1, -1));
        say = text(22, true);
        say.setGravity(Gravity.CENTER);
        say.setMaxLines(2);
        say.setPadding(dp(16), dp(7), dp(16), dp(7));
        wait = new LinearLayout(c);
        wait.setOrientation(LinearLayout.VERTICAL);
        wait.setGravity(Gravity.CENTER);
        wait.setPadding(dp(16), dp(8), dp(16), dp(8));
        wait.addView(note = text(18, false));
        note.setGravity(Gravity.CENTER);
        pair = text(16, true);
        pair.setText(R.string.lane_change);
        pair.setGravity(Gravity.CENTER);
        pair.setTextColor(0xFF3DBE8B);
        pair.setPadding(dp(20), 0, dp(20), 0);
        pair.setClickable(true);
        pair.setFocusable(true);
        pair.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { change = true; onDrive(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(52));
        lp.setMargins(0, dp(10), 0, 0);
        wait.addView(pair, lp);
        pad = new LanePad(c, new LanePad.Host() {
            @Override public void onCode(String code) { change = false; drive.pairLane(code); onDrive(); changed.run(); }
            @Override public void onKeep() { change = false; onDrive(); }
        });
        wait.addView(pad, new LinearLayout.LayoutParams(dp(360), -2));
        addView(wait, new LayoutParams(-1, -1));
        LayoutParams top = new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        top.setMargins(dp(12), dp(12), dp(12), 0);
        addView(say, top);
        onDrive();
    }

    void setOn(boolean v) {
        if (on == v) return;
        on = v;
        if (v) { drive.watch(this); drive.lane.watch(this); onDrive(); }
        else { drive.lane.unwatch(this); drive.unwatch(this); shot.show(null); }
    }

    @Override public void onPicture(Bitmap b) { if (drive.lane.live()) { shot.show(b); onDrive(); } }

    @Override public void onDrive() {
        LaneLink l = drive.lane;
        boolean live = l.live(), run = live && l.now.run;
        if (!run) shot.show(null);
        int level = run ? l.now.level : 0;
        boolean picture = run && shot.has();
        // Yên ổn thì hình để trống, chỉ hiện chữ khi có cảnh báo.
        String words = !live ? getContext().getString(R.string.lane_name) : !run ? getContext().getString(R.string.lane_paused) : level > 0 || !picture ? l.now.say : "";
        if (!words.contentEquals(say.getText())) say.setText(words);
        say.setVisibility(words.isEmpty() ? GONE : VISIBLE);
        say.setTextColor(level == 1 ? 0xFF1C1400 : Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(level == 2 ? DANGER : level == 1 ? CARE : 0);
        g.setCornerRadius(dp(14));
        say.setBackground(g);
        ring(level);
        shot.setVisibility(picture ? VISIBLE : GONE);
        wait.setVisibility(picture ? GONE : VISIBLE);
        boolean none = LaneLink.code(getContext()).isEmpty(), wrong = l.state == LaneLink.WRONG, enter = !live && (none || wrong || change);
        if (live) change = false;
        boolean was = pad.getVisibility() == VISIBLE;
        pad.setVisibility(enter && !picture ? VISIBLE : GONE);
        note.setVisibility(enter ? GONE : VISIBLE);
        if (enter) { say.setVisibility(GONE); pad.show(wrong && !change, change && !none); fit(getWidth(), getHeight()); }
        if (was != (pad.getVisibility() == VISIBLE)) post(changed);
        if (picture) return;
        note.setText(run ? getContext().getString(R.string.lane_loading) : live && !l.now.say.isEmpty() ? l.now.say : help(getContext(), l));
        pair.setVisibility(live || enter ? GONE : VISIBLE);
    }

    /** Chỗ nhập mã đang hiện, null khi không có. */
    View pad() { return pad.isShown() ? pad : null; }

    private void fit(int w, int h) {
        if (w <= 0 || h <= 0) return;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) pad.getLayoutParams();
        int to = Math.min(dp(380), w - dp(32));
        if (lp.width != to) { lp.width = to; pad.setLayoutParams(lp); }
        pad.fit(to, h - dp(16));
    }

    @Override protected void onSizeChanged(final int w, final int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        post(new Runnable() { @Override public void run() { fit(w, h); } });
    }

    private int level;
    private boolean lit;
    private final Runnable blink = new Runnable() { @Override public void run() { lit = !lit; invalidate(); if (level == 2 && on) postDelayed(this, 280); } };

    /** Viền ô: vàng khi cần chú ý, đỏ nhấp nháy khi nguy hiểm. */
    private void ring(int to) {
        if (to == level) return;
        level = to;
        removeCallbacks(blink);
        lit = true;
        if (to == 2) postDelayed(blink, 280);
        invalidate();
    }

    @Override protected void onDetachedFromWindow() { removeCallbacks(blink); level = 0; super.onDetachedFromWindow(); }

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    @Override protected void dispatchDraw(android.graphics.Canvas c) {
        super.dispatchDraw(c);
        if (level == 0 || !lit) return;
        float w = dp(level == 2 ? 9 : 6);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(w);
        line.setColor(level == 2 ? 0xFFFF2A35 : CARE);
        c.drawRoundRect(w / 2, w / 2, getWidth() - w / 2, getHeight() - w / 2, dp(13), dp(13), line);
    }

    static int words(Context c, LaneLink l) {
        return LaneLink.code(c).isEmpty() ? R.string.lane_none : l.state == LaneLink.WRONG ? R.string.lane_wrong
                : l.state == LaneLink.WAIT ? R.string.lane_locked : l.live() ? R.string.lane_live : l.alone ? R.string.lane_no_wifi : R.string.lane_search;
    }

    /** Câu trạng thái, kèm địa chỉ của box và kết quả dò mạng khi chưa thấy điện thoại. */
    static String help(Context c, LaneLink l) {
        int w = words(c, l);
        if (w != R.string.lane_search || l.me == null) return c.getString(w);
        String met = l.met;
        int seen = l.seen;
        return (met != null ? c.getString(R.string.lane_met, met) : seen < 0 ? c.getString(w) : seen == 0 ? c.getString(R.string.lane_nobody) : c.getString(R.string.lane_others, seen))
                + "\n\n" + c.getString(R.string.lane_me, l.me);
    }

    private TextView text(int sp, boolean bold) {
        TextView t = new TextView(getContext());
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** Hình giữ tỉ lệ và luôn phủ kín ô, dư thì cắt đều hai bên hoặc trên dưới. */
    static final class Shot extends View {
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF to = new RectF();
        private Bitmap b;
        Shot(Context c) { super(c); }
        void show(Bitmap n) { if (b == null && n == null) return; b = n; invalidate(); }
        boolean has() { return b != null; }

        static void fit(RectF to, int w, int h, int bw, int bh) {
            float s = Math.max(w / (float) bw, h / (float) bh);
            to.set((w - bw * s) / 2, (h - bh * s) / 2, (w + bw * s) / 2, (h + bh * s) / 2);
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            if (b == null) return;
            fit(to, getWidth(), getHeight(), b.getWidth(), b.getHeight());
            c.drawBitmap(b, null, to, p);
        }
    }
}
