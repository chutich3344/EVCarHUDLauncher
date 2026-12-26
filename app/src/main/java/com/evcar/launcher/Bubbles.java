package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Điều khiển các bong bóng: hiện cái nào, nằm đâu, kéo thả vào lưới. Dùng chung cho màn chính và lớp nổi. */
final class Bubbles implements Drive.Watcher {
    /** Nơi chứa bong bóng: trong EVLauncher, hoặc cửa sổ nổi trên app khác. */
    interface Stage {
        int width();
        int height();
        int[][] rects();
        /** Các ô theo tỉ lệ gốc, để chỗ mặc định luôn thuộc đúng một ô. */
        int[][] usual();
        /** Nơi này thu nhỏ bong bóng được không. */
        boolean shrinks();
        void keys(List<SlotMath.Item> hard, List<SlotMath.Item> soft);
        void add(BubbleView v);
        void remove(BubbleView v);
        void move(BubbleView v, int x, int y, boolean animate);
        void showGrid(View v);
        void hideGrid(View v);
        void onHome();
        /** Xin phép Waze Mod, null nếu nơi này không mở được màn xin phép. */
        Runnable askWaze();
    }

    private static final String[] ALL = {BubbleView.NAV, BubbleView.SPEED, BubbleView.SIGN, BubbleView.AIR, BubbleView.HOME, BubbleView.ETA, BubbleView.LANE};
    private static final float[][] FALLBACK = {{0, 0}, {0, 1}, {0, .34f}, {1, .24f}, {1, .45f}, {1, 1}, {.5f, 0}};
    private final Context c;
    private final Stage stage;
    private final String name;
    private final BubblePrefs prefs;
    private final Drive drive;
    private final Map<String, BubbleView> shown = new LinkedHashMap<>();
    private final Map<BubbleView, SlotMath.Item> spots = new LinkedHashMap<>();
    /** App đang mở toàn màn hình, để tự ẩn thứ app đó đã hiện. */
    String covering = "";
    private boolean running;
    private String held, open;
    /** Cỡ lúc thu nhỏ của từng bong bóng, để biết bung về phía nào. */
    private final Map<String, float[]> closed = new java.util.HashMap<>();
    private Drag drag;

    Bubbles(Context c, Stage stage, String name) {
        this.c = c;
        this.stage = stage;
        this.name = name;
        prefs = new BubblePrefs(c);
        drive = Drive.get(c);
    }

    void start() { running = true; drive.watch(this); sync(); }

    void stop() {
        if (!running) return;
        running = false;
        drive.unwatch(this);
        for (BubbleView v : shown.values()) stage.remove(v);
        shown.clear();
        spots.clear();
        held = null;
    }

    boolean running() { return running; }

    @Override public void onDrive() { sync(); }

    static boolean showsSigns(String app) {
        return app.startsWith("com.waze/") || app.startsWith("com.chisadin.wazemod/") || app.startsWith("com.gofa.mobile/");
    }

    private boolean wanted(String id) {
        if (BubbleView.HOME.equals(id)) return "over".equals(name);
        if (BubbleView.LANE.equals(id)) return drive.guard() != null;
        boolean hide = prefs.on(BubblePrefs.AUTO) && showsSigns(covering);
        if (BubbleView.SPEED.equals(id)) return prefs.on(BubblePrefs.SPEED) && !hide;
        if (BubbleView.SIGN.equals(id)) return !hide && (drive.signs() || !prefs.on(BubblePrefs.SPEED) && drive.limit() > 0);
        // Google Maps không tính: thường chỉ mở để xem bản đồ trong lúc Waze dẫn đường.
        boolean guided = prefs.on(BubblePrefs.AUTO) && (hide || covering.toLowerCase(java.util.Locale.US).contains("vietmap"));
        if (BubbleView.NAV.equals(id)) return !prefs.mapsLead() && prefs.shows(BubblePrefs.NAV) && !guided && BubbleView.ready(id, drive);
        if (BubbleView.ETA.equals(id)) return !prefs.mapsLead() && prefs.shows(BubblePrefs.ETA) && !guided && BubbleView.ready(id, drive);
        return prefs.on(BubblePrefs.AIR);
    }

    /** Cập nhật số và danh sách, chỉ xếp lại khi có cái thêm, bớt hoặc đổi cỡ. */
    void sync() {
        if (!running) return;
        boolean moved = false;
        for (String id : ALL) {
            BubbleView v = shown.get(id);
            if (id.equals(held)) { v.update(drive); if (drag != null) drag.resize(); continue; }
            // Vừa chỉnh cỡ hoặc màn đổi chiều cao: dựng lại bong bóng đó.
            if (v != null && v.zoom != zoom(id)) {
                stage.remove(v);
                shown.remove(id);
                spots.remove(v);
                if (id.equals(open)) open = null;
                v = null;
                moved = true;
            }
            if (wanted(id)) {
                if (v == null) {
                    shown.put(id, v = new BubbleView(c, id, zoom(id)));
                    v.askWaze = stage.askWaze();
                    v.setOnTouchListener(new Drag(v));
                    v.update(drive);
                    stage.add(v);
                    moved = true;
                } else v.update(drive);
                SlotMath.Item s = spots.get(v);
                measure(v);
                if (s == null || s.fullW != v.getMeasuredWidth() || s.fullH != v.getMeasuredHeight()) moved = true;
            } else if (v != null) {
                stage.remove(v);
                shown.remove(id);
                spots.remove(v);
                moved = true;
            }
        }
        if (moved) seat(true);
    }

    private float zoom(String id) { return prefs.zoom(id, stage.height(), density()); }

    private void smaller(BubbleView v, SlotMath.Item i) {
        float[] was = closed.get(v.id);
        if (!v.big) closed.put(v.id, new float[]{i.fullW, i.fullH});
        else if (was != null) { i.sw = i.closedW = was[0]; i.sh = i.closedH = was[1]; }
        i.big = v.big;
    }

    private static void measure(View v) {
        int free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        v.measure(free, free);
    }

    void seat(boolean animate) {
        if (!running || stage.width() <= 0) return;
        int[][] panes = stage.rects();
        if (panes.length == 0) return;
        Map<String, float[]> at = prefs.places(name);
        boolean old = false;
        for (Map.Entry<String, float[]> e : at.entrySet()) if (e.getValue().length < 5) {
            float[] z = closed.get(e.getKey());
            BubbleView v = shown.get(e.getKey());
            if (z == null && v != null) { measure(v); z = new float[]{v.getMeasuredWidth(), v.getMeasuredHeight()}; }
            if (z == null) z = new float[]{dp(110), dp(60)};
            e.setValue(SlotMath.modern(panes, e.getValue(), z[0], z[1], stage.width(), stage.height()));
            old = true;
        }
        if (old) prefs.write(name, at);
        List<String> age = new ArrayList<>(at.keySet());
        List<SlotMath.Item> items = new ArrayList<>();
        for (int i = 0; i < ALL.length; i++) {
            BubbleView v = shown.get(ALL[i]);
            if (v == null || ALL[i].equals(held)) continue;
            measure(v);
            SlotMath.Item it = new SlotMath.Item(ALL[i], v.getMeasuredWidth(), v.getMeasuredHeight(),
                    (v.big ? 1000 : BubbleView.LANE.equals(ALL[i]) ? 500 : 0) + (at.containsKey(ALL[i]) ? 100 + age.indexOf(ALL[i]) : BubbleView.ETA.equals(ALL[i]) ? 5 : 10), at.get(ALL[i]), FALLBACK[i]);
            smaller(v, it);
            it.fit = v.fit;
            items.add(it);
            spots.put(v, it);
        }
        List<SlotMath.Item> hard = new ArrayList<>(), soft = new ArrayList<>();
        stage.keys(hard, soft);
        SlotMath.arrange(items, room(panes), hard, soft, stage.shrinks());
        for (SlotMath.Item i : items) { BubbleView v = shown.get(i.id); v.side(i.up, i.right); if (!i.big) v.fit = i.fit; }
        for (SlotMath.Item i : items) stage.move(shown.get(i.id), Math.round(i.x), Math.round(i.y), animate);
    }

    private SlotMath.Room room(int[][] panes) { return new SlotMath.Room(panes, stage.usual(), stage.width(), stage.height(), dp(12), dp(6)); }

    private void tap(BubbleView v) {
        if (BubbleView.HOME.equals(v.id)) { stage.onHome(); return; }
        open = v.big ? null : v.id;
        for (BubbleView b : shown.values()) { b.big = b.id.equals(open); b.update(drive); }
        seat(true);
    }

    private float density() { return c.getResources().getDisplayMetrics().density; }
    private int dp(int v) { return Math.round(v * density()); }

    private final class Drag implements View.OnTouchListener {
        private final BubbleView v;
        private float downX, downY, fromX, fromY, inX, inY, fingerX, fingerY;
        private boolean moving;
        private Slots grid;
        private BubbleView swap;
        private float[] at;
        private final List<SlotMath.Item> hard = new ArrayList<>(), soft = new ArrayList<>();

        Drag(BubbleView v) { this.v = v; }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouch(View x, MotionEvent e) {
            SlotMath.Item s = spots.get(v);
            if (s == null) return true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY();
                    fromX = s.x; fromY = s.y;
                    inX = e.getX() * v.getScaleX(); inY = e.getY() * v.getScaleY();
                    moving = false;
                    if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!moving && Math.hypot(dx, dy) < dp(8)) return true;
                    if (!moving) {
                        moving = true;
                        held = v.id;
                        drag = this;
                        // Đang cầm thì về cỡ gốc, thả vào ô chật mới thu lại.
                        v.fit = 1;
                        s.w = s.fullW; s.h = s.fullH;
                        v.setDragged(true);
                        int[][] panes = stage.rects();
                        grid = new Slots(c, panes, SlotMath.cells(panes, density()));
                        hard.clear(); soft.clear();
                        stage.keys(hard, soft);
                        stage.showGrid(grid);
                    }
                    fingerX = fromX + inX + dx; fingerY = fromY + inY + dy;
                    s.x = Math.max(0, Math.min(stage.width() - s.w, fromX + dx));
                    s.y = Math.max(0, Math.min(stage.height() - s.h, fromY + dy));
                    stage.move(v, Math.round(s.x), Math.round(s.y), false);
                    aim(s);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moving) { v.playSoundEffect(android.view.SoundEffectConstants.CLICK); tap(v); return true; }
                    drop(s);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (moving) finish();
                    return true;
                default: return true;
            }
        }

        /** Bong bóng đổi cỡ giữa lúc kéo, ví dụ biển báo đổi chữ. */
        void resize() {
            SlotMath.Item old = spots.get(v);
            measure(v);
            if (old == null || grid == null || old.fullW == v.getMeasuredWidth() && old.fullH == v.getMeasuredHeight()) return;
            SlotMath.Item n = new SlotMath.Item(v.id, v.getMeasuredWidth(), v.getMeasuredHeight(), 0, null, null);
            n.x = old.x; n.y = old.y;
            spots.put(v, n);
            aim(n);
        }

        /** Viền là đúng chỗ bong bóng sẽ nằm khi thả. Tâm đè lên bong bóng khác thì viền ôm cái đó và hai cái đổi chỗ. */
        private void aim(SlotMath.Item s) {
            float x = s.x + s.w / 2, y = s.y + s.h / 2;
            swap = null;
            for (Map.Entry<BubbleView, SlotMath.Item> o : spots.entrySet()) {
                SlotMath.Item i = o.getValue();
                // Bong bóng to bị chặn ở mép nên tâm không tới được cái nhỏ nằm sát mép: tính cả đầu ngón tay.
                if (o.getKey() != v && (in(i, x, y) || in(i, fingerX, fingerY))) swap = o.getKey();
            }
            if (swap != null) { grid.aim(swap, spots.get(swap), true); return; }
            List<SlotMath.Item> rest = new ArrayList<>(), keep = new ArrayList<>(hard);
            for (Map.Entry<BubbleView, SlotMath.Item> o : spots.entrySet()) if (o.getKey() != v) rest.add(o.getValue());
            keep.addAll(soft);
            SlotMath.Item ghost = new SlotMath.Item(v.id, s.w, s.h, 0, null, new float[]{0, 0});
            smaller(v, ghost);
            // Đang mở rộng thì chỗ được nhớ là chỗ của cỡ thu nhỏ.
            SlotMath.Item closed = new SlotMath.Item(v.id, ghost.sw, ghost.sh, 0, null, null);
            at = SlotMath.snap(grid.panes, closed, x, y, stage.width(), stage.height(), dp(12), dp(6), density(), rest, keep);
            ghost = new SlotMath.Item(v.id, s.w, s.h, 0, at, null);
            smaller(v, ghost);
            List<SlotMath.Item> one = new ArrayList<>();
            one.add(ghost);
            SlotMath.arrange(one, room(grid.panes), hard, soft, stage.shrinks());
            grid.aim(v, ghost, false);
            grid.guide(at, ghost, rest);
        }

        private boolean in(SlotMath.Item i, float x, float y) { return x > i.x && x < i.x + i.w && y > i.y && y < i.y + i.h; }

        private void drop(SlotMath.Item s) {
            if (swap != null) {
                SlotMath.Item o = spots.get(swap);
                SlotMath.Item was = new SlotMath.Item(v.id, s.w, s.h, 0, null, null);
                was.x = fromX; was.y = fromY;
                prefs.move(name, swap.id, SlotMath.anchor(grid.panes, was));
                prefs.move(name, v.id, SlotMath.anchor(grid.panes, o));
            } else if (at != null) prefs.move(name, v.id, at);
            finish();
        }

        private void finish() {
            held = null;
            drag = null;
            swap = null;
            at = null;
            moving = false;
            v.setDragged(false);
            stage.hideGrid(grid);
            grid = null;
            seat(true);
            sync();
        }
    }

    /** Lưới nhỏ và viền ôm vừa bong bóng, chỉ có trong lúc kéo. */
    static final class Slots extends View {
        final List<SlotMath.Cell> cells;
        final int[][] panes;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF hug = new RectF();
        private float radius;
        boolean swap;

        Slots(Context c, int[][] panes, List<SlotMath.Cell> cells) { super(c); this.panes = panes; this.cells = cells; }

        void aim(BubbleView v, SlotMath.Item i, boolean swap) {
            float m = 4 * getResources().getDisplayMetrics().density;
            int[] in = v.insets();
            hug.set(i.x + in[0] - m, i.y + in[1] - m, i.x + i.w - in[2] + m, i.y + i.h - in[3] + m);
            radius = Math.min(v.radius() * i.fit + m, hug.height() / 2);
            this.swap = swap;
            guide = null;
            invalidate();
        }

        /** Vạch vàng nối hai bong bóng đang thẳng mép. */
        float[] guide;

        void guide(float[] at, SlotMath.Item i, List<SlotMath.Item> rest) {
            if (at.length < 4) return;
            float d = getResources().getDisplayMetrics().density;
            boolean right = at[2] > 0;
            for (SlotMath.Item o : rest) {
                if (Math.abs(right ? o.x + o.w - i.x - i.w : o.x - i.x) > 1.5f * d || Math.abs(o.y + o.h / 2 - i.y - i.h / 2) > 260 * d) continue;
                float x = right ? i.x + i.w + 6 * d : i.x - 6 * d;
                guide = new float[]{x, Math.min(o.y, i.y), x, Math.max(o.y + o.h, i.y + i.h)};
                return;
            }
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x400B0F11);
            for (int[] q : panes) c.drawRoundRect(q[0], q[1], q[2], q[3], 13 * d, 13 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d);
            p.setColor(0x38FFFFFF);
            for (SlotMath.Cell s : cells) {
                if (s.x > s.bounds[0] + 1) c.drawLine(s.x, s.y, s.x, s.y + s.h, p);
                if (s.y > s.bounds[1] + 1) c.drawLine(s.x, s.y, s.x + s.w, s.y, p);
            }
            if (guide != null) {
                p.setStrokeWidth(3 * d);
                p.setColor(0xFFFFE27A);
                for (float y = guide[1]; y < guide[3]; y += 13 * d) c.drawLine(guide[0], y, guide[2], Math.min(y + 8 * d, guide[3]), p);
            }
            if (hug.isEmpty()) return;
            p.setStyle(Paint.Style.FILL);
            p.setColor(swap ? 0x40FFC021 : 0x661F9D5F);
            c.drawRoundRect(hug, radius, radius, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3 * d);
            p.setColor(swap ? 0xFFFFC021 : 0xFF4BE08F);
            c.drawRoundRect(hug, radius, radius, p);
        }
    }
}
