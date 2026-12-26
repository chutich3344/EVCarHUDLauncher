package com.evcar.launcher;

/** Quy vùng màn hình box cấp về cỡ dễ bấm trên xe. Không phụ thuộc Android. */
final class ScreenFit {
    /** Cỡ thiết kế: màn lớn hơn mức này (tính theo dp) thì phóng chữ và nút lên. */
    static final float BASE_W = 860, BASE_H = 540;
    private static final float[] SIZE = {0.85f, 1f, 1.2f};

    static int dpi(int systemDpi, int widthDp, int heightDp, int size) {
        float auto = Math.max(1f, Math.min(2.2f, Math.min(widthDp / BASE_W, heightDp / BASE_H)));
        return Math.round(systemDpi * auto * SIZE[size]);
    }
}
