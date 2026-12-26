package com.evcar.launcher;

public final class SayCheck {
    static int n;
    static void is(String text, boolean maps, Say.What w, String words) {
        n++;
        Say s = Say.hear(text, maps);
        if (s.what != w || !s.words.equals(words)) throw new AssertionError(text + " " + maps + " ra " + s.what + " [" + s.words + "]");
    }
    static void eq(Object a, Object b) { n++; if (!String.valueOf(a).equals(String.valueOf(b))) throw new AssertionError(a + " khác " + b); }
    public static void main(String[] x) {
        for (boolean m : new boolean[]{false, true}) {
            is("Dẫn đường đến chợ Bến Thành", m, Say.What.ROUTE, "chợ Bến Thành");
            is("chỉ đường cho tôi đi tới sân bay Tân Sơn Nhất.", m, Say.What.ROUTE, "sân bay Tân Sơn Nhất");
            is("tìm đường ra Vũng Tàu", m, Say.What.ROUTE, "Vũng Tàu");
            is("dan duong den cho ben thanh", m, Say.What.ROUTE, "cho ben thanh");
            is("dẫn đường Đền Hùng", m, Say.What.ROUTE, "Đền Hùng");
            is("dẫn đường bằng Waze đến Landmark 81", m, Say.What.WAZE, "Landmark 81");
            is("dẫn đường đến Landmark 81 bằng Waze", m, Say.What.WAZE, "Landmark 81");
            is("dẫn đường về nhà", m, Say.What.WAZE, "nhà");
            is("nghe bài Đi về nhà", m, Say.What.SONG, "nghe bài Đi về nhà");
            is("mở nhạc bolero", m, Say.What.SONG, "mở nhạc bolero");
            is("dẫn đường", false, Say.What.SONG, "dẫn đường");
        }
        for (String by : new String[]{"bằng ggmap", "bằng google maps", "trên gg map", "bằng Google Map"}) is("dẫn đường đến chợ Bến Thành " + by, false, Say.What.GMAPS, "chợ Bến Thành");
        is("dẫn đường đến chợ Bến Thành bằng Waze", false, Say.What.WAZE, "chợ Bến Thành");
        eq(Say.to("https://www.google.com/maps/dir/?api=1&destination=ch%E1%BB%A3%20B"), "chợ B");
        eq(Say.to("https://www.google.com/maps/dir//Ch%E1%BB%A3+B/@10.7,106.6,17z/data=!4m9"), "Chợ B");
        eq(Say.to("https://www.google.com/maps/search/abc"), null);
        eq(Say.to("https://www.google.com/maps/place/66+Tr%E1%BA%A7n+Minh+Quy%E1%BB%81n/@10.7,106.6,17z/data=!3m1"), "66 Trần Minh Quyền");
        eq(Say.gmaps("X", "10.5,106.5"), "google.navigation:q=10.5%2C106.5&mode=d");
        is("Đi về nhà", false, Say.What.SONG, "Đi về nhà");
        is("Đường đến ngày vinh quang", false, Say.What.SONG, "Đường đến ngày vinh quang");
        is("chợ Bến Thành", true, Say.What.PLACE, "chợ Bến Thành");
        is("đến chợ Bến Thành", true, Say.What.ROUTE, "chợ Bến Thành");
        is("đền Hùng", true, Say.What.PLACE, "đền Hùng");
        is("den hung", true, Say.What.PLACE, "den hung");
        is("về nhà", true, Say.What.WAZE, "nhà");
        is("nhà hàng", true, Say.What.PLACE, "nhà hàng");
        is("Nhạc viện", false, Say.What.SONG, "Nhạc viện");
        eq(Say.spot("https://www.google.com/maps/dir//Ch%E1%BB%A3/@10.7,106.6,17z/data=!4m9!4m8!1m0!1m5!1m1!1s0x31:0x9!2m2!1d106.6983!2d10.7725!3e0"), "10.7725,106.6983");
        eq(Say.spot("https://www.google.com/maps/dir/a/b/data=!2m2!1d105.8!2d21.02!1m5!2m2!1d106.7!2d10.77"), "10.77,106.7");
        eq(Say.spot("https://www.google.com/maps/place/X/@10,106/data=!3m1!4b1!4m6!3d10.7725!4d106.6983"), "10.7725,106.6983");
        eq(Say.spot("https://www.google.com/maps/@10,106,15z"), null);
        eq(Say.spot("https://www.google.com/maps/dir/data=!1d106.7!2d9999"), null);
        eq(Say.maps("chợ & cà", true), "https://www.google.com/maps/dir/?api=1&hl=vi&travelmode=driving&destination=ch%E1%BB%A3%20%26%20c%C3%A0");
        eq(Say.waze("nhà", null), "https://waze.com/ul?favorite=home&navigate=yes");
        eq(Say.waze("X", "10.5,106.5"), "https://waze.com/ul?ll=10.5%2C106.5&navigate=yes");
        System.out.println("Say OK " + n);
    }
}
