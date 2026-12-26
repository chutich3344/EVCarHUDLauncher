package com.evcar.launcher;

import java.util.*;

/** java -cp ... com.evcar.launcher.TelexCheck */
public final class TelexCheck {
    static String go(String keys) {
        StringBuilder all = new StringBuilder(), word = new StringBuilder();
        for (char c : (keys + " ").toCharArray()) {
            if (c == ' ') { all.append(word).append(' '); word.setLength(0); continue; }
            String w = Telex.type(word.toString(), c);
            word.setLength(0); word.append(w);
        }
        return all.toString().trim();
    }
    public static void main(String[] a) {
        String[] t = {"nhacj trer", "nhạc trẻ", "ddaf nawngx", "đà nẵng", "tieengs vieetj", "tiếng việt", "hoaf", "hoà", "toans", "toán", "dduwowngf", "đường", "quas", "quá", "giaf", "già",
                "cuar", "của", "muwa", "mưa", "nguwowif", "người", "thuowngr", "thưởng", "khuya", "khuya", "test", "tét", "tesst", "test", "yeeu", "yêu", "nuwowcs", "nước", "truyeenj", "truyện",
                "bolero", "bolẻo", "cungx", "cũng", "nhieeuf", "nhiều", "Ddaf Laj", "Đà Lạ", "DDen Vaau", "Đen Vâu", "xinfz", "xin", "caaus", "cấu", "caausz", "câu", "gif", "gì", "thuyr", "thuỷ", "xoef", "xoè", "awn", "ăn", "uoongs", "uống", "khoong", "không", "s", "s", "bcs", "bcs"};
        for (int i = 0; i < t.length; i += 2) if (!go(t[i]).equals(t[i + 1])) throw new AssertionError(t[i] + " -> " + go(t[i]) + ", cần " + t[i + 1]);
        List<String> none = new ArrayList<>();
        check(Hints.phrases("nhac tr", "nhac tr", none, Hints.COMMON, 6).get(0).equals("nhạc trẻ mới nhất"));
        check(Hints.phrases("nhạc trẻ", "nhacj trer", none, Hints.COMMON, 6).get(0).equals("nhạc trẻ mới nhất"));
        check(Hints.phrases("", "", Arrays.asList("bài cũ"), Hints.COMMON, 6).get(0).equals("bài cũ"));
        check(Hints.phrases("vf7", "vf7", none, Hints.COMMON, 6).get(0).contains("VF7"));
        check(Hints.phrases("zzzz", "zzzz", none, Hints.COMMON, 6).isEmpty());
        check(Hints.words("nhạc v", "nhacj v", Hints.COMMON, 5).contains("vàng"));
        check(Hints.words("nhạc ", "nhacj ", Hints.COMMON, 5).contains("trẻ"));
        check(Hints.words("nhạc lái xe ", "nhac lai xe ", Hints.COMMON, 5).get(0).equals("đường"));
        // Mọi chuỗi phím đều phải ra một thứ gì đó, không văng.
        Random r = new Random(3);
        for (int k = 0; k < 200000; k++) { String w = ""; for (int i = 0; i < 9; i++) { w = Telex.type(w, "aeiouywsfrxjzdnghcbtDA".charAt(r.nextInt(22))); check(w != null); } }
        System.out.println("Telex OK");
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
