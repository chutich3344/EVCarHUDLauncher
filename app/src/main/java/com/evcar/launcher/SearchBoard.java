package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;

/** Ô tìm kèm bàn phím riêng, phím to cho màn trên xe. Gõ Telex hoặc không dấu, có gợi ý câu và từ. */
@SuppressLint("ViewConstructor")
final class SearchBoard extends LinearLayout {
    interface Host { void onSearch(String words); void onVoice(); void onClose(); void onSwitch(); }

    private final Ui u;
    private final Host host;
    private final android.content.SharedPreferences own;
    final EditText words;
    private final LinearLayout phrases, next, keys;
    private final int high;
    /** Đang tìm một nơi trên Google Maps thay vì bài hát. */
    private final boolean place;
    private String raw = "", asked = "";
    private boolean mine, numbers, telex;
    private List<String> online = new ArrayList<>();

    /** high: chiều cao một phím theo dp. maps: có ô bản đồ thì có nút đổi giữa tìm bài và tìm nơi. */
    SearchBoard(Context c, Theme t, int high, boolean voice, boolean maps, boolean place, Host host) {
        super(c);
        this.host = host;
        this.high = high;
        this.place = place;
        u = new Ui(c, t);
        own = c.getSharedPreferences("search", Context.MODE_PRIVATE);
        telex = own.getBoolean("telex", true);
        setOrientation(VERTICAL);
        setPadding(u.dp(8), u.dp(8), u.dp(8), u.dp(8));
        setBackground(u.shape(t.pane, 20));
        setClickable(true);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        words = new EditText(c);
        words.setHint(place ? R.string.place_hint : R.string.search_hint);
        words.setTextSize(20);
        words.setTextColor(t.ink);
        words.setHintTextColor(t.quiet);
        words.setSingleLine(true);
        words.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        words.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        // Bàn phím của box nhỏ quá, không cho nó bật lên. Bàn phím rời vẫn gõ được.
        words.setShowSoftInputOnFocus(false);
        words.setBackground(u.shape(t.bg, 14));
        words.setPadding(u.dp(16), 0, u.dp(16), 0);
        words.setOnEditorActionListener(new TextView.OnEditorActionListener() { @Override public boolean onEditorAction(TextView v, int action, KeyEvent e) {
            if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) go();
            return true;
        } });
        words.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable s) { if (mine) return; raw = s.toString(); hints(); }
        });
        if (maps) top.addView(icon(place ? R.drawable.ic_map : R.drawable.ic_play, place ? R.string.find_place : R.string.find_song, new Runnable() { @Override public void run() { SearchBoard.this.host.onSwitch(); } }));
        top.addView(words, new LayoutParams(0, u.dp(56), 1));
        if (voice) top.addView(icon(R.drawable.ic_mic, R.string.voice, new Runnable() { @Override public void run() { SearchBoard.this.host.onVoice(); } }));
        top.addView(icon(R.drawable.ic_close, R.string.close, new Runnable() { @Override public void run() { SearchBoard.this.host.onClose(); } }));
        addView(top);
        phrases = strip(52);
        next = strip(44);
        keys = new LinearLayout(c);
        keys.setOrientation(VERTICAL);
        addView(keys);
        rows();
        hints();
    }

    private LinearLayout strip(int tall) {
        HorizontalScrollView s = new HorizontalScrollView(getContext());
        s.setHorizontalScrollBarEnabled(false);
        LinearLayout l = new LinearLayout(getContext());
        l.setGravity(Gravity.CENTER_VERTICAL);
        s.setFillViewport(true);
        s.addView(l);
        LayoutParams lp = new LayoutParams(-1, u.dp(tall));
        lp.topMargin = u.dp(4);
        addView(s, lp);
        return l;
    }

    private ImageView icon(int res, int name, Runnable run) {
        ImageView b = new ImageView(getContext());
        b.setImageResource(res);
        b.setColorFilter(u.t.ink);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setContentDescription(getContext().getString(name));
        b.setBackground(u.touch(0, 28));
        Ui.click(b, run);
        b.setLayoutParams(new LayoutParams(u.dp(60), u.dp(56)));
        return b;
    }

    /** Dựng các hàng phím: chữ cái hoặc số và dấu. */
    private void rows() {
        keys.removeAllViews();
        if (numbers) {
            LinearLayout a = line(0);
            for (char k : "1234567890".toCharArray()) letter(a, k);
            a = line(0);
            for (char k : "-/:()&@\"?!".toCharArray()) letter(a, k);
        } else {
            LinearLayout a = line(0);
            for (char k : "qwertyuiop".toCharArray()) letter(a, k);
            a = line(.5f);
            for (char k : "asdfghjkl".toCharArray()) letter(a, k);
            space(a, .5f);
            a = line(0);
            key(a, telex ? "Telex" : "ABC", getContext().getString(telex ? R.string.type_telex : R.string.type_plain), 1.5f, 17, false, new Runnable() { @Override public void run() {
                telex = !telex;
                own.edit().putBoolean("telex", telex).apply();
                rows();
            } });
            for (char k : "zxcvbnm".toCharArray()) letter(a, k);
            erase(a);
        }
        LinearLayout a = line(0);
        key(a, numbers ? "ABC" : "123", null, 1.5f, 17, false, new Runnable() { @Override public void run() { numbers = !numbers; rows(); } });
        if (numbers) erase(a);
        key(a, getContext().getString(R.string.type_space), null, numbers ? 4 : 5.5f, 16, false, new Runnable() { @Override public void run() { press(' '); } });
        key(a, getContext().getString(R.string.search_go), null, 3, 19, true, new Runnable() { @Override public void run() { go(); } });
    }

    private LinearLayout line(float indent) {
        LinearLayout l = new LinearLayout(getContext());
        LayoutParams lp = new LayoutParams(-1, u.dp(high));
        lp.topMargin = u.dp(6);
        keys.addView(l, lp);
        if (indent > 0) space(l, indent);
        return l;
    }

    private void space(LinearLayout l, float wide) { l.addView(new View(getContext()), new LayoutParams(0, 1, wide)); }

    private void letter(LinearLayout l, final char k) {
        key(l, String.valueOf(k), null, 1, 25, false, new Runnable() { @Override public void run() { press(k); } });
    }

    private TextView key(LinearLayout l, String face, String name, float wide, int sp, boolean main, Runnable run) {
        TextView v = u.text(face, sp, main ? u.t.onAccent : u.t.ink);
        v.setGravity(Gravity.CENTER);
        v.setIncludeFontPadding(false);
        v.setSingleLine(true);
        if (main) v.setTypeface(Typeface.DEFAULT_BOLD);
        if (name != null) v.setContentDescription(name);
        v.setBackground(u.touch(main ? u.t.accent : Ui.mix(u.t.quiet, u.t.pane, wide == 1 ? .22f : .34f), 11));
        Ui.click(v, run);
        LayoutParams lp = new LayoutParams(0, -1, wide);
        lp.setMargins(u.dp(3), 0, u.dp(3), 0);
        l.addView(v, lp);
        return v;
    }

    private void erase(LinearLayout l) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(getContext());
        final ImageView v = new ImageView(getContext());
        v.setImageResource(R.drawable.ic_del);
        v.setColorFilter(u.t.ink);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(getContext().getString(R.string.type_erase));
        v.setBackground(u.touch(Ui.mix(u.t.quiet, u.t.pane, .34f), 11));
        Ui.click(v, new Runnable() { @Override public void run() { press('\b'); } });
        final Runnable again = new Runnable() { @Override public void run() { if (!v.isPressed() || !v.isAttachedToWindow()) return; press('\b'); v.postDelayed(this, 90); } };
        // Giữ phím thì xoá liên tục.
        v.setOnLongClickListener(new OnLongClickListener() { @Override public boolean onLongClick(View x) { v.post(again); return true; } });
        f.addView(v);
        LayoutParams lp = new LayoutParams(0, -1, 1.5f);
        lp.setMargins(u.dp(3), 0, u.dp(3), 0);
        l.addView(f, lp);
    }

    void press(char k) {
        String all = words.getText().toString();
        int at = Math.max(0, words.getSelectionEnd());
        String head = all.substring(0, at), tail = all.substring(at);
        if (k == '\b') {
            if (head.isEmpty()) return;
            head = head.substring(0, head.offsetByCodePoints(head.length(), -1));
            raw = raw.isEmpty() ? "" : raw.substring(0, raw.length() - 1);
        } else if (k == ' ') {
            if (head.isEmpty() || head.endsWith(" ")) return;
            head += ' ';
            raw += ' ';
        } else {
            String w = Hints.last(head);
            head = head.substring(0, head.length() - w.length()) + (telex && Character.isLetter(k) ? Telex.type(w, k) : w + k);
            raw += k;
        }
        show(head, tail);
    }

    private void show(String head, String tail) {
        mine = true;
        words.setText(head + tail);
        words.setSelection(head.length());
        mine = false;
        hints();
    }

    private void hints() {
        String q = words.getText().toString();
        List<String> past = past(own, place);
        Set<String> all = new LinkedHashSet<>();
        List<String> local = Hints.phrases(q, raw, past, place ? Hints.PLACES : Hints.COMMON, 8);
        for (String p : local) if (past.contains(p)) all.add(p);
        if (q.trim().equals(asked)) all.addAll(online);
        all.addAll(local);
        phrases.removeAllViews();
        int n = 0;
        for (final String p : all) {
            if (n++ == 8) break;
            TextView v = u.text(p, 17, u.t.ink);
            v.setSingleLine(true);
            v.setGravity(Gravity.CENTER_VERTICAL);
            android.graphics.drawable.Drawable i = getContext().getDrawable(past.contains(p) ? R.drawable.ic_clock : R.drawable.ic_search).mutate();
            i.setTint(u.t.quiet);
            i.setBounds(0, 0, u.dp(20), u.dp(20));
            v.setCompoundDrawables(i, null, null, null);
            v.setCompoundDrawablePadding(u.dp(8));
            v.setPadding(u.dp(12), 0, u.dp(16), 0);
            v.setBackground(u.touch(u.t.bg, 23));
            Ui.click(v, new Runnable() { @Override public void run() { host.onSearch(p); } });
            LayoutParams lp = new LayoutParams(-2, u.dp(48));
            lp.rightMargin = u.dp(8);
            phrases.addView(v, lp);
        }
        if (all.isEmpty()) phrases.addView(u.text(getContext().getString(place ? R.string.type_place : R.string.type_none), 16, u.t.quiet));
        next.removeAllViews();
        for (final String w : Hints.words(q, raw, place ? Hints.PLACES : Hints.COMMON, 6)) {
            TextView v = u.text(w, 19, u.t.accent);
            v.setGravity(Gravity.CENTER);
            v.setSingleLine(true);
            v.setPadding(u.dp(18), 0, u.dp(18), 0);
            v.setBackground(u.touch(0, 10));
            Ui.click(v, new Runnable() { @Override public void run() { take(w); } });
            next.addView(v, new LayoutParams(-2, -1, 1));
        }
        removeCallbacks(ask);
        // Gợi ý trên mạng là của YouTube, không hợp với tên nơi.
        if (!place && q.trim().length() > 1 && !q.trim().equals(asked)) postDelayed(ask, 300);
    }

    /** Điền trọn từ rồi thêm dấu cách. */
    private void take(String w) {
        String all = words.getText().toString();
        int at = Math.max(0, words.getSelectionEnd());
        String head = all.substring(0, at);
        head = head.substring(0, head.length() - Hints.last(head).length()) + w + " ";
        raw = Telex.bare(head);
        show(head, all.substring(at));
    }

    /** Gợi ý của YouTube cho đúng chữ đang gõ. Không có mạng thì vẫn còn gợi ý có sẵn. */
    private final Runnable ask = new Runnable() { @Override public void run() {
        final String q = words.getText().toString().trim();
        if (q.length() < 2) return;
        new Thread("suggest") { @Override public void run() {
            List<String> got;
            try { got = load(q); } catch (Exception e) { return; }
            final List<String> l = got;
            post(new Runnable() { @Override public void run() {
                if (!isAttachedToWindow() || !q.equals(words.getText().toString().trim())) return;
                asked = q;
                online = l;
                hints();
            } });
        } }.start();
    } };

    private static List<String> load(String q) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=vi&oe=utf-8&q="
                + URLEncoder.encode(q, "UTF-8")).openConnection();
        h.setConnectTimeout(3000);
        h.setReadTimeout(3000);
        try {
            if (h.getResponseCode() != 200) throw new java.io.IOException();
            InputStream in = h.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            for (int n; (n = in.read(buf)) > 0 && out.size() < 50_000; ) out.write(buf, 0, n);
            return parse(out.toString("UTF-8"));
        } finally { h.disconnect(); }
    }

    static List<String> parse(String json) throws Exception {
        List<String> out = new ArrayList<>();
        JSONArray a = new JSONArray(json).getJSONArray(1);
        for (int i = 0; i < a.length() && out.size() < 6; i++) if (a.get(i) instanceof String && a.getString(i).length() < 80) out.add(a.getString(i));
        return out;
    }

    private void go() { if (!words.getText().toString().trim().isEmpty()) host.onSearch(words.getText().toString()); }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); words.requestFocus(); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(ask); super.onDetachedFromWindow(); }

    private static List<String> past(android.content.SharedPreferences p, boolean place) {
        List<String> l = new ArrayList<>();
        for (String x : p.getString(place ? "places" : "past", "").split("\n")) if (!x.isEmpty()) l.add(x);
        return l;
    }

    /** Nhớ tám lần tìm gần nhất. */
    static void remember(Context c, String words, boolean place) {
        android.content.SharedPreferences p = c.getSharedPreferences("search", Context.MODE_PRIVATE);
        String w = words.trim().replace('\n', ' ');
        List<String> l = past(p, place);
        l.remove(w);
        l.add(0, w);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size() && i < 8; i++) b.append(l.get(i)).append('\n');
        p.edit().putString(place ? "places" : "past", b.toString()).apply();
    }
}
