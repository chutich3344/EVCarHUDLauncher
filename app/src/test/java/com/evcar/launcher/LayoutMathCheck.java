package com.evcar.launcher;

import java.util.Random;

/** Chạy bằng java thuần, không cần thư viện test. */
public final class LayoutMathCheck {
    static int n;
    static void ok(boolean b, String m) { n++; if (!b) throw new AssertionError(m); }

    public static void main(String[] a) {
        Random rnd = new Random(7);
        int[][] sizes = {{1920, 720}, {1280, 720}, {1024, 600}, {2560, 960}, {720, 1280}};
        for (int[] z : sizes) for (int mode = 0; mode < 5; mode++) {
            float[] r = LayoutMath.defaults();
            for (int step = 0; step < 400; step++) {
                LayoutMath m = LayoutMath.compute(mode, r, z[0], z[1], 10);
                ok(m.panes.length == LayoutMath.count(mode), "count");
                for (int i = 0; i < m.panes.length; i++) {
                    int[] p = m.panes[i];
                    ok(p[0] >= 0 && p[1] >= 0 && p[2] <= z[0] && p[3] <= z[1], "outside " + mode);
                    ok(p[2] - p[0] >= z[0] * 0.18f && p[3] - p[1] >= z[1] * 0.18f, "too small " + mode);
                    for (int j = 0; j < i; j++) {
                        int[] q = m.panes[j];
                        ok(p[0] >= q[2] || q[0] >= p[2] || p[1] >= q[3] || q[1] >= p[3], "overlap " + mode);
                    }
                }
                if (m.dividers.length == 0) break;
                LayoutMath.Divider d = m.dividers[rnd.nextInt(m.dividers.length)];
                float x = rnd.nextFloat() * z[0] * 1.4f - z[0] * 0.2f, y = rnd.nextFloat() * z[1] * 1.4f - z[1] * 0.2f;
                r = LayoutMath.drag(mode, r, d.ratio, x, y, z[0], z[1]);
                // Đường chia phải nằm dưới ngón tay khi còn trong giới hạn.
                for (LayoutMath.Divider e : LayoutMath.compute(mode, r, z[0], z[1], 10).dividers)
                    if (e.ratio == d.ratio) {
                        float f = d.horizontalLine ? y / z[1] : x / z[0];
                        float at = d.horizontalLine ? (e.y + 5f) / z[1] : (e.x + 5f) / z[0];
                        if (f > 0.42f && f < 0.58f && mode != LayoutMath.THREE) ok(Math.abs(f - at) < 0.02f, "follow " + mode);
                    }
            }
        }
        ok(YouTubeRules.allowed("https://m.youtube.com/watch?v=a|b"), "yt");
        ok(YouTubeRules.allowed("https://consent.youtube.com/m?x=1"), "consent");
        ok(!YouTubeRules.remember("https://consent.youtube.com/m?x=1"), "consent not stored");
        ok(YouTubeRules.allowed("https://youtu.be/abc"), "short");
        for (String bad : new String[]{null, "", "http://m.youtube.com/", "intent://m.youtube.com/#Intent;end", "vnd.youtube:abc",
                "https://youtube.com.evil.example/", "https://evilyoutube.com/", "https://evil.example/?youtube.com", "https://youtube.com@evil.example/", "file:///sdcard/a"})
            ok(!YouTubeRules.allowed(bad), "blocked " + bad);
        System.out.println("OK " + n + " checks");
    }
}
