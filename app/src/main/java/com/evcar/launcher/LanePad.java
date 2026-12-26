package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Chỗ nhập mã ghép ngay trong ô LANE: 6 ô số và bàn phím, tự co theo cỡ ô. */
@SuppressLint("ViewConstructor")
final class LanePad extends LinearLayout {
    interface Host { void onCode(String code); void onKeep(); }

    private static final int LONG = 6, RED = 0xFFFF8A80, SOFT = 0xFFC3CBD0;
    private final Ui u;
    private final Host host;
    private final TextView title, how, keep;
    private final TextView[] cells = new TextView[LONG];
    private final LinearLayout keys;
    private final StringBuilder code = new StringBuilder();
    private boolean wrong;
    private int cols, high;

    LanePad(Context c, Host host) {
        super(c);
        this.host = host;
        u = new Ui(c, Theme.ALL[1]);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        title = u.text(c.getString(R.string.lane_enter), 20, 0xFFFFFFFF);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        addView(title);
        how = u.text("", 15, SOFT);
        how.setGravity(Gravity.CENTER);
        how.setPadding(0, u.dp(4), 0, u.dp(10));
        addView(how);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        for (int i = 0; i < LONG; i++) {
            cells[i] = u.text("", 24, 0xFFFFFFFF);
            cells[i].setGravity(Gravity.CENTER);
            cells[i].setIncludeFontPadding(false);
            cells[i].setTypeface(Typeface.DEFAULT_BOLD);
            LayoutParams lp = new LayoutParams(0, u.dp(50), 1);
            lp.setMargins(u.dp(3), 0, u.dp(3), 0);
            row.addView(cells[i], lp);
        }
        addView(row, new LayoutParams(-1, -2));
        addView(keys = new LinearLayout(c), new LayoutParams(-1, -2));
        keys.setOrientation(VERTICAL);
        keys.setPadding(0, u.dp(8), 0, 0);
        keep = u.text(c.getString(R.string.lane_keep), 16, u.t.accent);
        keep.setGravity(Gravity.CENTER);
        Ui.click(keep, new Runnable() { @Override public void run() { code.setLength(0); LanePad.this.host.onKeep(); } });
        addView(keep, new LayoutParams(-1, u.dp(44)));
        show(false, false);
        fit(u.dp(360), u.dp(560));
    }

    /** wrong: LANE vừa từ chối mã đã lưu. keeps: đang đổi mã, còn mã cũ để quay lại. */
    void show(boolean wrong, boolean keeps) {
        this.wrong = wrong;
        keep.setVisibility(keeps ? VISIBLE : GONE);
        draw();
    }

    private void draw() {
        boolean bad = wrong && code.length() == 0;
        String say = getContext().getString(bad ? R.string.lane_wrong_how : R.string.lane_how);
        if (!say.contentEquals(how.getText())) how.setText(say);
        how.setTextColor(bad ? RED : SOFT);
        for (int i = 0; i < LONG; i++) {
            cells[i].setText(i < code.length() ? code.substring(i, i + 1) : "");
            GradientDrawable g = u.shape(0xFF262D30, 10);
            g.setStroke(u.dp(2), bad ? RED : i == code.length() ? u.t.accent : 0xFF4A5357);
            cells[i].setBackground(g);
        }
    }

    /** Ô cao thì bàn phím ba cột như điện thoại, ô thấp thì sáu cột cho vừa. */
    void fit(int w, int h) {
        int room = h - u.dp(keep.getVisibility() == VISIBLE ? 194 : 150), want = room >= u.dp(4 * 50) ? 3 : 6, rows = 12 / want;
        int each = Math.max(u.dp(38), Math.min(u.dp(60), room / rows - u.dp(6)));
        if (want == cols && each == high) return;
        cols = want;
        high = each;
        keys.removeAllViews();
        String[] all = cols == 3 ? new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫"} : new String[]{"1", "2", "3", "4", "5", "⌫", "6", "7", "8", "9", "0", ""};
        LinearLayout line = null;
        for (int i = 0; i < all.length; i++) {
            if (i % cols == 0) keys.addView(line = new LinearLayout(getContext()));
            final String k = all[i];
            TextView b = u.text(k, 22, 0xFFF2F4F1);
            b.setGravity(Gravity.CENTER);
            b.setIncludeFontPadding(false);
            if (k.isEmpty()) b.setVisibility(View.INVISIBLE);
            else {
                b.setBackground(u.touch(0xFF2A3134, 12));
                if ("⌫".equals(k)) b.setContentDescription(getContext().getString(R.string.lane_erase));
                Ui.click(b, new Runnable() { @Override public void run() { press(k); } });
            }
            LayoutParams lp = new LayoutParams(0, high, 1);
            lp.setMargins(u.dp(3), u.dp(3), u.dp(3), u.dp(3));
            line.addView(b, lp);
        }
    }

    private void press(String k) {
        if ("⌫".equals(k)) { if (code.length() > 0) code.setLength(code.length() - 1); }
        else if (code.length() < LONG) code.append(k);
        draw();
        if (code.length() < LONG) return;
        String full = code.toString();
        code.setLength(0);
        host.onCode(full);
    }
}
