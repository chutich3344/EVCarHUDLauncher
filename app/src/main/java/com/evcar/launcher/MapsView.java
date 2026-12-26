package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.webkit.GeolocationPermissions;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.net.URI;
import java.util.Locale;

/** Ô bản đồ Google Maps bản web, chạy thẳng trong EVLauncher nên không cần Shizuku. */
@SuppressLint("ViewConstructor")
final class MapsView extends FrameLayout {
    static final String HOME = "https://www.google.com/maps?hl=vi";
    interface Host { void changed(); void onGuide(String to, String at, int by); }
    /** Ai dẫn: theo lựa chọn trong Cài đặt, hoặc app Google Maps vì vừa bấm nút của trang. WHEEL như CHOSEN, nhưng xác nhận bằng vô lăng. */
    static final int CHOSEN = 0, GMAPS = 1, WHEEL = 2;
    private final Host host;
    private View bar;
    private final SharedPreferences own;
    private WebView web;
    private TextView failed;
    private boolean on;
    /** Lần chạm gần nhất vào trang. Trang chờ một lát rồi mới gọi app thì Android không còn coi là do người bấm. */
    private long touched = -9999;
    private final android.util.SparseArray<String> scripts = new android.util.SparseArray<>();

    MapsView(Context c, Host host) {
        super(c);
        this.host = host;
        own = c.getSharedPreferences("maps", Context.MODE_PRIVATE);
        setBackgroundColor(0xFF151A1C);
        String last = own.getString("url", null);
        open(map(last) ? last : HOME);
        build();
    }

    /** Trang của Google: bản đồ, đăng nhập và đồng ý cookie. */
    static boolean allowed(String url) {
        String h = host(url);
        return h != null && (h.equals("google.com") || h.endsWith(".google.com") || h.equals("google.com.vn") || h.endsWith(".google.com.vn")
                || h.equals("maps.app.goo.gl"));
    }

    static boolean map(String url) {
        return allowed(url) && (host(url).startsWith("maps.") || url.contains("google.com/maps") || url.contains("google.com.vn/maps"));
    }

    private static String host(String url) {
        if (url == null) return null;
        try {
            int cut = url.length();
            for (char c : new char[]{'?', '#'}) { int i = url.indexOf(c); if (i >= 0) cut = Math.min(cut, i); }
            // Chỉ cần tên miền: đường dẫn của Maps có dấu tiếng Việt mà URI không nhận.
            int path = url.indexOf('/', 8);
            if (path > 0) cut = Math.min(cut, path);
            URI u = new URI(url.substring(0, cut));
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null ? u.getHost().toLowerCase(Locale.ROOT) : null;
        } catch (Exception e) { return null; }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void open(String url) {
        try { web = new WebView(getContext()); }
        catch (RuntimeException e) { say(R.string.no_webview); return; }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setOnTouchListener(new OnTouchListener() { @SuppressLint("ClickableViewAccessibility") @Override public boolean onTouch(View v, android.view.MotionEvent e) {
            touched = android.os.SystemClock.uptimeMillis();
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) stopCount();
            return false;
        } });
        addView(web, 0, new LayoutParams(-1, -1));
        web.loadUrl(url);
    }

    /** Tìm một nơi, hoặc vẽ đường tới đó. */
    void go(String to, boolean route) {
        stopCount();
        said = to;
        guided = hid = null;
        show();
        if (web == null) open(Say.maps(to, route));
        else web.loadUrl(Say.maps(to, route));
        fit();
        words();
    }

    void policyChanged() {
        stopCount();
        guided = null;
        words();
    }

    void preview(String label, String point) {
        String target = RoutePolicy.destination(label, point);
        if (target == null) return;
        policyChanged();
        // Preserve the selected itinerary, origin and zoom on repeated Start taps.
        if (web != null && RoutePolicy.sameRoute(web.getUrl(), label, point)) {
            show();
            Toast.makeText(getContext(), R.string.route_already, Toast.LENGTH_SHORT).show();
            return;
        }
        go(target, true);
    }

    /** App khác đang dẫn: về bản đồ trơn, không để hai đường khác nhau cùng hiện. */
    void plain() {
        stopCount();
        said = guided = hid = null;
        show();
        if (web != null) web.loadUrl(HOME);
        words();
    }

    /** App Google Maps vừa nhận dẫn ở phía sau: ô này vẽ đường tới cùng nơi đó. */
    void guided(String to) {
        String url = web == null ? null : web.getUrl();
        if (url == null || !url.contains("/dir/") || !to.equals(dest())) go(to, true);
        guided = to;
        guidedAt = android.os.SystemClock.elapsedRealtime();
        words();
    }

    private String said, guided;
    private long guidedAt;

    /** Nơi đến đang mở trên trang, null khi chưa chọn nơi nào. */
    String dest() {
        String to = web == null ? null : Say.to(web.getUrl());
        return to != null ? to : said;
    }

    // ---- Thanh dưới: ẩn hiện bảng, vị trí, dẫn đường. Không phụ thuộc vào trang của Google ----

    private TextView name, small, guide;
    private View side, spot;
    private Ui u;

    private void build() {
        u = new Ui(getContext(), Theme.ALL[1]);
        android.widget.LinearLayout l = new android.widget.LinearLayout(getContext()), w = new android.widget.LinearLayout(getContext());
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBackgroundColor(0xFF151A1C);
        l.setPadding(u.dp(4), 0, u.dp(6), 0);
        l.setClickable(true);
        side = key(l, R.drawable.ic_panel, new Runnable() { @Override public void run() { stopCount(); if (open) hide(); else show(); } });
        spot = key(l, R.drawable.ic_aim, new Runnable() { @Override public void run() { stopCount(); aim(); } });
        spot.setContentDescription(getContext().getString(R.string.maps_aim));
        w.setOrientation(android.widget.LinearLayout.VERTICAL);
        w.setPadding(u.dp(6), 0, 0, 0);
        for (int i = 0; i < 2; i++) {
            TextView v = u.text("", i == 0 ? 16 : 13, i == 0 ? 0xFFF2F4F1 : 0xFFC3CBD0);
            v.setMaxLines(1);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            w.addView(v);
            if (i == 0) name = v; else small = v;
        }
        l.addView(w, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        guide = u.text("", 16, u.t.onAccent);
        guide.setGravity(Gravity.CENTER);
        guide.setMaxLines(1);
        guide.setPadding(u.dp(14), 0, u.dp(14), 0);
        guide.setBackground(u.touch(u.t.accent, 12));
        Ui.click(guide, new Runnable() { @Override public void run() { if (running()) host.onGuide(null, null, GMAPS); else leave(CHOSEN); } });
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-2, u.dp(48));
        lp.leftMargin = u.dp(8);
        l.addView(guide, lp);
        bar = l;
        addView(bar, new LayoutParams(-1, u.dp(60), Gravity.BOTTOM));
        fit();
        words();
    }

    private android.widget.ImageView key(android.widget.LinearLayout l, int icon, Runnable run) {
        android.widget.ImageView v = new android.widget.ImageView(getContext());
        v.setImageResource(icon);
        v.setColorFilter(0xFFF2F4F1);
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        v.setBackground(u.touch(0, 12));
        Ui.click(v, run);
        l.addView(v, new android.widget.LinearLayout.LayoutParams(u.dp(52), u.dp(56)));
        return v;
    }

    /** Nơi trên ô này đã giao cho app Google Maps dẫn. */
    private boolean running() { return guided != null && guided.equals(dest()); }

    private void words() {
        if (bar == null) return;
        String to = dest();
        // Trang vừa đổi địa chỉ thì viết lại tên nơi đến theo cách của Google, vẫn là nơi đang dẫn.
        if (guided != null && to != null && android.os.SystemClock.elapsedRealtime() - guidedAt < 15_000) guided = to;
        side.setContentDescription(getContext().getString(open ? R.string.maps_hide : R.string.maps_show));
        ((android.widget.ImageView) side).setColorFilter(open ? u.t.accent : 0xFFF2F4F1);
        name.setText(to == null ? getContext().getString(R.string.maps_none) : to);
        boolean preview = Store.routeInPane(getContext());
        String say = preview && to != null ? getContext().getString(R.string.route_tag) : left > 0 ? getContext().getString(R.string.maps_count, left) : running() ? getContext().getString(R.string.maps_running)
                : to == null ? getContext().getString(R.string.maps_none_how) : "";
        small.setText(say);
        small.setVisibility(say.isEmpty() ? GONE : VISIBLE);
        small.setTextColor(left > 0 ? u.t.accent : 0xFFC3CBD0);
        guide.setVisibility(to == null ? GONE : VISIBLE);
        int full = preview ? R.string.route_preview : left > 0 ? R.string.maps_now : running() ? R.string.maps_open : new BubblePrefs(getContext()).mapsLead() ? R.string.maps_gmaps : R.string.maps_waze;
        // Ô hẹp: nhường chỗ cho tên nơi đến và dòng đếm giây.
        boolean tight = getWidth() > 0 && getWidth() < u.dp(460);
        guide.setText(preview ? R.string.route_preview : tight && left == 0 ? running() ? R.string.maps_open_short : R.string.maps_go_short : full);
        guide.setContentDescription(getContext().getString(full));
        spot.setVisibility(tight && to != null ? GONE : VISIBLE);
        small.setMaxLines(tight ? 2 : 1);
        small.setTextSize(tight ? 12 : 13);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w == oldW && h == oldH || oldW == 0) return;
        post(new Runnable() { @Override public void run() {
            words();
            // Ô đổi cỡ thì số đo cũ không còn đúng: đo lại từ đầu.
            if (!open) { below = 0; fit(); hide(); }
        } });
    }

    private void leave(int by) {
        stopCount();
        String to = dest();
        if (to != null) host.onGuide(to, web == null ? null : Say.spot(web.getUrl()), by);
    }

    // ---- Bảng của trang nằm ở đáy. Ẩn nó bằng cách cho trang cao hơn ô, phần đáy lọt ra ngoài ----

    /** Bảng đang trong tầm nhìn. */
    private boolean open = true;
    private int below;
    /** Đã tự ẩn bảng cho nơi đến này rồi, người lái mở lại thì để yên. */
    private String hid;
    private String viewed;
    boolean open() { return open; }

    void show() {
        open = true;
        removeCallbacks(again);
        if (below != 0) { below = 0; fit(); }
        words();
    }

    void hide() {
        if (web == null) return;
        open = false;
        tries = 0;
        asked = true;
        words();
        measure();
    }

    private int tries;
    /** Người lái bấm ẩn: không đo được thì vẫn đẩy bớt. Tự ẩn thì chờ tới khi thấy bảng. */
    private boolean asked;
    private final Runnable again = new Runnable() { @Override public void run() { measure(); } };

    private void measure() {
        if (web == null) return;
        web.evaluateJavascript(raw(R.raw.sheet), new android.webkit.ValueCallback<String>() { @Override public void onReceiveValue(String v) {
            if (web == null) return;
            float part = 0;
            try { part = Float.parseFloat(v); } catch (RuntimeException e) { /* Trang chưa sẵn sàng. */ }
            measured(part);
        } });
    }

    private void measured(float part) {
        if (asked && open) return;
        int most = Math.max(0, getHeight() - bar.getLayoutParams().height), want = Math.min(most, Math.round(part * (most + below)));
        if (want == 0 && asked && tries == 0 && dest() != null) want = Math.round(most * .3f);
        if (want > 0 && !asked) { asked = true; open = false; tries = 0; }
        // Trang cao lên có thể kéo bảng cao theo: đo lại, còn ló ra thì đẩy thêm.
        if (want > below) { below = want; fit(); }
        words();
        removeCallbacks(again);
        if (++tries < (asked ? 3 : 14)) postDelayed(again, 700);
    }

    /** Vẽ đường xong thì tự ẩn bảng một lần cho mỗi nơi đến, để thấy bản đồ. */
    private void drawn(String url) {
        String to = Say.to(url);
        if (to == null) return;
        if (!url.contains("/dir/")) {
            hid = null;
            // Kéo bản đồ cũng đổi địa chỉ trang: chỉ hiện lại bảng khi là nơi khác.
            if (!to.equals(viewed) && !open) show();
            viewed = to;
            return;
        }
        viewed = null;
        if (to.equals(hid)) return;
        hid = to;
        if (!open) return;
        tries = 0;
        asked = false;
        removeCallbacks(again);
        postDelayed(again, 1200);
    }

    private void aim() {
        if (web == null) return;
        web.evaluateJavascript(raw(R.raw.aim), new android.webkit.ValueCallback<String>() { @Override public void onReceiveValue(String v) {
            if (web == null || "1".equals(v)) return;
            String at = Drive.get(getContext()).at();
            if (at != null && dest() == null) web.loadUrl("https://www.google.com/maps/@" + at + ",16z?hl=vi");
            else Toast.makeText(getContext(), at == null ? R.string.maps_place : R.string.maps_no_aim, Toast.LENGTH_SHORT).show();
        } });
    }

    // ---- Đếm 5 giây rồi tự đi ----

    private int left;
    private final Runnable tick = new Runnable() { @Override public void run() {
        if (left <= 0) return;
        if (--left > 0) { words(); postDelayed(this, 1000); }
        else if (on && isShown()) leave(WHEEL);
        else words();
    } };
    void count() { stopCount(); if (dest() == null) return; left = 5; words(); postDelayed(tick, 1000); }
    boolean counting() { return left > 0; }
    boolean stopCount() { removeCallbacks(tick); boolean was = left > 0; left = 0; if (was) words(); return was; }
    /** Người lái xác nhận bằng vô lăng. false khi chưa có nơi đến. */
    boolean leave() { if (dest() == null) return false; leave(WHEEL); return true; }

    /** Nút Bắt đầu trên trang cũng theo lựa chọn trong Cài đặt. */
    void onStart() { start(null); }

    private void start(String call) {
        long now = android.os.SystemClock.uptimeMillis();
        // Một lần bấm có thể tới bằng hai đường: từ nút và từ trang.
        if (now - started < 2500) return;
        started = now;
        String url = web == null ? null : web.getUrl(), to = Say.to(url), title = web == null ? null : web.getTitle();
        if (to == null) to = Say.to(call);
        if (to == null) to = said;
        if (Store.routeInPane(getContext())) {
            host.onGuide(to, Say.spot(url), GMAPS);
            return;
        }
        if (to == null && title != null && title.contains(" - Google")) to = title.substring(0, title.lastIndexOf(" - Google")).trim();
        host.onGuide(to == null || to.isEmpty() ? null : to, to == null ? null : Say.spot(url), GMAPS);
    }

    private long started = -9999;

    private String raw(int id) {
        String had = scripts.get(id);
        if (had != null) return had;
        try (java.io.InputStream in = getResources().openRawResource(id)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            scripts.put(id, had = o.toString("UTF-8"));
            return had;
        } catch (java.io.IOException e) { return ""; }
    }

    private void watch() {
        if (web == null || !map(web.getUrl())) return;
        web.evaluateJavascript(raw(R.raw.maps), null);
    }

    private void fit() {
        if (web == null) return;
        LayoutParams lp = (LayoutParams) web.getLayoutParams();
        lp.bottomMargin = (bar == null ? 0 : bar.getLayoutParams().height) - below;
        web.setLayoutParams(lp);
        host.changed();
    }

    /** Thanh ở dưới bản đồ. */
    View bar() { return bar; }

    void setOn(boolean v) {
        on = v;
        if (!v) stopCount();
        if (web == null) return;
        if (v) web.onResume(); else web.onPause();
    }

    boolean canGoBack() { return web != null && web.canGoBack(); }
    void goBack() { if (canGoBack()) web.goBack(); }

    void close() {
        stopCount();
        removeCallbacks(again);
        shut();
    }

    private void shut() {
        if (web == null) return;
        WebView w = web;
        web = null;
        removeView(w);
        w.stopLoading();
        w.destroy();
    }

    private void say(int text) {
        if (failed == null) {
            failed = new TextView(getContext());
            failed.setTextSize(20);
            failed.setTextColor(0xFFF2F4F1);
            failed.setBackgroundColor(0xFF151A1C);
            failed.setGravity(Gravity.CENTER);
            failed.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) {
                if (web == null) return;
                removeView(failed);
                failed = null;
                web.reload();
            } });
            addView(failed, new LayoutParams(-1, -1));
        }
        failed.setText(text);
    }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            String u = r.getUrl().toString();
            if (!r.isForMainFrame() || allowed(u)) return false;
            // Trang hay tự mời mở app Google Maps (intent://): chỉ nghe khi người lái bấm, như nút Bắt đầu.
            if (!r.hasGesture() && android.os.SystemClock.uptimeMillis() - touched > 5000) return true;
            String s = r.getUrl().getScheme();
            if ("evlstart".equals(s)) { onStart(); return true; }
            boolean app = "intent".equals(s) || "google.navigation".equals(s) || "geo".equals(s) || "comgooglemaps".equals(s);
            if (app && (u.toLowerCase(Locale.ROOT).contains("map") || "google.navigation".equals(s) || "geo".equals(s))) start(u);
            else Toast.makeText(getContext(), R.string.maps_blocked, Toast.LENGTH_SHORT).show();
            return true;
        }
        @Override public void onPageFinished(WebView v, String url) { watch(); }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
            watch();
            // Trang đã tự ghi nơi đến vào địa chỉ thì theo trang từ đây.
            if (Say.to(url) != null && !url.contains("api=1")) said = null;
            words();
            drawn(url);
            if (map(url)) own.edit().putString("url", url).apply();
            host.changed();
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) say(R.string.maps_error); }
        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            // Không xử lý thì cả launcher bị tắt theo trang web.
            String last = v.getUrl();
            shut();
            // Trang tự hỏng thì về trang đầu, tránh hỏng lặp lại.
            open(!d.didCrash() && map(last) ? last : HOME);
            fit();
            setOn(on);
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {
        /** Chỉ trang của Google được biết vị trí, và chỉ khi EVLauncher đã được cấp quyền. */
        @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
            boolean ok = allowed(origin) && Drive.allowed(getContext());
            if (!ok) Toast.makeText(getContext(), R.string.maps_place, Toast.LENGTH_LONG).show();
            cb.invoke(origin, ok, false);
        }
    }
}
