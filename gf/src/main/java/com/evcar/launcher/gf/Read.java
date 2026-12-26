package com.evcar.launcher.gf;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tìm giới hạn tốc độ trong chữ của GOFA. Chỉ nhận câu ghi rõ, vì đoán sai còn tệ hơn không có. Java thuần. */
final class Read {
    private static final Pattern SAYS = Pattern.compile("(?:giới hạn|tốc độ tối đa|tối đa|tốc độ cho phép|speed limit)([^\\d\\n]{0,24})(\\d{2,3})(?!\\d)(\\s*(?:km|m\\b|mét|%|phút|giây)?)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern NOT = Pattern.compile("sau|còn|cách|hết|hôm nay|chuyến|đã đạt|trung bình|vượt|phạt", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern ID = Pattern.compile("(?:speed_?limit|limit_?speed|max_?speed)", Pattern.CASE_INSENSITIVE);

    private Read() { }

    /** 0 khi không chắc. */
    static int limit(String id, String text) {
        if (text == null) return 0;
        String s = java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFC);
        if (id != null && ID.matcher(id).find() && s.matches("\\d{2,3}(\\s*km/h)?")) return fit(Integer.parseInt(s.replaceAll("\\D", "")));
        if (NOT.matcher(s).find()) return 0;
        int got = 0;
        Matcher m = SAYS.matcher(s);
        while (m.find()) {
            String unit = m.group(3).trim();
            if (!unit.isEmpty() && !unit.equalsIgnoreCase("km")) continue;
            int v = fit(Integer.parseInt(m.group(2)));
            // Hai số khác nhau trong một câu thì không biết số nào đúng.
            if (v == 0 || got != 0 && got != v) return 0;
            got = v;
        }
        return got;
    }

    private static int fit(int v) { return v >= 20 && v <= 120 && v % 10 == 0 ? v : 0; }
}
