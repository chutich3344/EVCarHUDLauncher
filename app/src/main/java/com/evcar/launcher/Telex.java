package com.evcar.launcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** Gõ tiếng Việt kiểu Telex, từng phím một. Java thuần, test không cần Android. */
final class Telex {
    private static final char HAT = '\u0302', BREVE = '\u0306', HORN = '\u031b';
    /** s f r x j theo thứ tự: sắc, huyền, hỏi, ngã, nặng. */
    private static final String KEYS = "sfrxj", TONES = "\u0301\u0300\u0309\u0303\u0323";

    private Telex() { }

    private static String nfd(String s) { return Normalizer.normalize(s, Normalizer.Form.NFD); }
    private static String nfc(String s) { return Normalizer.normalize(s, Normalizer.Form.NFC); }

    /** Bỏ dấu và viết thường, để tìm gợi ý. */
    static String bare(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : nfd(s).toCharArray()) {
            if (c >= '\u0300' && c <= '\u036f') continue;
            b.append(c == 'đ' || c == 'Đ' ? 'd' : Character.toLowerCase(c));
        }
        return b.toString();
    }

    private static boolean vowel(char c) { return "aeiouy".indexOf(Character.toLowerCase(c)) >= 0; }
    private static boolean shape(char c) { return c == HAT || c == BREVE || c == HORN; }
    private static int tone(String d) { for (int i = 0; i < d.length(); i++) if (TONES.indexOf(d.charAt(i)) >= 0) return i; return -1; }
    private static String drop(String d) { int i = tone(d); return i < 0 ? d : d.substring(0, i) + d.substring(i + 1); }

    /** Đặt dấu thanh vào đúng nguyên âm. null khi từ chưa có nguyên âm. */
    private static String put(String d, char mark) {
        List<String> g = new ArrayList<>();
        for (char c : d.toCharArray()) {
            if (TONES.indexOf(c) >= 0) continue;
            if (shape(c) && !g.isEmpty()) g.set(g.size() - 1, g.get(g.size() - 1) + c); else g.add(String.valueOf(c));
        }
        String b = bare(d);
        // "qu" và "gi" đứng trước nguyên âm khác thì là phụ âm.
        int from = b.startsWith("qu") || b.startsWith("gi") && b.length() > 2 && "aeouy".indexOf(b.charAt(2)) >= 0 ? 2 : 0;
        List<Integer> v = new ArrayList<>();
        int marked = -1;
        for (int i = from; i < g.size(); i++) if (vowel(g.get(i).charAt(0))) { v.add(i); if (g.get(i).length() > 1) marked = i; }
        if (v.isEmpty()) return null;
        int at;
        if (marked >= 0) at = marked;
        else if (v.size() == 1) at = v.get(0);
        else if (v.size() == 2) {
            boolean closed = v.get(1) < g.size() - 1;
            String two = (g.get(v.get(0)) + g.get(v.get(1))).toLowerCase();
            at = closed || two.equals("oa") || two.equals("oe") || two.equals("uy") ? v.get(1) : v.get(0);
        } else at = v.get(1);
        String o = g.get(at);
        g.set(at, o.charAt(0) + o.substring(1) + mark);
        StringBuilder out = new StringBuilder();
        for (String x : g) out.append(x);
        return nfc(out.toString());
    }

    /** Từ đang gõ sau khi bấm thêm một phím. Bấm lặp lại phím dấu thì bỏ dấu và ra chữ thường. */
    static String type(String word, char key) {
        char low = Character.toLowerCase(key);
        String d = nfd(word);
        int t = tone(d);
        char now = t < 0 ? 0 : d.charAt(t);
        int k = KEYS.indexOf(low);
        if (k >= 0) {
            if (now == TONES.charAt(k)) return nfc(drop(d)) + key;
            String r = put(d, TONES.charAt(k));
            return r != null ? r : word + key;
        }
        if (low == 'z' && now != 0) return nfc(drop(d));
        d = drop(d);
        if (low == 'd' && (d.startsWith("d") || d.startsWith("D"))) return (word.charAt(0) == 'D' ? "Đ" : "đ") + word.substring(1);
        String x = null;
        if (low == 'a' || low == 'e' || low == 'o') x = mark(d, String.valueOf(low), HAT);
        else if (low == 'w') {
            int i = d.toLowerCase().indexOf("uo");
            if (i >= 0 && (i + 2 >= d.length() || !shape(d.charAt(i + 2)))) x = d.substring(0, i + 1) + HORN + d.charAt(i + 1) + HORN + d.substring(i + 2);
            if (x == null) x = mark(d, "ou", HORN);
            if (x == null) x = mark(d, "a", BREVE);
        }
        if (x == null) x = d + key;
        String r = now == 0 ? nfc(x) : put(x, now);
        return r != null ? r : word + key;
    }

    /** Thêm mũ, móc hoặc trăng vào nguyên âm cuối thuộc nhóm này nếu nó chưa có. */
    private static String mark(String d, String group, char mark) {
        for (int i = d.length() - 1; i >= 0; i--) {
            char c = Character.toLowerCase(d.charAt(i));
            if (shape(c)) { i--; if (i >= 0 && group.indexOf(Character.toLowerCase(d.charAt(i))) >= 0) return null; if (mark == HAT) return null; continue; }
            if (group.indexOf(c) >= 0) return d.substring(0, i + 1) + mark + d.substring(i + 1);
            if (mark == HAT && vowel(c)) return null;
        }
        return null;
    }
}
