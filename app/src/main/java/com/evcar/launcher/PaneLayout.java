package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/** Xếp các khung và đường chia. Khi kéo chỉ vẽ khung mờ, thả tay mới đổi kích thước để trang web không giật. */
@SuppressLint("ViewConstructor")
final class PaneLayout extends ViewGroup {
    interface Host { void onRatios(float[] r); }

    static final int BARS = 0, RAY = 1, RATIO = 2, STRING = 3;
    private static final int CORNER = 10;
    private final PaneView[] panes;
    private final Handle[] handles = new Handle[2];
    private final View preview;
    private final Host host;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Store s;
    private Theme theme;
    private int active;
    private float[] dragging;
    /** Đang kéo: tỉ lệ nào, ngón tay ở đâu dọc theo đường chia, độ cong của dây đàn. */
    private int dragRatio;
    private float along, bend, bendSpeed, swing;

    PaneLayout(Context c, PaneView[] panes, Host host) {
        super(c);
        this.panes = panes;
        this.host = host;
        for (PaneView p : panes) addView(p);
        preview = new View(c) { @Override protected void onDraw(Canvas g) { drawPreview(g); } };
        preview.setVisibility(GONE);
        addView(preview);
        for (int i = 0; i < 2; i++) addView(handles[i] = new Handle(c));
    }

    void apply(Store store, Theme t) {
        s = store;
        theme = t;
        setBackgroundColor(t.bg);
        int n = LayoutMath.count(s.mode);
        for (int i = 0; i < 3; i++) {
            PaneView p = panes[s.order[i]];
            p.style(t, s.round ? dp(CORNER) : 0);
            p.setShowing(i < n);
        }
        requestLayout();
        invalidate();
    }

    /** Vị trí đang chọn, tính từ trái sang. */
    void setActive(int position) { active = position; preview.invalidate(); invalidate(); }

    private int edge() { return s.round ? dp(6) : 0; }
    private int gap() { return dp(s.round ? 10 : 6); }

    /** Nút trong các ô đang hiện mà bong bóng nên tránh. */
    void keys(java.util.List<SlotMath.Item> hard, java.util.List<SlotMath.Item> soft) {
        if (s == null) return;
        for (int i = 0; i < LayoutMath.count(s.mode); i++) {
            java.util.List<View> a = new java.util.ArrayList<>(), b = new java.util.ArrayList<>();
            panes[s.order[i]].keys(a, b);
            for (View v : a) block(v, hard);
            for (View v : b) block(v, soft);
            // Ô địa chỉ của Google Maps nằm trên cùng, bong bóng nên chừa ra.
            PaneView p = panes[s.order[i]];
            if (p.hasMap()) soft.add(SlotMath.block(p.getLeft(), p.getTop(), p.getWidth(), dp(60)));
        }
    }

    private void block(View v, java.util.List<SlotMath.Item> out) {
        if (v.getWidth() == 0 || !v.isShown()) return;
        android.graphics.Rect r = new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight());
        offsetDescendantRectToMyCoords(v, r);
        out.add(SlotMath.block(r.left, r.top, r.width(), r.height()));
    }

    /** Khung của các ô đang hiện, theo toạ độ của view này. */
    int[][] rects() {
        if (s == null || getWidth() == 0) return new int[0][];
        return shifted(s.ratios);
    }

    /** Như trên, nhưng các đường chia ở chỗ gốc. */
    int[][] usual() { return s == null || getWidth() == 0 ? new int[0][] : shifted(LayoutMath.defaults()); }

    private int[][] shifted(float[] ratios) {
        int[][] out = math(ratios).panes;
        for (int[] q : out) for (int i = 0; i < 4; i++) q[i] += edge();
        return out;
    }

    private LayoutMath math(float[] r) {
        int e = edge();
        return LayoutMath.compute(s.mode, r, Math.max(1, getWidth() - 2 * e), Math.max(1, getHeight() - 2 * e), gap());
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (s == null) return;
        LayoutMath m = math(s.ratios);
        int e = edge();
        for (int i = 0; i < m.panes.length; i++) {
            int[] q = m.panes[i];
            place(panes[s.order[i]], q[0] + e, q[1] + e, q[2] + e, q[3] + e);
        }
        place(preview, 0, 0, getWidth(), getHeight());
        layoutHandles(m);
    }

    private void layoutHandles(LayoutMath m) {
        int e = edge(), pad = dp(13);
        for (int i = 0; i < 2; i++) {
            Handle h = handles[i];
            boolean on = i < m.dividers.length;
            h.setVisibility(on ? VISIBLE : GONE);
            if (!on) continue;
            LayoutMath.Divider d = h.divider = m.dividers[i];
            int px = d.horizontalLine ? 0 : pad, py = d.horizontalLine ? pad : 0;
            // Vùng chạm chỉ ở giữa đường chia, phần còn lại nhường cho nội dung khung.
            int len = dp(130), cx = d.x + d.w / 2 + e, cy = d.y + d.h / 2 + e;
            int hw = d.horizontalLine ? Math.min(len, d.w) / 2 : d.w / 2 + px;
            int hh = d.horizontalLine ? d.h / 2 + py : Math.min(len, d.h) / 2;
            place(h, cx - hw, cy - hh, cx + hw, cy + hh);
        }
    }

    private static void place(View v, int l, int t, int r, int b) {
        v.measure(MeasureSpec.makeMeasureSpec(Math.max(0, r - l), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0, b - t), MeasureSpec.EXACTLY));
        v.layout(l, t, r, b);
    }

    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (s == null || dragging != null || s.mode == LayoutMath.SINGLE || active >= LayoutMath.count(s.mode)) return;
        PaneView p = panes[s.order[active]];
        // Viền quanh ô đang chọn, khớp với ô được tô trong sơ đồ.
        float w = dp(3), out = s.round ? w / 2 : -w / 2, r = s.round ? dp(CORNER) + out : 0;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(w);
        paint.setColor(theme.accent);
        c.drawRoundRect(p.getLeft() - out, p.getTop() - out, p.getRight() + out, p.getBottom() + out, r, r, paint);
    }

    /** Trong lúc kéo: ô đổi cỡ theo ngón tay, nội dung thay bằng biểu tượng để trang web không phải vẽ lại liên tục. */
    private void drawPreview(Canvas c) {
        if (dragging == null) return;
        c.drawColor(theme.bg);
        LayoutMath m = math(dragging);
        int e = edge();
        float r = s.round ? dp(CORNER) : 0;
        for (int i = 0; i < m.panes.length; i++) {
            int[] q = m.panes[i];
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.pane);
            c.drawRoundRect(q[0] + e, q[1] + e, q[2] + e, q[3] + e, r, r, paint);
            android.graphics.drawable.Drawable icon = panes[s.order[i]].icon();
            if (icon == null) continue;
            int half = dp(36), cx = (q[0] + q[2]) / 2 + e, cy = (q[1] + q[3]) / 2 + e;
            android.graphics.Rect old = icon.copyBounds();
            icon.setBounds(cx - half, cy - half, cx + half, cy + half);
            icon.draw(c);
            icon.setBounds(old);
        }
        for (LayoutMath.Divider d : m.dividers) {
            boolean on = d.ratio == dragRatio;
            float cx = d.x + d.w / 2f + e, cy = d.y + d.h / 2f + e;
            if (on) drawLive(c, d, cx, cy, e); else drawGrip(c, d.horizontalLine, cx, cy);
        }
        // Lò xo của dây đàn và vạch: chạy tới khi gần đứng yên.
        bendSpeed += (-bend * 0.18f - bendSpeed * 0.16f);
        bend += bendSpeed;
        swing = Math.min(1, swing + 0.12f);
        if (swing < 1 || Math.abs(bend) + Math.abs(bendSpeed) > 0.5f) preview.postInvalidateOnAnimation();
    }

    /** Đường chia đang kéo. Vẽ như đường dọc rồi xoay nếu nằm ngang. */
    private void drawLive(Canvas c, LayoutMath.Divider d, float cx, float cy, int e) {
        c.save();
        float from, to, at;
        if (d.horizontalLine) { c.rotate(-90, cx, cy); from = cy - d.w / 2f; to = cy + d.w / 2f; at = cy + (along - cx); }
        else { from = d.y + e; to = d.y + d.h + e; at = along; }
        at = Math.max(from + dp(40), Math.min(to - dp(40), at));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(theme.accent);
        if (s.grip == RAY) {
            for (int i = 4; i >= 1; i--) { paint.setAlpha(26); paint.setStrokeWidth(dp(5 * i) * swing); c.drawLine(cx, from, cx, to, paint); }
            paint.setAlpha(255);
            paint.setStrokeWidth(dp(3));
            c.drawLine(cx, from, cx, to, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setStrokeWidth(dp(6));
            c.drawLine(cx, at - dp(34) * swing, cx, at + dp(34) * swing, paint);
        } else if (s.grip == STRING) {
            android.graphics.Path p = new android.graphics.Path();
            p.moveTo(cx, from);
            p.quadTo(cx + bend * 2, at, cx, to);
            paint.setStrokeWidth(dp(4));
            c.drawPath(p, paint);
            paint.setStyle(Paint.Style.FILL);
            float t = (at - from) / (to - from);
            c.drawCircle(cx + 2 * bend * 2 * t * (1 - t), from + (at - from) * 2 * t * (1 - t) + (to - from) * t * t, dp(13), paint);
        } else {
            paint.setStrokeWidth(dp(2));
            c.drawLine(cx, from, cx, to, paint);
            if (s.grip == BARS) {
                float gap = dp(4) + dp(5) * swing + Math.min(dp(8), Math.abs(bend) * 0.3f), half = dp(17) + dp(9) * swing;
                paint.setStrokeWidth(dp(5));
                for (int k = -1; k <= 1; k += 2) c.drawLine(cx + k * gap, at - half, cx + k * gap, at + half, paint);
            }
        }
        c.restore();
        paint.setAlpha(255);
        if (s.grip != RATIO) return;
        // Nút tỉ lệ luôn đứng thẳng để đọc được số.
        float x = d.horizontalLine ? along : cx, y = d.horizontalLine ? cy : along;
        int a = Math.round((d.horizontalLine ? d.y : d.x) * 100f / Math.max(1, d.horizontalLine ? getHeight() - 2 * e : getWidth() - 2 * e));
        if (s.mode == LayoutMath.THREE && d.ratio == LayoutMath.R_B) a = Math.round((d.x + d.w) * 100f / Math.max(1, getWidth()));
        float w = dp(58) * swing, h = dp(24);
        x = Math.max(w + dp(4), Math.min(getWidth() - w - dp(4), x));
        y = Math.max(h + dp(4), Math.min(getHeight() - h - dp(4), y));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.accent);
        c.drawRoundRect(x - w, y - h, x + w, y + h, h, h, paint);
        paint.setColor(theme.onAccent);
        paint.setTextSize(dp(20));
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.CENTER);
        float base = y - (paint.ascent() + paint.descent()) / 2;
        c.drawText(String.valueOf(a), x - dp(24), base, paint);
        c.drawText(String.valueOf(100 - a), x + dp(24), base, paint);
    }

    private void drawGrip(Canvas c, boolean horizontal, float cx, float cy) {
        c.save();
        if (horizontal) c.rotate(90, cx, cy);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        if (s.grip == BARS) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.bg);
            c.drawRoundRect(cx - dp(9), cy - dp(24), cx + dp(9), cy + dp(24), dp(4), dp(4), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(theme.ink);
            paint.setStrokeWidth(dp(3));
            for (int k = -1; k <= 1; k += 2) c.drawLine(cx + k * dp(4), cy - dp(15), cx + k * dp(4), cy + dp(15), paint);
        } else if (s.grip == RAY) {
            paint.setColor(theme.accent);
            paint.setStrokeWidth(dp(4));
            c.drawLine(cx, cy - dp(30), cx, cy + dp(30), paint);
        } else if (s.grip == RATIO) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.ink);
            c.drawCircle(cx, cy, dp(13), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(theme.bg);
            paint.setStrokeWidth(dp(2));
            for (int k = -1; k <= 1; k += 2) {
                c.drawLine(cx + k * dp(3), cy - dp(4), cx + k * dp(7), cy, paint);
                c.drawLine(cx + k * dp(3), cy + dp(4), cx + k * dp(7), cy, paint);
            }
        } else {
            paint.setColor(theme.quiet);
            paint.setStrokeWidth(dp(2));
            c.drawLine(cx, cy - dp(56), cx, cy + dp(56), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.ink);
            c.drawCircle(cx, cy, dp(8), paint);
        }
        c.restore();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private final class Handle extends View {
        LayoutMath.Divider divider;
        private final GestureDetector taps;

        Handle(Context c) {
            super(c);
            setContentDescription(c.getString(R.string.divider));
            taps = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    int e = edge();
                    if (dragging == null) { swing = 0; bend = 0; bendSpeed = 0; for (PaneView pane : panes) pane.surfaceDragHidden(true); }
                    dragRatio = divider.ratio;
                    along = divider.horizontalLine ? getLeft() + b.getX() : getTop() + b.getY();
                    float limit = dp(46);
                    bend = Math.max(-limit, Math.min(limit, bend + (divider.horizontalLine ? dy : dx) * 0.7f));
                    dragging = LayoutMath.drag(s.mode, dragging == null ? s.ratios : dragging, divider.ratio,
                            getLeft() + b.getX() - e, getTop() + b.getY() - e,
                            PaneLayout.this.getWidth() - 2 * e, PaneLayout.this.getHeight() - 2 * e);
                    preview.setVisibility(VISIBLE);
                    preview.invalidate();
                    Handle.this.invalidate();
                    PaneLayout.this.invalidate();
                    return true;
                }
            });
            taps.setIsLongpressEnabled(false);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            taps.onTouchEvent(e);
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && dragging != null) {
                float[] done = dragging;
                dragging = null;
                preview.setVisibility(GONE);
                if (a == MotionEvent.ACTION_UP) host.onRatios(done);
                for (PaneView pane : panes) pane.surfaceDragHidden(false);
                PaneLayout.this.invalidate();
                invalidate();
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            // Khi kéo, vạch được vẽ trong lớp xem trước. Dời view này giữa cử chỉ sẽ làm mất bước kéo.
            if (divider != null && theme != null && dragging == null)
                drawGrip(c, divider.horizontalLine, getWidth() / 2f, getHeight() / 2f);
        }
    }
}
