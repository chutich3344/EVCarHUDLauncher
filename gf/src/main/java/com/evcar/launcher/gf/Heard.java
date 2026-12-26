package com.evcar.launcher.gf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Chữ nghe được gần đây và giới hạn đang có, nằm trong bộ nhớ, tắt app là hết. */
final class Heard {
    static final String GOFA = "com.gofa.mobile";
    private static final int MOST = 40;
    private static final Map<String, Integer> seen = new LinkedHashMap<>();
    static volatile int note, screen;
    static volatile Notes notes;
    static volatile Eyes eyes;

    private Heard() { }

    static synchronized void add(String where, String text) {
        String s = text.trim().replaceAll("\\s+", " ");
        if (s.isEmpty()) return;
        if (s.length() > 120) s = s.substring(0, 120) + "…";
        // Số đổi liên tục (tốc độ, khoảng cách) không được đẩy hết chữ khác ra ngoài.
        String line = where + ": " + s, shape = line.replaceAll("\\d+", "0");
        for (String k : new ArrayList<>(seen.keySet())) if (k.replaceAll("\\d+", "0").equals(shape)) seen.remove(k);
        seen.put(line, 1);
        while (seen.size() > MOST) seen.remove(seen.keySet().iterator().next());
    }

    /** Mới nhất trước. */
    static synchronized ArrayList<String> lines() {
        List<String> l = new ArrayList<>(seen.keySet());
        java.util.Collections.reverse(l);
        return new ArrayList<>(l);
    }

    static int limit() { return screen > 0 ? screen : note; }
}
