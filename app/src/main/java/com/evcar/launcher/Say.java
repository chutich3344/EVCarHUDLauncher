package com.evcar.launcher;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Hiểu câu vừa nói hoặc gõ: tìm bài hát, tìm một nơi, hay dẫn đường. Java thuần. */
final class Say {
    enum What { SONG, PLACE, ROUTE, WAZE, GMAPS }

    final What what;
    /** Phần còn lại sau khi bỏ câu lệnh: tên bài hoặc nơi muốn đến. */
    final String words;

    private Say(What what, String words) { this.what = what; this.words = words; }

    private static final int F = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern
            WAZE = Pattern.compile("\\s*(?:(?:bằng|trên|dùng|bang|tren|dung)\\s+)?(?:waze|way\\s?ze|quay\\s?ze)(?:\\s+mod)?(?=\\s|$)", F),
            GMAPS = Pattern.compile("\\s*(?:(?:bằng|trên|dùng|bang|tren|dung)\\s+)(?:google\\s*maps?|gg\\s*maps?|g\\s*maps?|gu\\s?gồ\\s*(?:maps?|mép|máp)|bản đồ google|maps?)(?=\\s|$)", F),
            // Chỉ những cụm không lẫn với tên bài hát. "Đi về nhà", "Đường đến ngày vinh quang" vẫn là bài hát.
            GO = Pattern.compile("^(?:hãy\\s+|hay\\s+)?(?:dẫn|dan|chỉ|chi|tìm|tim)\\s+(?:đường|duong)(?=\\s|$)", F),
            FILL = Pattern.compile("^(?:cho\\s+(?:tôi|toi|mình|minh|anh|em)\\s+)?(?:(?:đi|di)\\s+)?(?:(?:đến|den|tới|toi|về|ve|ra|qua|sang|lên|len|xuống|xuong|vào|vao)\\s+)?", F),
            // Khi đang ở ô bản đồ thì nói trống cũng hiểu, nhưng phải có dấu: "đền Hùng" không phải "đến Hùng".
            HEAD = Pattern.compile("^(?:đi\\s+)?(?:đến|tới|về)\\s+|^đi\\s+(?:ra|qua|sang|lên|xuống|vào)\\s+", F),
            SONG = Pattern.compile("^(?:(?:mở|nghe|phát|bật|tìm|cho nghe)\\s+)?(?:bài|nhạc|ca khúc|bài hát|video|youtube|karaoke)(?=\\s|$)|^(?:nghe|phát)\\s", F),
            HOME = Pattern.compile("^(?:nhà|nha)(?:\\s+(?:tôi|mình|anh|em|toi|minh))?$", F),
            WORK = Pattern.compile("^(?:công ty|cơ quan|chỗ làm|cong ty|co quan|cho lam)$", F);

    /** maps: đang ở ô bản đồ. */
    static Say hear(String text, boolean maps) {
        String s = text.trim().replaceAll("\\s+", " ").replaceAll("[.?!]+$", "");
        Matcher z = WAZE.matcher(s);
        boolean waze = z.find();
        Matcher y = GMAPS.matcher(s);
        boolean gmaps = !waze && y.find();
        if (gmaps) z = y;
        String rest = waze || gmaps ? (s.substring(0, z.start()) + " " + s.substring(z.end())).trim().replaceAll("\\s+", " ") : s;
        Matcher g = GO.matcher(rest);
        if (g.find()) {
            String to = FILL.matcher(rest.substring(g.end()).trim()).replaceFirst("").trim();
            if (!to.isEmpty()) return new Say(gmaps ? What.GMAPS : waze || favorite(to) != null ? What.WAZE : What.ROUTE, to);
        } else if (maps && !SONG.matcher(rest).find()) {
            Matcher h = HEAD.matcher(rest);
            boolean go = h.find();
            String to = go ? rest.substring(h.end()).trim() : rest;
            if (!to.isEmpty()) return new Say(gmaps ? What.GMAPS : waze || go && favorite(to) != null ? What.WAZE : go ? What.ROUTE : What.PLACE, to);
        }
        return new Say(What.SONG, s);
    }

    /** Nơi Waze đã lưu sẵn, null nếu không phải. */
    static String favorite(String to) { return HOME.matcher(to).matches() ? "home" : WORK.matcher(to).matches() ? "work" : null; }

    private static final Pattern DIR = Pattern.compile("!1d(-?\\d{1,3}(?:\\.\\d+)?)!2d(-?\\d{1,2}(?:\\.\\d+)?)(?![\\d.])"),
            SPOT = Pattern.compile("!3d(-?\\d{1,2}(?:\\.\\d+)?)!4d(-?\\d{1,3}(?:\\.\\d+)?)(?![\\d.])");

    /** Toạ độ điểm đến có trong địa chỉ trang Google Maps, dạng "vĩ độ,kinh độ". null nếu không có. */
    static String spot(String url) {
        if (url == null) return null;
        boolean dir = url.contains("/dir/");
        if (!dir && !url.contains("/place/")) return null;
        Matcher m = (dir ? DIR : SPOT).matcher(url);
        String at = null;
        while (m.find()) at = dir ? m.group(2) + "," + m.group(1) : m.group(1) + "," + m.group(2);
        if (at == null) return null;
        String[] p = at.split(",");
        return Math.abs(Double.parseDouble(p[0])) <= 90 && Math.abs(Double.parseDouble(p[1])) <= 180 ? at : null;
    }

    static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20"); }
        catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    static String maps(String words, boolean route) {
        return route ? "https://www.google.com/maps/dir/?api=1&hl=vi&travelmode=driving&destination=" + enc(words)
                : "https://www.google.com/maps/search/?api=1&hl=vi&query=" + enc(words);
    }

    /** Nơi đến ghi trong địa chỉ trang chỉ đường, null nếu trang không phải chỉ đường. */
    static String to(String url) {
        if (url == null) return null;
        Matcher m = Pattern.compile("[?&;](?:destination|daddr)=([^&#;]+)").matcher(url);
        String raw = null;
        if (m.find()) raw = m.group(1);
        else {
            int i = url.indexOf("/maps/dir/"), at = url.indexOf("/maps/place/");
            if (i < 0 && at < 0) return null;
            if (i < 0) raw = url.substring(at + 12).split("[/?#]")[0];
            else {
            String[] p = url.substring(i + 10).split("[?#]")[0].split("/");
            for (int k = 1; k < p.length && !p[k].startsWith("@") && !p[k].startsWith("data=") && !p[k].startsWith("am="); k++) if (!p[k].isEmpty()) raw = p[k];
            }
        }
        if (raw == null || raw.isEmpty()) return null;
        try { return java.net.URLDecoder.decode(raw, "UTF-8"); }
        catch (Exception e) { return null; }
    }

    /** Lệnh cho app Google Maps dẫn đường ngay. */
    static String gmaps(String words, String at) { return "google.navigation:q=" + enc(at != null ? at : words) + "&mode=d"; }

    static String waze(String words, String at) {
        String f = favorite(words);
        return "https://waze.com/ul?" + (f != null ? "favorite=" + f : at != null ? "ll=" + enc(at) : "q=" + enc(words)) + "&navigate=yes";
    }
}
