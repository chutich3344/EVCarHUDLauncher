package com.evcar.launcher;

final class Theme {
    final int bg, pane, ink, quiet, accent, onAccent;
    final boolean light;

    private Theme(int bg, int pane, int ink, int quiet, int accent, int onAccent, boolean light) {
        this.bg = bg; this.pane = pane; this.ink = ink; this.quiet = quiet;
        this.accent = accent; this.onAccent = onAccent; this.light = light;
    }

    /** Theo sáu màu sơn quen thuộc của xe VinFast: trắng, đen, vàng nhạt, đỏ mận, xanh dương nhạt, xanh lá. */
    static final Theme[] ALL = {
            new Theme(0xFFF1F3F2, 0xFFFFFFFF, 0xFF15191B, 0xFF59636A, 0xFF1A6AA8, 0xFFFFFFFF, true),
            new Theme(0xFF101214, 0xFF202326, 0xFFF4F6F6, 0xFFA8B0B4, 0xFF3DBE8B, 0xFF08130E, false),
            new Theme(0xFFF2DF93, 0xFFFFFBEB, 0xFF241D07, 0xFF66592A, 0xFF7A4E00, 0xFFFFFFFF, true),
            new Theme(0xFF6A1629, 0xFF3B0D18, 0xFFFFF4F2, 0xFFE2B5BB, 0xFFF5C76B, 0xFF2A0A05, false),
            new Theme(0xFFA9D2E8, 0xFFF4FAFE, 0xFF0B2331, 0xFF38535F, 0xFF0B5480, 0xFFFFFFFF, true),
            new Theme(0xFF1E4B39, 0xFF13322A, 0xFFEFF6F1, 0xFFABC7BA, 0xFFF0C860, 0xFF1B1605, false)
    };
    static final int BLACK = 1;
}
