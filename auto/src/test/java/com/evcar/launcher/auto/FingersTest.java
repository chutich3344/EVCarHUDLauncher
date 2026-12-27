package com.evcar.launcher.auto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class FingersTest {
    private final List<float[]> sent = new ArrayList<>();
    private final Fingers f = new Fingers(new Fingers.Out() {
        @Override public void send(int a, int n, float x0, float y0, float x1, float y1) { sent.add(new float[]{a, n, x0, y0, x1, y1}); }
    });

    private float[] last() { return sent.get(sent.size() - 1); }

    /** Mỗi lần đặt ngón đều phải nhấc, và ngón không bao giờ ra khỏi ô. */
    private void sound(float w, float h) {
        int down = 0;
        for (float[] e : sent) {
            int a = (int) e[0];
            if (a == Fingers.DOWN) { assertEquals(0, down); down = 1; }
            else if (a == Fingers.SECOND_DOWN) { assertEquals(1, down); down = 2; }
            else if (a == Fingers.SECOND_UP) { assertEquals(2, down); down = 1; }
            else if (a == Fingers.UP) { assertEquals(1, down); down = 0; }
            else assertEquals(down, (int) e[1]);
            for (int i = 0; i < e[1]; i++) assertTrue(e[2 + 2 * i] >= 0 && e[2 + 2 * i] <= w && e[3 + 2 * i] >= 0 && e[3 + 2 * i] <= h);
        }
        assertEquals(0, down);
    }

    @Test public void tapKeepsItsPlace() {
        f.size(600, 700); f.tap(120, 80);
        assertEquals(2, sent.size());
        assertEquals(120, sent.get(0)[2], 0); assertEquals(80, last()[3], 0);
        sound(600, 700);
    }

    @Test public void contentScrollsDownWhenFingerGoesUp() {
        f.size(600, 700); f.scroll(0, 100);
        assertEquals(250, last()[3], .01);
        f.end(); sound(600, 700);
    }

    @Test public void longDragStaysInside() {
        f.size(600, 700);
        for (int i = 0; i < 40; i++) f.scroll(35, -90);
        f.scroll(5000, 5000);
        f.end(); sound(600, 700);
    }

    @Test public void pinchFollowsFactor() {
        f.size(600, 700); f.scale(1.2f);
        float a = last()[4] - last()[2];
        f.scale(1.2f);
        assertEquals(1.2, (last()[4] - last()[2]) / a, .01);
        for (int i = 0; i < 30; i++) f.scale(1.3f);
        for (int i = 0; i < 30; i++) f.scale(.7f);
        f.scale(Float.NaN); f.scale(0);
        f.end(); sound(600, 700);
    }

    @Test public void mixedGesturesNeverLeaveAFingerDown() {
        f.size(600, 700);
        f.scroll(10, 10); f.scale(.9f); f.scroll(3, 3); f.tap(5, 5); f.fling(900, -4000); f.scroll(8, 0); f.fling(100, 0);
        f.scroll(8, 0); f.size(300, 700); f.scale(2); f.tap(9999, -5);
        sound(600, 700);
    }

    @Test public void nothingHappensBeforeThePaneHasASize() { f.scroll(5, 5); f.scale(2); f.end(); assertTrue(sent.isEmpty()); }
}
