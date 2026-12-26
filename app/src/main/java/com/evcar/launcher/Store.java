package com.evcar.launcher;

import android.content.Context;
import android.content.SharedPreferences;

/** Mọi lựa chọn được nhớ qua lần khởi động sau. */
final class Store {
    private final SharedPreferences p;
    int mode, theme, size, margin, grip;
    boolean railRight, round, date, full;
    float[] ratios = LayoutMath.defaults();
    int[] order = {0, 1, 2};
    boolean[] youtube = new boolean[3];
    String[] url = new String[3];
    /** App đặt trong từng ô, dạng gói/màn hình. */
    String[] app = new String[3];
    boolean windows;

    /** Hết bài tự sang bài tiếp. */
    static final String NEXT = "autoNext";
    /** YouTube phát tiếp khi app khác che màn. */
    static final String KEEP = "keepMusic";
    static final String ROUTE_IN_PANE = "route_in_pane";
    static boolean routeInPane(Context c) { return flag(c, ROUTE_IN_PANE, true); }
    static boolean flag(Context c, String key, boolean or) { return c.getSharedPreferences("evlauncher", Context.MODE_PRIVATE).getBoolean(key, or); }
    static void put(Context c, String key, boolean to) { c.getSharedPreferences("evlauncher", Context.MODE_PRIVATE).edit().putBoolean(key, to).apply(); }

    Store(Context c) {
        p = c.getSharedPreferences("evlauncher", Context.MODE_PRIVATE);
        mode = range(p.getInt("mode", LayoutMath.STACK_RIGHT), 5, LayoutMath.DUAL);
        // Bản 0.6.6 trở về trước có ba màu theo thứ tự than, rừng, sáng.
        int was = p.getInt("theme", 2);
        theme = p.contains("paint") ? range(p.getInt("paint", 0), Theme.ALL.length, Theme.BLACK) : new int[]{Theme.BLACK, 5, 0}[range(was, 3, 0)];
        size = range(p.getInt("size", 1), 3, 1);
        margin = range(p.getInt("margin", 0), 4, 0);
        grip = range(p.getInt("grip", 0), 4, 0);
        railRight = p.getBoolean("railRight", false);
        round = p.getBoolean("round", true);
        date = p.getBoolean("date", true);
        full = p.getBoolean("full", true);
        windows = p.getBoolean("windows", false);
        ratios[LayoutMath.R_DUAL] = 0.4f;
        ratios[LayoutMath.R_SIDE] = 0.66f;
        ratios[LayoutMath.R_STACK] = 0.39f;
        for (int i = 0; i < ratios.length; i++) {
            float v = p.getFloat("ratio" + i, ratios[i]);
            if (v >= LayoutMath.MIN && v <= 1 - LayoutMath.MIN) ratios[i] = v;
        }
        int packed = p.getInt("order", 12);
        int[] o = {packed / 100, packed / 10 % 10, packed % 10};
        boolean[] seen = new boolean[3];
        boolean ok = true;
        for (int v : o) { if (v < 0 || v > 2 || seen[v]) { ok = false; break; } seen[v] = true; }
        if (ok) order = o;
        for (int i = 0; i < 3; i++) {
            youtube[i] = p.getBoolean("youtube" + i, false);
            url[i] = p.getString("url" + i, null);
            app[i] = youtube[i] ? null : p.getString("app" + i, null);
            if (!p.contains("mode") && !p.contains("app" + i) && !youtube[i]) {
                app[i] = i == 0 ? Apps.MAPS : i == 1 ? Dash.CLOCK : Dash.MUSIC;
            }
        }
    }

    void save() {
        SharedPreferences.Editor e = p.edit().putInt("mode", mode).putInt("paint", theme)
                .putInt("size", size).putInt("margin", margin).putInt("grip", grip)
                .putBoolean("railRight", railRight).putBoolean("round", round)
                .putBoolean("date", date).putBoolean("full", full).putBoolean("windows", windows)
                .putInt("order", order[0] * 100 + order[1] * 10 + order[2]);
        for (int i = 0; i < ratios.length; i++) e.putFloat("ratio" + i, ratios[i]);
        for (int i = 0; i < 3; i++) e.putBoolean("youtube" + i, youtube[i]).putString("url" + i, url[i]).putString("app" + i, app[i]);
        e.apply();
    }

    private static int range(int v, int size, int fallback) { return v >= 0 && v < size ? v : fallback; }
}
