package com.evcar.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Lưới ô để thả bong bóng, và cách xếp để chúng không đè nhau. Java thuần, test không cần Android. */
final class SlotMath {
    /** Một ô thả; bounds là khung app chứa nó {trái, trên, phải, dưới}. */
    static final class Cell {
        final float x, y, w, h;
        final int[] bounds;
        Cell(float x, float y, float w, float h, int[] bounds) { this.x = x; this.y = y; this.w = w; this.h = h; this.bounds = bounds; }
        float cx() { return x + w / 2; }
        float cy() { return y + h / 2; }
    }

    static final class Item {
        final String id;
        /** Cỡ gốc, chưa thu cho vừa ô. */
        final float fullW, fullH;
        /** Cỡ đang vẽ. */
        float w, h;
        final int rank;
        /**
         * Chỗ đã chọn, tính trong ô chứa nó: {cách mép ngang / rộng ô, cách mép dọc / cao ô, 1 là mép phải, 1 là mép dưới, ô thứ mấy}.
         * null thì dùng chỗ mặc định (0 đến 1 từ mép này tới mép kia của cả màn).
         */
        final float[] at, fallback;
        float x, y;
        /** Cỡ lúc thu nhỏ. Mở rộng thì vẫn neo theo chỗ này: nửa dưới bung lên trên, nửa phải bung sang trái. */
        float sw, sh;
        /** Cỡ gốc lúc thu nhỏ của cái đang mở rộng. */
        float closedW, closedH;
        boolean up, right, big;
        /** Tỉ lệ thu để vừa ô, 1 là cỡ gốc. */
        float fit = 1;
        private int pane;
        private float wantX, wantY;

        Item(String id, float w, float h, int rank, float[] at, float[] fallback) {
            this.id = id; this.w = fullW = w; this.h = fullH = h; this.rank = rank; this.at = at; this.fallback = fallback; sw = closedW = w; sh = closedH = h;
        }
    }

    private static final int STEP = 52;

    static List<Cell> cells(int[][] panes, float density) {
        List<Cell> out = new ArrayList<>();
        for (int[] p : panes) {
            float w = p[2] - p[0], h = p[3] - p[1];
            if (w <= 0 || h <= 0) continue;
            int cols = Math.max(1, Math.round(w / (STEP * density))), rows = Math.max(1, Math.round(h / (STEP * density)));
            for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++)
                out.add(new Cell(p[0] + c * w / cols, p[1] + r * h / rows, w / cols, h / rows, p));
        }
        return out;
    }

    /** Ô chứa điểm này, hoặc ô gần nhất. */
    static int pane(int[][] panes, float x, float y) {
        int best = 0;
        float least = Float.MAX_VALUE;
        for (int i = 0; i < panes.length; i++) {
            int[] p = panes[i];
            float d = Math.max(0, Math.max(p[0] - x, x - p[2])) + Math.max(0, Math.max(p[1] - y, y - p[3]));
            if (d < least) { least = d; best = i; }
        }
        return best;
    }

    private static float[] rel(int[][] panes, int n, float u, float v, boolean right, boolean low) {
        int[] p = panes[n];
        return new float[]{(right ? p[2] - u : u - p[0]) / (p[2] - p[0]), (low ? p[3] - v : v - p[1]) / (p[3] - p[1]), right ? 1 : 0, low ? 1 : 0, n};
    }

    /** Chỗ của một bong bóng, nhớ theo mép gần nhất của ô, nên cái rộng cái hẹp vẫn thẳng hàng và kéo đường chia vẫn ở trong ô. */
    static float[] anchor(int[][] panes, Item o) {
        float x = o.x + o.w / 2, y = o.y + o.h / 2;
        int n = pane(panes, x, y);
        int[] p = panes[n];
        boolean right = x > (p[0] + p[2]) / 2f, low = y > (p[1] + p[3]) / 2f;
        return rel(panes, n, right ? o.x + o.w : o.x, low ? o.y + o.h : o.y, right, low);
    }

    /** Chỗ lưu ở bản cũ tính theo cả màn: bốn số là mép, hai số là tâm. Đổi sang kiểu theo ô. */
    static float[] modern(int[][] panes, float[] at, float iw, float ih, float w, float h) {
        if (at.length == 5) return at;
        if (at.length == 2) {
            Item i = new Item("", iw, ih, 0, null, null);
            i.x = at[0] * w - iw / 2; i.y = at[1] * h - ih / 2;
            return anchor(panes, i);
        }
        float u = at[0] * w, v = at[1] * h;
        return rel(panes, pane(panes, u + (at[2] > 0 ? -9 : 9), v + (at[3] > 0 ? -9 : 9)), u, v, at[2] > 0, at[3] > 0);
    }

    private static int home(int[][] panes, float[] at) { return Math.max(0, Math.min(Math.round(at[4]), panes.length - 1)); }

    private static float[] box(int[][] panes, float[] at, float iw, float ih, float gap) {
        int[] p = panes[home(panes, at)];
        float w = p[2] - p[0], h = p[3] - p[1], u = at[2] > 0 ? p[2] - at[0] * w : p[0] + at[0] * w, v = at[3] > 0 ? p[3] - at[1] * h : p[1] + at[1] * h;
        return new float[]{within(at[2] > 0 ? u - iw : u, p[0], p[2], iw, gap), within(at[3] > 0 ? v - ih : v, p[1], p[3], ih, gap)};
    }

    /** Một vạch có thể bám vào và giá của nó. */
    private static List<float[]> lines(float to, boolean far, float from, float size, int cells, List<float[]> near, float d) {
        List<float[]> out = new ArrayList<>();
        for (int i = 0; i <= cells; i++) line(out, far ? from + size - 6 * d - i * size / cells : from + 6 * d + i * size / cells, to, 0, far, from, size, d);
        for (float[] o : near) {
            float edge = far ? o[0] + o[1] : o[0];
            line(out, edge, to, Math.abs(edge - to) < 42 * d ? 24 * d : 0, far, from, size, d);
            line(out, far ? o[0] - 10 * d : o[0] + o[1] + 10 * d, to, 10 * d, far, from, size, d);
        }
        return out;
    }

    private static void line(List<float[]> out, float v, float to, float bonus, boolean far, float from, float size, float d) {
        // Vạch nằm sát mép bên kia thì bong bóng sẽ thuộc khung khác.
        if (far ? v > from + 18 * d && v <= from + size : v >= from && v < from + size - 18 * d) out.add(new float[]{v, Math.abs(v - to) - bonus});
    }

    /** Thả ở tâm (x, y) thì bám vào đâu: mép bong bóng bên cạnh trước, rồi mép khung và lưới. Không chọn chỗ đè lên cái khác. */
    static float[] snap(int[][] panes, Item m, float x, float y, float w, float h, float edge, float gap, float d, List<Item> rest, List<Item> keep) {
        int n = pane(panes, x, y);
        int[] p = panes[n];
        boolean right = x > (p[0] + p[2]) / 2f, low = y > (p[1] + p[3]) / 2f;
        List<float[]> nx = new ArrayList<>(), ny = new ArrayList<>();
        for (Item o : rest) if (pane(panes, o.x + o.w / 2, o.y + o.h / 2) == n) { nx.add(new float[]{o.x, o.w}); ny.add(new float[]{o.y, o.h}); }
        int cols = Math.max(1, Math.round((p[2] - p[0]) / (STEP * d))), rows = Math.max(1, Math.round((p[3] - p[1]) / (STEP * d)));
        float[] best = null;
        float least = Float.MAX_VALUE;
        for (float[] u : lines(x + (right ? m.w : -m.w) / 2, right, p[0], p[2] - p[0], cols, nx, d))
            for (float[] v : lines(y + (low ? m.h : -m.h) / 2, low, p[1], p[3] - p[1], rows, ny, d)) {
                float[] q = box(panes, rel(panes, n, u[0], v[0], right, low), m.w, m.h, gap);
                float l = clamp(q[0], edge, w - m.w - edge), t = clamp(q[1], edge, h - m.h - edge);
                float cost = u[1] + v[1] + (hit(rest, m, l, t, gap) ? 400 * d : 0) + (hit(keep, m, l, t, gap) ? 900 * d : 0)
                        + (float) Math.hypot(l + m.w / 2 - x, t + m.h / 2 - y) * .2f;
                if (cost >= least) continue;
                least = cost;
                best = rel(panes, n, right ? l + m.w : l, low ? t + m.h : t, right, low);
            }
        return best != null ? best : rel(panes, n, right ? x + m.w / 2 : x - m.w / 2, low ? y + m.h / 2 : y - m.h / 2, right, low);
    }

    static Cell near(List<Cell> cells, float x, float y) {
        Cell best = null;
        double least = Double.MAX_VALUE;
        for (Cell c : cells) {
            double d = Math.hypot(c.cx() - x, c.cy() - y);
            if (d < least - 0.5) { least = d; best = c; }
        }
        return best;
    }

    /** Một chỗ không được che, ví dụ nút bấm. */
    static Item block(float x, float y, float w, float h) {
        Item i = new Item("", w, h, 0, null, null);
        i.x = x; i.y = y;
        return i;
    }

    private static final float[] FITS = {1, .92f, .84f, .76f, .68f, .6f, .52f};
    private static final float LEAST = .4f, CROWDED = .68f;

    /** Màn, các ô, và cách chừa mép. */
    static final class Room {
        final int[][] panes, usual;
        final float w, h, edge, gap;
        /** panes: ô hiện giờ. usual: ô theo tỉ lệ gốc, để biết chỗ mặc định thuộc ô nào. */
        Room(int[][] panes, int[][] usual, float w, float h, float edge, float gap) {
            this.panes = panes; this.usual = usual; this.w = w; this.h = h; this.edge = edge; this.gap = gap;
        }
    }

    /**
     * Mỗi bong bóng ở yên trong ô của nó. Ô chật thì xếp lại trong ô, vẫn chật thì thu nhỏ dần; ô rộng ra thì về chỗ và cỡ cũ.
     * hard: nút không bao giờ được che. soft: nút nên tránh, bỏ qua khi quá chật.
     * Có cái đang mở rộng thì giữ nguyên fit của những cái còn lại. shrink false thì luôn giữ cỡ gốc.
     */
    static void arrange(List<Item> items, Room r, List<Item> hard, List<Item> soft, boolean shrink) {
        List<Item> all = new ArrayList<>(items), both = new ArrayList<>(hard), done = new ArrayList<>();
        both.addAll(soft);
        boolean open = false;
        for (Item i : all) {
            open |= i.big;
            i.pane = i.at != null ? home(r.panes, i.at) : Math.min(r.panes.length - 1, pane(r.usual,
                    r.edge + i.fallback[0] * Math.max(0, r.w - i.sw - 2 * r.edge) + i.sw / 2, r.edge + i.fallback[1] * Math.max(0, r.h - i.sh - 2 * r.edge) + i.sh / 2));
        }
        Collections.sort(all, new Comparator<Item>() { @Override public int compare(Item a, Item b) { return b.rank - a.rank; } });
        List<List<Item>> groups = new ArrayList<>(), late = new ArrayList<>();
        List<Float> small = new ArrayList<>();
        for (Item i : all) {
            List<Item> g = null;
            for (List<Item> o : groups) if (o.get(0).pane == i.pane) g = o;
            if (g == null) groups.add(g = new ArrayList<>());
            g.add(i);
        }
        for (List<Item> g : groups) {
            float now = 1;
            for (Item i : g) if (!i.big) now = Math.min(now, i.fit);
            float[] fits = !shrink ? new float[]{1} : open ? new float[]{now} : FITS;
            boolean ok = false;
            for (int k = 0; k < fits.length && !ok; k++) {
                for (Item i : g) lay(i, r, fits[k], shrink);
                ok = pack(g, r, both, done, true) || pack(g, r, hard, done, true);
            }
            if (ok) done.addAll(g);
            else { late.add(g); small.add(!shrink ? 1 : open ? now : CROWDED); }
        }
        for (int k = 0; k < late.size(); k++) {
            for (Item i : late.get(k)) lay(i, r, small.get(k), shrink);
            pack(late.get(k), r, hard, done, false);
            done.addAll(late.get(k));
        }
    }

    /** Cỡ và chỗ muốn nằm khi thu theo tỉ lệ q. */
    private static void lay(Item i, Room r, float q, boolean shrink) {
        int[] p = r.panes[i.pane];
        float cw = i.big ? i.closedW : i.fullW, ch = i.big ? i.closedH : i.fullH;
        if (shrink) q = Math.min(q, Math.max(LEAST, (Math.min(p[2] - r.gap, r.w - r.edge) - Math.max(p[0] + r.gap, r.edge)) / cw));
        i.sw = cw * q; i.sh = ch * q;
        i.fit = i.big ? 1 : q;
        i.w = i.fullW * i.fit; i.h = i.fullH * i.fit;
        float[] at = i.at != null ? box(r.panes, i.at, i.sw, i.sh, r.gap)
                : new float[]{r.edge + i.fallback[0] * Math.max(0, r.w - i.sw - 2 * r.edge), r.edge + i.fallback[1] * Math.max(0, r.h - i.sh - 2 * r.edge)};
        i.up = at[1] + i.sh / 2 > r.h / 2;
        i.right = at[0] + i.sw / 2 > r.w / 2;
        i.wantX = i.right ? at[0] + i.sw - i.w : at[0];
        i.wantY = i.up ? at[1] + i.sh - i.h : at[1];
    }

    /** Cái có rank cao giữ chỗ trước, cái hết chỗ được xếp trước ở lượt sau. stay: phải nằm trọn trong ô. */
    private static boolean pack(List<Item> group, Room r, List<Item> keys, List<Item> others, boolean stay) {
        List<Item> order = new ArrayList<>(group);
        for (int k = 0; k <= group.size(); k++) {
            List<Item> done = new ArrayList<>(keys);
            done.addAll(others);
            Item stuck = null;
            for (Item i : order) {
                boolean in = stay && !i.big;
                int[] own = r.panes[i.pane];
                float x0 = in ? Math.max(own[0] + r.gap, r.edge) : r.edge, y0 = in ? Math.max(own[1] + r.gap, r.edge) : r.edge,
                        x1 = (in ? Math.min(own[2] - r.gap, r.w - r.edge) : r.w - r.edge) - i.w, y1 = (in ? Math.min(own[3] - r.gap, r.h - r.edge) : r.h - r.edge) - i.h;
                if (in && (x1 < x0 - .5f || y1 < y0 - .5f)) return false;
                i.x = clamp(i.wantX, x0, x1); i.y = clamp(i.wantY, y0, y1);
                if (hit(done, i, i.x, i.y, r.gap)) {
                    float bx = i.x, by = i.y, least = Float.MAX_VALUE;
                    List<Float> xs = new ArrayList<>(), ys = new ArrayList<>();
                    // Dạt sang bên thì vẫn thẳng mép với cái đang chiếm chỗ.
                    xs.add(i.x); xs.add(x0); xs.add(x1);
                    ys.add(i.y); ys.add(y0); ys.add(y1);
                    for (Item p : done) { xs.add(p.x + p.w + r.gap + 1); xs.add(p.x - i.w - r.gap - 1); xs.add(p.x); xs.add(p.x + p.w - i.w); ys.add(p.y + p.h + r.gap + 1); ys.add(p.y - i.h - r.gap - 1); }
                    for (float a : xs) for (float b : ys) {
                        float x = clamp(a, x0, x1), y = clamp(b, y0, y1);
                        float d = Math.abs(x - i.x) * 1.2f + Math.abs(y - i.y) + (pane(r.panes, x + i.w / 2, y + i.h / 2) == i.pane ? 0 : 600);
                        if (d < least && !hit(done, i, x, y, r.gap)) { least = d; bx = x; by = y; }
                    }
                    i.x = bx; i.y = by;
                    if (least == Float.MAX_VALUE && stuck == null) stuck = i;
                }
                done.add(i);
            }
            if (stuck == null) return true;
            if (k < group.size()) { order.remove(stuck); order.add(0, stuck); }
        }
        return false;
    }

    private static boolean hit(List<Item> done, Item i, float x, float y, float gap) {
        for (Item p : done) if (x < p.x + p.w + gap && x + i.w + gap > p.x && y < p.y + p.h + gap && y + i.h + gap > p.y) return true;
        return false;
    }

    /** Giữ trong khung app để không tràn sang app bên cạnh, rộng hơn khung thì nằm giữa. */
    private static float within(float v, float from, float to, float size, float gap) {
        return to - from > size + 2 * gap ? clamp(v, from + gap, to - size - gap) : (from + to - size) / 2;
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(Math.max(lo, hi), v)); }
}
