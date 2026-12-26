package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;

/** Lớp bong bóng nằm trên các ô trong EVLauncher. Chỗ trống vẫn chạm xuyên xuống ô bên dưới. */
@SuppressLint("ViewConstructor")
final class BubbleLayer extends FrameLayout implements Bubbles.Stage {
    private final PaneLayout panes;
    final Bubbles bubbles;

    BubbleLayer(Context c, PaneLayout panes) {
        super(c);
        this.panes = panes;
        setClipChildren(false);
        bubbles = new Bubbles(c, this, "in");
        panes.addOnLayoutChangeListener(new OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int a, int d, int e, int f) {
                // Chỉ dựng lại khi đổi chiều cao: cập nhật chữ cũng gây xếp lại, gọi mỗi lần sẽ lặp vô tận.
                final boolean high = b - t != f - d;
                post(new Runnable() { @Override public void run() { if (high) bubbles.sync(); bubbles.seat(true); } });
            }
        });
    }

    @Override public int width() { return panes.getWidth(); }
    @Override public int height() { return panes.getHeight(); }
    @Override public int[][] rects() { return panes.rects(); }
    @Override public int[][] usual() { return panes.usual(); }
    @Override public boolean shrinks() { return true; }
    @Override public void keys(java.util.List<SlotMath.Item> hard, java.util.List<SlotMath.Item> soft) { panes.keys(hard, soft); }
    @Override public void add(BubbleView v) { v.setAlpha(0); v.animate().alpha(1).setDuration(200); addView(v, new LayoutParams(-2, -2)); }
    @Override public void remove(BubbleView v) { removeView(v); }
    @Override public void move(BubbleView v, int x, int y, boolean animate) {
        boolean fresh = v.getTag() == null;
        v.setTag(this);
        v.setPivotX(0); v.setPivotY(0);
        float z = v.fit;
        ViewPropertyAnimator a = v.animate();
        if (!animate || fresh) { a.cancel(); v.setAlpha(1); v.setTranslationX(x); v.setTranslationY(y); if (!v.isDragged()) { v.setScaleX(z); v.setScaleY(z); } }
        else a.translationX(x).translationY(y).scaleX(z).scaleY(z).alpha(1).setDuration(280).setInterpolator(new OvershootInterpolator(1.1f));
    }
    @Override public void showGrid(View v) { addView(v, 0, new LayoutParams(-1, -1)); }
    @Override public void hideGrid(View v) { removeView(v); }
    @Override public void onHome() { }
    Runnable ask;
    @Override public Runnable askWaze() { return ask; }
}
