package com.evcar.launcher.auto;

/**
 * Android Auto chỉ báo điểm chạm, quãng kéo và hệ số chụm, không báo ngón tay đặt ở đâu.
 * Lớp này dựng lại ngón tay cho app trong ô: kéo và chụm đều bắt đầu từ giữa ô.
 */
final class Fingers {
    static final int DOWN = 0, UP = 1, MOVE = 2, SECOND_DOWN = 5 | 1 << 8, SECOND_UP = 6 | 1 << 8;

    interface Out { void send(int action, int count, float x0, float y0, float x1, float y1); }

    private static final int NONE = 0, DRAG = 1, PINCH = 2;
    private final Out out;
    private int state;
    private float w, h, x, y, span;

    Fingers(Out out) { this.out = out; }

    void size(float width, float height) { if (w == width && h == height) return; end(); w = width; h = height; }

    void tap(float px, float py) {
        end();
        px = clamp(px, 0, w - 1); py = clamp(py, 0, h - 1);
        out.send(DOWN, 1, px, py, 0, 0);
        out.send(UP, 1, px, py, 0, 0);
    }

    /** dx, dy tính như GestureDetector: dương là nội dung cuộn tới, tức ngón tay đi ngược lại. */
    void scroll(float dx, float dy) {
        if (w <= 0 || h <= 0) return;
        if (state == PINCH) end();
        float tx = -dx, ty = -dy;
        // Quãng dài hơn nửa ô thì chia nhỏ, ngón tay ra khỏi ô thì nhấc lên và đặt lại giữa ô.
        int steps = (int) Math.max(2, Math.ceil(Math.max(Math.abs(tx) / (w / 4), Math.abs(ty) / (h / 4))));
        for (int i = 0; i < steps; i++) {
            float sx = tx / steps, sy = ty / steps;
            if (state == DRAG && !inside(x + sx, y + sy)) end();
            if (state == NONE) { x = w / 2; y = h / 2; state = DRAG; out.send(DOWN, 1, x, y, 0, 0); }
            x += sx; y += sy;
            out.send(MOVE, 1, x, y, 0, 0);
        }
    }

    /** Vận tốc của ngón tay. Đang kéo thì nhấc ngay để app tự trôi tiếp. */
    void fling(float vx, float vy) {
        if (state == NONE) scroll(-clamp(vx * .1f, -w * .4f, w * .4f), -clamp(vy * .1f, -h * .4f, h * .4f));
        end();
    }

    void scale(float factor) {
        if (w <= 0 || h <= 0 || !(factor > 0) || Float.isInfinite(factor)) return;
        if (state == DRAG) end();
        float side = Math.min(w, h), min = side * .12f, max = side * .9f;
        factor = clamp(factor, .4f, 2.5f);
        if (state == PINCH && (span * factor < min || span * factor > max)) end();
        if (state == NONE) {
            state = PINCH;
            span = factor > 1 ? side * .3f : side * .7f;
            out.send(DOWN, 1, w / 2 - span / 2, h / 2, 0, 0);
            pinch(SECOND_DOWN);
        }
        float from = span, to = clamp(span * factor, min, max);
        for (int i = 1; i <= 3; i++) { span = from + (to - from) * i / 3; pinch(MOVE); }
    }

    void end() {
        if (state == DRAG) out.send(UP, 1, x, y, 0, 0);
        else if (state == PINCH) { pinch(SECOND_UP); out.send(UP, 1, w / 2 - span / 2, h / 2, 0, 0); }
        state = NONE;
    }

    private void pinch(int action) { out.send(action, 2, w / 2 - span / 2, h / 2, w / 2 + span / 2, h / 2); }
    private boolean inside(float px, float py) { return px >= w * .04f && px <= w * .96f && py >= h * .04f && py <= h * .96f; }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
}
