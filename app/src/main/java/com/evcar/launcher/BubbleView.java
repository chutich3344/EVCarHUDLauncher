package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** Một bong bóng. Chỉ hiện số thật; chưa có số thì ghi rõ đang chờ gì. */
@SuppressLint("ViewConstructor")
final class BubbleView extends FrameLayout {
    static final String SPEED = "speed", SIGN = "sign", AIR = "air", HOME = "home", NAV = "nav", ETA = "eta", LANE = "lane";
    private static final int BODY = 0xF014181B, INK = Color.WHITE, SOFT = 0xFFC3CBD0, GREEN = 0xFF3DBE8B, RED = 0xFFC62B2B;

    final String id;
    boolean big;
    private final GradientDrawable body = new GradientDrawable();
    private TextView main, small, badge, more, street;
    private TurnIcon turn, lanes;
    private LinearLayout zone;
    private TextView zoneGo, zoneLeft;
    private SignIcon sign;
    private boolean dragged;
    /** Tỉ lệ phóng do người dùng chỉnh. */
    final float zoom;
    private SpeedDial dial;
    private LinearLayout box, head, words;
    private boolean up, right;
    private Drawable rim;
    Runnable askWaze;
    private TextView ask, warn;
    private ImageView leaf;
    private final GradientDrawable leafBody = new GradientDrawable();

    BubbleView(Context c, String id, float zoom) {
        super(c);
        this.id = id;
        this.zoom = zoom;
        body.setColor(BODY);
        if (SPEED.equals(id)) speed(); else if (HOME.equals(id)) home(); else if (NAV.equals(id)) nav(); else if (AIR.equals(id)) air(); else row();
        setClickable(true);
        setFocusable(true);
    }

    /** Mặt tốc độ, rồi đoạn đo tốc độ trung bình (khi có), rồi phần giải thích khi mở rộng. */
    private void speed() {
        LinearLayout line = new LinearLayout(getContext()), note = column();
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setBackground(rim = rim(body, 72));
        line.addView(dial = new SpeedDial(getContext(), zoom), new LinearLayout.LayoutParams(-2, -2));
        zone = column();
        zone.setPadding(dp(10), 0, dp(26), 0);
        TextView title = text(15, INK, false);
        title.setText(R.string.zone);
        zone.addView(title);
        zone.addView(zoneGo = text(20, INK, true));
        zone.addView(zoneLeft = text(14, SOFT, false));
        line.addView(zone);
        note.addView(more = text(15, SOFT, false));
        more.setPadding(dp(10), 0, dp(26), 0);
        ask = text(16, 0xFF08130E, true);
        ask.setText(R.string.waze_allow);
        ask.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(GREEN);
        g.setCornerRadius(dp(20));
        ask.setBackground(g);
        ask.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { if (askWaze != null) askWaze.run(); } });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.setMargins(dp(10), dp(8), dp(26), 0);
        note.addView(ask, gap);
        line.addView(note);
        addView(line);
        // Dấu nhắc: Waze có trên box nhưng chưa nối được. Chạm bong bóng để xem lý do.
        warn = text(20, 0xFF1C1400, true);
        warn.setGravity(Gravity.CENTER);
        warn.setText("!");
        GradientDrawable w = new GradientDrawable();
        w.setShape(GradientDrawable.OVAL);
        w.setColor(0xFFFFC107);
        warn.setBackground(w);
        addView(warn, new LayoutParams(dp(32), dp(32), Gravity.TOP | Gravity.END));
    }

    /** Biểu tượng luôn đứng yên; mở rộng thì chữ bung ra quanh nó. */
    private void air() {
        box = column();
        rim = rim(body, 28);
        head = new LinearLayout(getContext());
        head.setGravity(Gravity.CENTER_VERTICAL);
        leaf = new ImageView(getContext());
        leaf.setImageResource(R.drawable.ic_air);
        leaf.setPadding(dp(13), dp(13), dp(13), dp(13));
        leaf.setBackground(rim(leafBody, 28));
        leaf.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        words = column();
        LinearLayout top = new LinearLayout(getContext());
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(main = text(22, INK, true));
        main.setIncludeFontPadding(false);
        badge = text(14, 0xFF111111, true);
        badge.setPadding(dp(9), dp(1), dp(9), dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(10), 0, 0, 0);
        top.addView(badge, lp);
        words.addView(top, new LinearLayout.LayoutParams(-2, -2));
        words.addView(small = text(14, SOFT, false));
        more = text(15, SOFT, false);
        addView(box);
        arrange();
    }

    /** Nằm nửa dưới màn thì thông tin ở trên biểu tượng, nửa phải thì chữ ở bên trái. */
    void side(boolean up, boolean right) {
        if (!AIR.equals(id) || this.up == up && this.right == right) return;
        this.up = up;
        this.right = right;
        arrange();
    }

    private void arrange() {
        box.removeAllViews();
        head.removeAllViews();
        head.addView(right ? words : leaf);
        head.addView(right ? leaf : words);
        words.setPadding(dp(right ? 20 : 12), 0, dp(right ? 12 : 20), 0);
        more.setPadding(dp(20), dp(up ? 14 : 6), dp(20), dp(up ? 6 : 14));
        box.setGravity(right ? Gravity.END : Gravity.START);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.START;
        box.addView(head, new LinearLayout.LayoutParams(-2, -2));
        box.addView(more, up ? 0 : 1, lp);
    }

    /** Số mẫu cho hình xem trước trong Cài đặt. */
    void sample() {
        if (SPEED.equals(id)) {
            for (View v : new View[]{zone, more, ask, warn}) v.setVisibility(GONE);
            body.setColor(BODY);
            dial.show(45, 50, false);
        } else if (AIR.equals(id)) {
            words.setVisibility(GONE);
            more.setVisibility(GONE);
            leafBody.setColor(Drive.qualityColor(128));
            leaf.setColorFilter(0xFF10181C);
        } else {
            more.setVisibility(GONE);
            if (sign != null) { sign.show(59, 0); main.setText(SignIcon.name(getContext(), 59)); small.setText(getContext().getString(R.string.sign_left, 90)); }
            else { main.setText("17:20"); small.setText(getContext().getString(R.string.eta_left, 18) + ", 9,6 km"); }
        }
        setClickable(false);
        setFocusable(false);
    }

    private void nav() {
        LinearLayout box = column(), line = new LinearLayout(getContext()), words = column();
        box.setBackground(rim(body, 26));
        box.setPadding(dp(14), dp(10), dp(18), dp(12));
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(54), dp(54));
        lp.setMargins(0, 0, dp(12), 0);
        line.addView(turn = new TurnIcon(getContext()), lp);
        words.addView(main = text(30, INK, true));
        main.setIncludeFontPadding(false);
        main.setMinWidth(dp(110));
        words.addView(small = text(15, SOFT, false));
        line.addView(words);
        box.addView(line, new LinearLayout.LayoutParams(-2, -2));
        box.addView(street = text(17, INK, true));
        street.setMaxWidth(dp(230));
        street.setMaxLines(1);
        street.setEllipsize(android.text.TextUtils.TruncateAt.END);
        street.setPadding(dp(4), dp(4), 0, 0);
        lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(4), dp(8), 0, 0);
        box.addView(lanes = new TurnIcon(getContext()), lp);
        box.addView(more = text(15, SOFT, false));
        more.setPadding(dp(4), dp(6), 0, 0);
        addView(box);
    }

    /** Phần nền thật của bong bóng nằm lọt vào trong bao nhiêu: trái, trên, phải, dưới. */
    int[] insets() { return new int[4]; }

    float radius() { return dp(NAV.equals(id) ? 26 : HOME.equals(id) ? 30 : SPEED.equals(id) ? 72 : AIR.equals(id) ? 28 : 32); }

    private void home() {
        ImageView i = new ImageView(getContext());
        i.setImageResource(R.drawable.ic_home);
        i.setColorFilter(0xFF08130E);
        i.setPadding(dp(16), dp(16), dp(16), dp(16));
        body.setColor(GREEN);
        i.setBackground(rim(body, 30));
        addView(i, new LayoutParams(dp(60), dp(60)));
        setContentDescription(getContext().getString(R.string.bubble_home));
    }

    private void row() {
        LinearLayout box = column(), line = new LinearLayout(getContext());
        box.setBackground(rim(body, 32));
        box.setPadding(dp(18), dp(10), dp(20), dp(10));
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = column();
        words.addView(main = text(20, INK, true));
        words.addView(small = text(14, SOFT, false));
        if (SIGN.equals(id)) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.setMargins(0, 0, dp(12), 0);
            line.addView(sign = new SignIcon(getContext()), lp);
        }
        line.addView(words);
        if (ETA.equals(id) || LANE.equals(id)) main.setTextSize(26 * zoom);
        box.addView(line, new LinearLayout.LayoutParams(-2, -2));
        box.addView(more = text(15, SOFT, false));
        more.setPadding(0, dp(6), 0, dp(2));
        addView(box);
    }

    /** Có gì để hiện hay không. Không dẫn đường thì ẩn hẳn. */
    static boolean ready(String id, Drive d) {
        WazeLink.Route r = d.waze.route;
        if (NAV.equals(id)) return r != null && r.turn > 0;
        if (ETA.equals(id)) return r != null && (r.minutes >= 0 || r.clock != null && !r.clock.isEmpty());
        return true;
    }

    void update(Drive d) {
        Context c = getContext();
        if (HOME.equals(id)) return;
        more.setVisibility(big ? VISIBLE : GONE);
        if (LANE.equals(id)) {
            LaneLink.State l = d.guard();
            boolean other = d.xadas.now == l;
            if (l == null) return;
            int lv = l.run ? l.level : 0;
            body.setColor(lv == 2 ? RED : lv == 1 ? 0xFFFFC107 : BODY);
            main.setTextColor(lv == 1 ? 0xFF1C1400 : INK);
            small.setTextColor(lv == 1 ? 0xFF3A2C00 : lv == 2 ? INK : SOFT);
            more.setTextColor(lv == 1 ? 0xFF3A2C00 : lv == 2 ? INK : SOFT);
            boolean far = l.run && l.dist >= 0;
            main.setText(far ? Math.round(l.dist) + " m" : l.run ? l.say : c.getString(other ? R.string.xadas_name : R.string.lane_name));
            small.setText(far ? l.say : c.getString(!l.run ? R.string.lane_paused : l.scan ? R.string.lane_ok : R.string.lane_blind));
            more.setText(other && l.gap > 0 ? c.getString(R.string.xadas_gap, l.gap) + "\n" + c.getString(R.string.xadas_source) : c.getString(other ? R.string.xadas_source : R.string.lane_source));
            setContentDescription(main.getText() + ", " + small.getText());
        } else if (SPEED.equals(id)) {
            int v = d.speed(), lim = d.limit();
            BubblePrefs use = new BubblePrefs(c);
            boolean wz = use.shows(BubblePrefs.WAZE), gf = use.shows(BubblePrefs.GF);
            boolean hot = v >= 0 && lim > 0 && (v > lim + 2 || wz && d.waze.over);
            dial.show(v, lim, hot);
            body.setColor(hot ? 0xF5A31515 : BODY);
            more.setTextColor(hot ? INK : SOFT);
            zoneLeft.setTextColor(hot ? INK : SOFT);
            boolean linked = wz && d.waze.state == WazeLink.LIVE;
            WazeLink.Zone z = wz ? d.waze.zone : null;
            zone.setVisibility(z != null ? VISIBLE : GONE);
            if (z != null) {
                zoneGo.setVisibility(z.advise > 0 ? VISIBLE : GONE);
                zoneGo.setText(c.getString(R.string.zone_go, z.advise));
                zoneLeft.setVisibility(z.left >= 0 ? VISIBLE : GONE);
                zoneLeft.setText(c.getString(R.string.sign_left, z.left));
            }
            boolean byWaze = v >= 0 && d.speedByWaze();
            String where = c.getString(byWaze ? R.string.speed_waze : !Drive.allowed(c) ? R.string.speed_no_permission : v < 0 ? R.string.speed_wait : R.string.speed_gps);
            int st = wz ? d.waze.state : WazeLink.LIVE;
            String old = st == WazeLink.MISSING ? d.waze.plain : null;
            String say = st == WazeLink.NEED_ACCESS ? c.getString(R.string.speed_need) : st == WazeLink.WAITING ? c.getString(R.string.speed_open)
                    : old != null ? c.getString(R.string.speed_old, old) : !linked || lim > 0 ? "" : c.getString(d.waze.silent() ? R.string.speed_silent : R.string.speed_no_limit);
            if (gf && lim == 0) say = c.getString(GofaLink.words(d.gofa.state));
            ask.setVisibility(big && st == WazeLink.NEED_ACCESS && askWaze != null ? VISIBLE : GONE);
            warn.setVisibility(!big && lim == 0 && z == null && (st == WazeLink.NEED_ACCESS || st == WazeLink.WAITING || old != null) ? VISIBLE : GONE);
            more.setText((lim > 0 ? where + "\n" + c.getString(gf ? R.string.limit_gofa : R.string.limit_from, lim) : where) + (say.isEmpty() ? "" : "\n" + say));
            setContentDescription(v < 0 ? where : v + " km/h" + (lim > 0 ? ", " + c.getString(R.string.sign_max, lim) : ""));
        } else if (AIR.equals(id)) {
            Drive.Air a = d.air;
            body.setColor(BODY);
            box.setBackground(big ? rim : null);
            words.setVisibility(big ? VISIBLE : GONE);
            boolean known = a != null && a.aqi >= 0;
            leafBody.setColor(known ? Drive.qualityColor(a.aqi) : 0xF52A3238);
            leaf.setColorFilter(known ? 0xFF10181C : SOFT);
            setContentDescription(c.getString(R.string.src_air) + (known ? ", AQI " + a.aqi + ", " + c.getString(Drive.quality(a.aqi)) : ""));
            badge.setVisibility(a != null && a.aqi >= 0 ? VISIBLE : GONE);
            if (a == null) {
                main.setText("--°");
                small.setText(!Drive.allowed(c) ? R.string.air_no_permission : !d.hasPlace() ? R.string.air_wait_place : d.airFailed ? R.string.air_failed : R.string.air_loading);
                more.setText(R.string.air_source);
                return;
            }
            main.setText(a.temp + "°");
            String sky = c.getString(Drive.sky(a.code));
            small.setText(a.aqi < 0 ? sky : sky + ", " + c.getString(Drive.quality(a.aqi)));
            if (a.aqi >= 0) {
                badge.setText("AQI " + a.aqi);
                GradientDrawable g = new GradientDrawable();
                g.setColor(Drive.qualityColor(a.aqi));
                g.setCornerRadius(dp(14));
                badge.setBackground(g);
            }
            StringBuilder b = new StringBuilder();
            if (a.pm >= 0) b.append(String.format(Locale.US, "PM2.5: %.0f µg/m³\n", a.pm));
            if (a.humidity >= 0) b.append(c.getString(R.string.air_more, a.humidity, a.wind)).append('\n');
            more.setText(b.append(c.getString(R.string.air_source)));
        } else if (NAV.equals(id)) {
            WazeLink.Route r = d.waze.route;
            if (r == null) return;
            boolean near = r.meters >= 0 && r.meters < 120;
            body.setColor(near ? 0xF50F6B3D : BODY);
            small.setTextColor(near ? 0xFFDFF5E8 : SOFT);
            turn.turn(r.turn, r.exit);
            main.setText(far(r.meters));
            String how = turnName(c, r.turn);
            small.setText(TurnIcon.round(r.turn) && r.exit > 0 ? how + ", " + c.getString(R.string.nav_exit, r.exit).toLowerCase() : how);
            street.setVisibility(r.street == null || r.street.isEmpty() ? GONE : VISIBLE);
            street.setText(r.street);
            lanes.setVisibility(r.lanes.length > 0 ? VISIBLE : GONE);
            lanes.lanes(r.lanes);
            StringBuilder b = new StringBuilder();
            if (r.then > 0) b.append(c.getString(R.string.nav_then, turnName(c, r.then).toLowerCase())).append('\n');
            if (r.lanes.length > 0) b.append(c.getString(R.string.nav_lanes)).append('\n');
            more.setText(b.append(c.getString(R.string.sign_source)));
            setContentDescription(main.getText() + ", " + how);
        } else if (ETA.equals(id)) {
            WazeLink.Route r = d.waze.route;
            if (r == null) return;
            String time = r.minutes < 0 ? "" : r.minutes < 60 ? c.getString(R.string.eta_left, r.minutes) : c.getString(R.string.eta_long, r.minutes / 60, r.minutes % 60);
            boolean clock = r.clock != null && !r.clock.isEmpty();
            main.setText(clock ? r.clock : time);
            String rest = clock ? time : "";
            if (r.left >= 0) rest += (rest.isEmpty() ? "" : ", ") + far(r.left);
            small.setText(rest);
            more.setText(R.string.sign_source);
        } else {
            WazeLink.Sign first = null;
            java.util.List<WazeLink.Sign> all = d.signs() ? d.waze.signs : new java.util.ArrayList<WazeLink.Sign>();
            for (WazeLink.Sign s : all) if (first == null || near(s) < near(first)) first = s;
            if (first == null) {
                sign.show(8, d.limit());
                main.setText(c.getString(R.string.sign_max, d.limit()));
                small.setText(R.string.sign_now);
            } else {
                sign.show(first.type == 8 && first.value == 0 ? 0 : first.type, first.value);
                main.setText(title(c, first));
                small.setText(first.meters < 0 ? c.getString(R.string.sign_ahead) : first.late > 0 ? c.getString(R.string.jam_late, first.meters, first.late) : c.getString(R.string.sign_left, first.meters));
            }
            StringBuilder b = new StringBuilder();
            for (WazeLink.Sign s : all) if (s != first && b.length() < 120)
                b.append(title(c, s)).append(s.meters < 0 ? "" : ", " + s.meters + " m").append('\n');
            more.setText(b.append(c.getString(new BubblePrefs(c).using(BubblePrefs.GF) ? R.string.gofa_source : R.string.sign_source)));
        }
    }

    private static int near(WazeLink.Sign s) { return s.meters < 0 ? Integer.MAX_VALUE : s.meters; }

    private static String title(Context c, WazeLink.Sign s) {
        return s.type == 8 && s.value > 0 ? c.getString(R.string.sign_max, s.value) : SignIcon.name(c, s.type);
    }

    private static String turnName(Context c, int turn) {
        String[] all = c.getResources().getStringArray(R.array.turns);
        return all[turn > 0 && turn < all.length ? turn : 0];
    }

    /** 87 m, 420 m, 1,2 km. */
    static String far(int m) {
        if (m < 0) return "--";
        if (m < 1000) return (m < 100 ? m : m / 10 * 10) + " m";
        return String.format(Locale.US, m < 100_000 ? "%.1f km" : "%.0f km", m / 1000f).replace('.', ',');
    }

    /** Tỉ lệ thu cho vừa ô, tính từ góc trên bên trái. */
    float fit = 1;

    boolean isDragged() { return dragged; }

    void setDragged(boolean on) {
        if (dragged == on) return;
        dragged = on;
        animate().cancel();
        setScaleX(on ? 1.05f * fit : fit);
        setScaleY(on ? 1.05f * fit : fit);
    }

    private LinearLayout column() { LinearLayout l = new LinearLayout(getContext()); l.setOrientation(LinearLayout.VERTICAL); return l; }

    private TextView text(int sp, int color, boolean bold) {
        TextView t = new TextView(getContext());
        // Mọi con đều wrap_content: cột dọc bỏ qua con match_parent khi tính bề rộng, chữ sẽ bị cắt.
        t.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        t.setTextSize(sp * zoom);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Viền trắng mảnh và quầng sáng nhẹ bên ngoài, để nhận ra bong bóng của EVLauncher trên mọi app. */
    private Drawable rim(GradientDrawable in, int radius) {
        GradientDrawable glow = new GradientDrawable();
        glow.setCornerRadius(dp(radius));
        glow.setStroke(dp(2), 0x59FFFFFF);
        in.setCornerRadius(dp(radius - 2));
        in.setStroke(Math.max(1, dp(2)), 0xD9FFFFFF);
        LayerDrawable both = new LayerDrawable(new Drawable[]{glow, in});
        both.setLayerInset(1, dp(2), dp(2), dp(2), dp(2));
        return both;
    }

    private int dp(int v) { return Math.round(v * zoom * getResources().getDisplayMetrics().density); }
}
