package com.evcar.launcher;

/** Tính vị trí các khung. Không phụ thuộc Android nên test được bằng Java thuần. */
final class LayoutMath {
    static final int SINGLE = 0, DUAL = 1, THREE = 2, STACK_RIGHT = 3, STACK_LEFT = 4;
    /** Chỉ số tỉ lệ: hai khung, 3 dọc (khung 1), 3 dọc (khung 2), trái/phải khi xếp chồng, trên/dưới. */
    static final int R_DUAL = 0, R_A = 1, R_B = 2, R_SIDE = 3, R_STACK = 4;
    static final float MIN = 0.2f;

    static final class Divider {
        final int ratio, x, y, w, h;
        final boolean horizontalLine;
        Divider(int ratio, boolean horizontalLine, int x, int y, int w, int h) {
            this.ratio = ratio; this.horizontalLine = horizontalLine;
            this.x = x; this.y = y; this.w = w; this.h = h;
        }
    }

    /** Mỗi khung là {trái, trên, phải, dưới}. */
    int[][] panes;
    Divider[] dividers;

    static float[] defaults() { return new float[]{0.62f, 0.34f, 0.33f, 0.62f, 0.5f}; }

    static int count(int mode) { return mode == SINGLE ? 1 : mode == DUAL ? 2 : 3; }

    static LayoutMath compute(int mode, float[] r, int w, int h, int gap) {
        LayoutMath m = new LayoutMath();
        if (mode == SINGLE) {
            m.panes = new int[][]{{0, 0, w, h}};
            m.dividers = new Divider[0];
        } else if (mode == DUAL) {
            int a = part(w - gap, r[R_DUAL]);
            m.panes = new int[][]{{0, 0, a, h}, {a + gap, 0, w, h}};
            m.dividers = new Divider[]{new Divider(R_DUAL, false, a, 0, gap, h)};
        } else if (mode == THREE) {
            int free = w - 2 * gap, a = part(free, r[R_A]), b = part(free, r[R_B]);
            int x2 = a + gap, x3 = x2 + b + gap;
            m.panes = new int[][]{{0, 0, a, h}, {x2, 0, x2 + b, h}, {x3, 0, w, h}};
            m.dividers = new Divider[]{new Divider(R_A, false, a, 0, gap, h),
                    new Divider(R_B, false, x2 + b, 0, gap, h)};
        } else {
            boolean right = mode == STACK_RIGHT;
            int a = part(w - gap, right ? r[R_SIDE] : 1 - r[R_SIDE]), v = part(h - gap, r[R_STACK]);
            int sx = right ? a + gap : 0, ex = right ? w : a;
            int[] top = {sx, 0, ex, v}, bottom = {sx, v + gap, ex, h};
            m.panes = right ? new int[][]{{0, 0, a, h}, top, bottom}
                    : new int[][]{top, bottom, {a + gap, 0, w, h}};
            m.dividers = new Divider[]{new Divider(R_SIDE, false, a, 0, gap, h),
                    new Divider(R_STACK, true, sx, v, ex - sx, gap)};
        }
        return m;
    }

    /** Trả về bộ tỉ lệ mới khi đường chia được kéo tới điểm (x, y). */
    static float[] drag(int mode, float[] old, int ratio, float x, float y, int w, int h) {
        float[] r = old.clone();
        float fx = x / w, fy = y / h;
        if (ratio == R_DUAL) r[R_DUAL] = clamp(fx, MIN, 1 - MIN);
        else if (ratio == R_SIDE) r[R_SIDE] = clamp(mode == STACK_LEFT ? 1 - fx : fx, MIN, 1 - MIN);
        else if (ratio == R_STACK) r[R_STACK] = clamp(fy, MIN, 1 - MIN);
        else if (ratio == R_A) {
            float end = r[R_A] + r[R_B];
            r[R_A] = clamp(fx, MIN, end - MIN);
            r[R_B] = end - r[R_A];
        } else r[R_B] = clamp(fx - r[R_A], MIN, 1 - MIN - r[R_A]);
        return r;
    }

    private static int part(int total, float f) { return Math.round(total * f); }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
}
