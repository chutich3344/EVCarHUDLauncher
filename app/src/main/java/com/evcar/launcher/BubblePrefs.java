package com.evcar.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.LinkedHashMap;
import java.util.Map;

/** Lựa chọn về bong bóng. Đọc thẳng từ bộ nhớ mỗi lần, vì màn chính và lớp nổi trên app khác cùng dùng. */
final class BubblePrefs {
    static final String PANES = "panes", OVER = "over", SPEED = "speed", WAZE = "wz", AIR = "air", NAV = "nav", ETA = "eta", LANE = "lane", AUTO = "auto", WAKE = "wake", GF = "gf", XADAS = "xadas";
    /** Mỗi loại chỉ dùng một nguồn: biển báo từ Waze Mod hoặc GOFA, khoảng cách từ LANE hoặc xADAS. */
    static final String SIGNS = "from_signs", GUARD = "from_guard";
    /** Cỡ bong bóng theo phần trăm. */
    static final String SIZE_SPEED = "size_speed", SIZE_REST = "size_rest";
    static final int SMALLEST = 50, LARGEST = 140, DEFAULT_SIZE = 50;
    private final SharedPreferences p;

    BubblePrefs(Context c) { p = c.getSharedPreferences("bubbles", Context.MODE_PRIVATE); }

    boolean on(String key) { return p.getBoolean(key, true); }
    void set(String key, boolean v) { p.edit().putBoolean(key, v).apply(); }

    /** Nguồn này đang được dùng không: WAZE, GF, LANE hoặc XADAS. */
    boolean using(String src) { return src.equals(p.getString(kind(src), kind(src).equals(SIGNS) ? WAZE : LANE)); }

    /** Bật nguồn này thì nguồn kia cùng loại tự tắt. */
    void use(String src, boolean yes) { if (yes || using(src)) p.edit().putString(kind(src), yes ? src : "").apply(); }

    static String kind(String src) { return WAZE.equals(src) || GF.equals(src) ? SIGNS : GUARD; }
    static String other(String src) { return WAZE.equals(src) ? GF : GF.equals(src) ? WAZE : LANE.equals(src) ? XADAS : LANE; }

    /** Mục này đang bật và nguồn của nó đang được dùng. */
    boolean shows(String key) { return on(key) && using(NAV.equals(key) || ETA.equals(key) || WAKE.equals(key) ? WAZE : key); }

    /** Mỗi lúc chỉ một app dẫn đường: false là Waze, true là Google Maps. */
    boolean mapsLead() { return p.getBoolean("maps_lead", false); }
    void mapsLead(boolean on) { p.edit().putBoolean("maps_lead", on).apply(); }

    /** Google Maps dẫn ở phía sau, EVLauncher tự hiện lại. Mặc định tắt vì khi đó không thấy từng khúc rẽ. */
    boolean mapsBack() { return p.getBoolean("maps_back", false); }
    void mapsBack(boolean on) { p.edit().putBoolean("maps_back", on).apply(); }

    int size(String key) { return Math.max(SMALLEST, Math.min(LARGEST, p.getInt(key, DEFAULT_SIZE))); }
    void size(String key, int v) { p.edit().putInt(key, v).apply(); }

    void resetSizes() {
        p.edit().remove(SIZE_SPEED).remove(SIZE_REST).apply();
    }

    /** Tỉ lệ phóng của một bong bóng. Màn thấp thì bong bóng tốc độ không vượt quá nửa màn. */
    float zoom(String id, int stageHigh, float density) {
        if (BubbleView.HOME.equals(id)) return 1;
        if (!BubbleView.SPEED.equals(id)) return size(SIZE_REST) / 100f;
        float z = size(SIZE_SPEED) / 100f;
        return stageHigh <= 0 ? z : Math.min(z, stageHigh / 2f / (SpeedDial.HIGH * density));
    }

    String wazeHost() { return p.getString("waze_host", ""); }
    void wazeHost(String v) { p.edit().putString("waze_host", v).apply(); }

    boolean asked(String key) { return p.getBoolean("told_" + key, false); }

    /** Trả về true đúng một lần cho mỗi việc cần nhắc. */
    boolean first(String key) {
        if (p.getBoolean("told_" + key, false)) return false;
        p.edit().putBoolean("told_" + key, true).apply();
        return true;
    }

    /**
     * Vị trí theo thứ tự kéo, cái kéo sau cùng nằm cuối. Năm số, xem SlotMath.Item.at. Bản cũ ghi hai hoặc bốn số.
     */
    Map<String, float[]> places(String stage) {
        Map<String, float[]> m = new LinkedHashMap<>();
        for (String one : p.getString("at_" + stage, "").split(";")) {
            String[] q = one.split(",");
            if (q.length != 3 && q.length != 5 && q.length != 6) continue;
            try {
                float[] at = new float[q.length - 1];
                for (int i = 0; i < at.length; i++) at[i] = Float.parseFloat(q[i + 1]);
                m.put(q[0], at);
            } catch (NumberFormatException e) { /* Bỏ qua chỗ hỏng. */ }
        }
        return m;
    }

    void move(String stage, String id, float... at) {
        Map<String, float[]> m = places(stage);
        m.remove(id);
        m.put(id, at);
        write(stage, m);
    }

    /** Đổi cách ghi mà không đổi thứ tự. */
    void write(String stage, Map<String, float[]> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, float[]> e : m.entrySet()) {
            b.append(e.getKey());
            for (float v : e.getValue()) b.append(',').append(v);
            b.append(';');
        }
        p.edit().putString("at_" + stage, b.toString()).apply();
    }

    void resetPlaces() { p.edit().remove("at_in").remove("at_over").apply(); }
}
