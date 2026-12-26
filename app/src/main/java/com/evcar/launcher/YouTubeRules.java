package com.evcar.launcher;

import java.net.URI;
import java.util.Locale;

/** Khung YouTube chỉ đi tới trang của YouTube và trang đồng ý cookie của Google. */
final class YouTubeRules {
    static final String HOME = "https://m.youtube.com/";

    static boolean allowed(String url) {
        String h = host(url);
        return h != null && (isYouTube(h) || h.equals("consent.google.com") || h.equals("accounts.google.com"));
    }

    static String search(String words) {
        try {
            return "https://m.youtube.com/results?search_query=" + java.net.URLEncoder.encode(words.trim(), "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return HOME;
        }
    }

    /** Địa chỉ đáng nhớ để mở lại lần sau. */
    static boolean remember(String url) {
        String h = host(url);
        return h != null && isYouTube(h) && !h.startsWith("consent.");
    }

    private static boolean isYouTube(String h) {
        return h.equals("youtube.com") || h.endsWith(".youtube.com") || h.equals("youtu.be");
    }

    private static String host(String url) {
        if (url == null) return null;
        try {
            // Bỏ phần truy vấn vì YouTube có thể đặt ký tự mà URI không nhận.
            int cut = url.length();
            for (char c : new char[]{'?', '#'}) { int i = url.indexOf(c); if (i >= 0) cut = Math.min(cut, i); }
            URI u = new URI(url.substring(0, cut));
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null
                    ? u.getHost().toLowerCase(Locale.ROOT) : null;
        } catch (Exception e) {
            return null;
        }
    }
}
