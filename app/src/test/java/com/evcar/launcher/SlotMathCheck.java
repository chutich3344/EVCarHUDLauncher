package com.evcar.launcher;

import java.util.*;

/** java -cp ... com.evcar.launcher.SlotMathCheck */
public final class SlotMathCheck {
    public static void main(String[] a) {
        Random r = new Random(7);
        int n = 0, bad = 0, tried = 0, stayed = 0;
        for (int k = 0; k < 40000; k++) {
            int w = 700 + r.nextInt(800), h = 560 + r.nextInt(500), mode = r.nextInt(5);
            float d = 1f + r.nextFloat() * .5f;
            int[][] panes = LayoutMath.compute(mode, LayoutMath.defaults(), w, h, 10).panes;
            List<SlotMath.Cell> cells = SlotMath.cells(panes, d);
            for (SlotMath.Cell c : cells) check(c.x >= 0 && c.y >= 0 && c.x + c.w <= w + 1 && c.y + c.h <= h + 1 && SlotMath.near(cells, c.cx(), c.cy()) == c);
            int[][] now = LayoutMath.compute(mode, new float[]{.3f + r.nextFloat() * .4f, .3f + r.nextFloat() * .4f, .3f + r.nextFloat() * .1f, .3f + r.nextFloat() * .4f, .3f + r.nextFloat() * .4f}, w, h, 10).panes;
            float[][] fb = {{0, 1}, {0, .34f}, {1, .24f}, {1, 1}};
            float[][] size = {{116, 114}, {190 + r.nextInt(90), 66}, {200, 70}, {60, 60}};
            List<SlotMath.Item> l = new ArrayList<>();
            for (int i = 0; i < 4; i++) l.add(new SlotMath.Item("" + i, size[i][0] * d, size[i][1] * d, r.nextInt(200),
                    r.nextInt(3) == 0 ? null : SlotMath.modern(panes, r.nextBoolean() ? new float[]{r.nextFloat(), r.nextFloat()} : new float[]{r.nextFloat(), r.nextFloat(), r.nextInt(2), r.nextInt(2)}, size[i][0] * d, size[i][1] * d, w, h), fb[i]));
            SlotMath.arrange(l, new SlotMath.Room(now, panes, w, h, 12 * d, 6 * d), new ArrayList<SlotMath.Item>(), new ArrayList<SlotMath.Item>(), true);
            for (SlotMath.Item x : l) if (x.at != null) {
                tried++;
                int[] p = now[(int) x.at[4]];
                if (x.x >= p[0] - 1 && x.y >= p[1] - 1 && x.x + x.w <= p[2] + 1 && x.y + x.h <= p[3] + 1) stayed++;
            }
            boolean hit = false;
            for (int i = 0; i < 4; i++) {
                SlotMath.Item x = l.get(i);
                check(x.x >= 0 && x.y >= 0 && x.x + x.w <= w && x.y + x.h <= h);
                for (int j = 0; j < i; j++) { SlotMath.Item y = l.get(j); hit |= x.x < y.x + y.w && y.x < x.x + x.w && x.y < y.y + y.h && y.y < x.y + x.h; }
            }
            n++;
            if (hit) bad++;
        }
        System.out.println("Ở yên trong ô " + stayed + "/" + tried + ", đè nhau " + bad);
        check(bad == 0 && stayed > tried * .97);
        // Kéo đường chia hẹp lại rồi rộng ra: về đúng chỗ và cỡ cũ.
        {
            int[][] wide = {{0, 0, 600, 700}, {610, 0, 1000, 700}}, thin = {{0, 0, 200, 700}, {210, 0, 1000, 700}};
            float[] at = SlotMath.modern(wide, new float[]{.55f, .2f, 1, 0}, 240, 80, 1000, 700);
            float[] was = null;
            for (int[][] p : new int[][][]{wide, thin, wide}) {
                SlotMath.Item m = new SlotMath.Item("m", 240, 80, 100, at, null);
                SlotMath.arrange(new ArrayList<>(Collections.singletonList(m)), new SlotMath.Room(p, p, 1000, 700, 12, 6), new ArrayList<SlotMath.Item>(), new ArrayList<SlotMath.Item>(), true);
                check(m.x + m.w <= p[0][2]);
                if (p == thin) check(m.fit < 1);
                else if (was == null) was = new float[]{m.x, m.y, m.fit};
                else check(Math.abs(was[0] - m.x) < 1 && Math.abs(was[1] - m.y) < 1 && was[2] == 1 && m.fit == 1);
            }
        }
        // Thả gần một bong bóng khác thì thẳng mép với nó, dù rộng hẹp khác nhau, và nhớ lại đúng chỗ.
        int same = 0, all = 0;
        for (int k = 0; k < 4000; k++) {
            int w = 1000, h = 700;
            int[][] panes = LayoutMath.compute(1, LayoutMath.defaults(), w, h, 10).panes;
            List<SlotMath.Cell> cells = SlotMath.cells(panes, 1);
            boolean right = r.nextBoolean();
            SlotMath.Item o = new SlotMath.Item("o", 60 + r.nextInt(120), 60, 0, null, null);
            int[] p = panes[r.nextInt(2)];
            o.x = right ? p[2] - 20 - r.nextInt(60) - o.w : p[0] + 20 + r.nextInt(60); o.y = 200;
            SlotMath.Item m = new SlotMath.Item("m", 60 + r.nextInt(120), 60, 0, null, null);
            float x = (right ? o.x + o.w - m.w / 2 : o.x + m.w / 2) + r.nextInt(20) - 10, y = o.y + 60 + 40 + r.nextInt(10);
            if (right != x > (p[0] + p[2]) / 2f) continue;
            float[] at = SlotMath.snap(panes, m, x, y, w, h, 12, 6, 1, Collections.singletonList(o), new ArrayList<SlotMath.Item>());
            check(at.length == 5 && (at[2] > 0) == right);
            m = new SlotMath.Item("m", m.w, m.h, 0, at, null);
            List<SlotMath.Item> one = new ArrayList<>(Collections.singletonList(m));
            SlotMath.arrange(one, new SlotMath.Room(panes, panes, w, h, 12, 6), new ArrayList<SlotMath.Item>(), new ArrayList<SlotMath.Item>(), true);
            all++;
            if (Math.abs(right ? m.x + m.w - o.x - o.w : m.x - o.x) < 1) same++;
            float[] back = SlotMath.anchor(panes, m);
            for (int i = 0; i < 5; i++) check(Math.abs(back[i] - at[i]) < .002f);
        }
        check(same > all * .97);
        System.out.println("Thẳng mép " + same + "/" + all);
        System.out.println("SlotMath OK, " + n + " cách xếp");
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
