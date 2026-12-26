package com.evcar.launcher.gf;

public final class ReadCheck {
    public static void main(String[] a) {
        Object[] t = {null, "Giới hạn 60 km/h", 60, null, "Tốc độ tối đa: 80", 80, null, "Giới hạn tốc độ sau 200 m", 0, null, "Tối đa 50 m", 0, null, "60", 0, "tv_speed_limit", "60", 60, "tv_speed", "60", 0,
                null, "Còn 300 m tới biển giới hạn 60", 0, null, "Giới hạn 60, tối đa 80", 0, null, "Tốc độ tối đa hôm nay 90", 0, null, "Giới hạn 65", 0, null, "Giới hạn 600", 0, null, "Hết giới hạn 60", 0, null, "Bạn vượt giới hạn 60", 0, "limit_speed", "250", 0, null, null, 0, null, "speed limit 40", 40};
        for (int i = 0; i < t.length; i += 3) { int v = Read.limit((String) t[i], (String) t[i + 1]); if (v != (Integer) t[i + 2]) throw new AssertionError(t[i + 1] + " -> " + v); }
        for (int i = 0; i < 500; i++) Heard.add("Màn", "tốc độ " + i);
        Heard.add("Màn", "GOFA");
        if (Heard.lines().size() != 2 || !Heard.lines().get(1).endsWith("499")) throw new AssertionError(Heard.lines());
        System.out.println("GOFA OK");
    }
}
