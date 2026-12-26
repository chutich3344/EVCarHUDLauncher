package com.evcar.launcher;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Gợi ý cho ô tìm: câu đã tìm gần đây, câu hay tìm, và từ kế tiếp. Gõ không dấu cũng ra. Java thuần. */
final class Hints {
    static final String[] COMMON = {
            "nhạc trẻ mới nhất", "nhạc trẻ remix", "nhạc vàng", "nhạc vàng bolero", "nhạc không lời thư giãn",
            "nhạc lái xe đường dài", "nhạc chill nhẹ nhàng", "nhạc acoustic", "nhạc US-UK", "nhạc Trịnh Công Sơn",
            "nhạc thiếu nhi", "nhạc Giáng sinh", "nhạc Tết", "nhạc phim Hàn Quốc", "nhạc dance không quảng cáo",
            "nhạc cách mạng", "nhạc EDM", "rap Việt", "karaoke tone nam", "karaoke tone nữ",
            "cải lương", "ca nhạc hải ngoại", "liên khúc nhạc sống", "Sơn Tùng M-TP", "Đen Vâu",
            "Mỹ Tâm", "Hà Anh Tuấn", "tin tức hôm nay", "thời sự 19h", "bóng đá hôm nay",
            "dự báo thời tiết", "podcast buổi sáng", "podcast kinh doanh", "truyện ma đêm khuya", "sách nói",
            "hài Tết", "phim tài liệu", "review xe VinFast VF7", "trạm sạc VinFast", "kinh nghiệm lái xe đường dài",
            "đường đi Đà Lạt", "du lịch Vũng Tàu", "món ngon Sài Gòn", "học tiếng Anh giao tiếp", "kể chuyện cho bé",
            "tiếng mưa rơi ngủ ngon"
    };
    static final String[] PLACES = {"trạm sạc VinFast", "bãi đỗ xe", "quán cà phê", "nhà hàng", "siêu thị", "bệnh viện", "nhà thuốc", "khách sạn", "ngân hàng", "trung tâm thương mại", "sân bay", "rửa xe"};

    private Hints() { }

    private static int score(String phrase, String q) {
        if (q.isEmpty()) return 0;
        String b = Telex.bare(phrase);
        return b.startsWith(q) ? 2 : b.contains(" " + q) ? 1 : 0;
    }

    /** raw là các phím đã bấm, vì "tre" gõ thành "tr" + "e" vẫn phải khớp khi Telex đã đổi chữ. */
    static List<String> phrases(String text, String raw, List<String> past, String[] common, int most) {
        String q = Telex.bare(text.trim()), r = raw.trim().toLowerCase();
        Set<String> pool = new LinkedHashSet<>(past);
        for (String p : common) pool.add(p);
        List<String> out = new ArrayList<>();
        if (q.isEmpty()) out.addAll(pool);
        else for (int s = 2; s > 0; s--) for (String p : pool) if (Math.max(score(p, q), score(p, r)) == s) out.add(p);
        return out.size() > most ? new ArrayList<>(out.subList(0, most)) : out;
    }

    /** Từ hoàn chỉnh cho chữ đang gõ dở; vừa bấm dấu cách thì là từ hay đi tiếp theo. */
    static List<String> words(String text, String raw, String[] common, int most) {
        String w = Telex.bare(last(text)), r = last(raw.toLowerCase()), q = Telex.bare(text.trim());
        Set<String> out = new LinkedHashSet<>();
        if (!w.isEmpty()) {
            for (String c : common) for (String x : c.split(" ")) { String b = Telex.bare(x); if (b.startsWith(w) || !r.isEmpty() && b.startsWith(r)) out.add(x); }
        } else if (!q.isEmpty())
            for (String p : common) if (Telex.bare(p).startsWith(q + " ")) out.add(p.split(" ")[Math.min(q.split(" +").length, p.split(" ").length - 1)]);
        List<String> l = new ArrayList<>(out);
        return l.size() > most ? new ArrayList<>(l.subList(0, most)) : l;
    }

    static String last(String t) { return t.substring(t.lastIndexOf(' ') + 1); }
}
