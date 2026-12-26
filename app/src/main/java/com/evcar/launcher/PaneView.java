package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/** Một khung: trống, hoặc chứa YouTube. Đổi chỗ khung không tải lại trang. */
@SuppressLint("ViewConstructor")
final class PaneView extends FrameLayout {
    interface Host {
        void onPaneTouched(PaneView pane);
        void onPick(PaneView pane);
        View buildWidget(PaneView pane, String id, Theme theme);
        void onYouTube(PaneView pane);
        void onMaps(PaneView pane);
        void onGuide(String to, String at, int by);
        void onOpenApp(PaneView pane);
        void onRunInPane(PaneView pane);
        void onOpenFull(PaneView pane);
        /** Nút trong ô vừa hiện ra hoặc cất đi, bong bóng cần xếp lại. */
        void onKeys();
        void onUrl(PaneView pane, String url);
        void onMicRequest(PermissionRequest request);
        void onMicCanceled(PermissionRequest request);
    }

    final int slot;
    private final Host host;
    private Theme theme = Theme.ALL[0];
    private Apps.Item app;
    private WebView web;
    private View widget;
    private Theme widgetTheme;
    private LaneView lane;
    private MapsView map;
    private HostedView hosted;
    private SurfaceGuestPane surfaceGuest;
    private boolean surfacePanelHidden, surfaceDragHidden;
    private String hostError;
    private View videoView;
    private WebChromeClient.CustomViewCallback videoCallback;
    private ProgressBar progress;
    private View message;
    private ImageView backKey;
    private boolean showing = true, resumed = true, failed;
    private float radius;

    PaneView(Context c, int slot, Host host) {
        super(c);
        this.slot = slot;
        this.host = host;
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        showEmpty();
    }

    boolean hasYouTube() { return web != null; }
    boolean hasMap() { return map != null; }
    void goMap(String to, boolean route) { if (map != null) map.go(to, route); }
    MapsView map() { return map; }
    void plainMap() { if (map != null) map.plain(); }

    private static String keys;

    private String keys() {
        if (keys == null) try (java.io.InputStream in = getResources().openRawResource(R.raw.keys)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            keys = out.toString("UTF-8");
        } catch (java.io.IOException e) { keys = ""; }
        return keys + "window.__evl&&(__evl.auto=" + Store.flag(getContext(), Store.NEXT, true) + ");";
    }

    /** Tên bài đang mở, bỏ phần đuôi của trang. */
    String title() {
        String x = web == null ? null : web.getTitle();
        return x == null ? "" : x.replaceFirst("^\\(\\d+\\) ", "").replaceFirst(" - YouTube$", "");
    }

    /** next, prev, play, pause, toggle. false khi ô không có YouTube đang hiện. */
    boolean mediaKey(String key) {
        if (!alive()) return false;
        web.evaluateJavascript(keys() + "window.__evl&&__evl.key('" + key + "')", null);
        return true;
    }

    /** Vừa bật hoặc tắt tự sang bài: báo cho trang đang mở. */
    void refreshKeys() { if (web != null && YouTubeRules.remember(web.getUrl())) web.evaluateJavascript(keys(), null); }

    /** Hỏi trang: 0 không có video, 1 đang dừng, 2 đang phát. */
    void playing(final android.webkit.ValueCallback<Integer> tell) {
        if (!alive()) { tell.onReceiveValue(0); return; }
        web.evaluateJavascript("window.__evl?__evl.state():-1", new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if ("-1".equals(v) && web != null && YouTubeRules.remember(web.getUrl())) web.evaluateJavascript(keys(), null);
                tell.onReceiveValue("2".equals(v) ? 2 : "1".equals(v) ? 1 : 0); }
        });
    }

    void style(Theme t, float radius) {
        theme = t;
        if (widget != null && widgetTheme != t && !WidgetShelf.external(app.id)) setApp(app);
        this.radius = radius;
        setBackgroundColor(t.pane);
        invalidateOutline();
        if (web == null) showIdle();
        else if (failed) showError();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) host.onPaneTouched(this);
        return super.dispatchTouchEvent(e);
    }

    /** Hình đại diện trong lúc kéo đường chia, null khi ô trống. */
    android.graphics.drawable.Drawable icon() { return web != null ? getContext().getDrawable(R.drawable.ic_play) : app == null ? null : app.icon; }

    boolean isLane() { return lane != null; }

    /** Nút lui chỉ hiện khi YouTube còn trang trước, hoặc video đang phủ ô. */
    private void updateBack() {
        boolean on = videoView != null || hosted != null || map != null && map.canGoBack() || web != null && web.canGoBack();
        if (!on) { if (backKey != null) removeView(backKey); backKey = null; return; }
        if (backKey == null) {
            backKey = new ImageView(getContext());
            backKey.setImageResource(R.drawable.ic_back);
            backKey.setColorFilter(Color.WHITE);
            backKey.setScaleType(ImageView.ScaleType.CENTER);
            backKey.setContentDescription(getContext().getString(R.string.back));
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(0xD9141817);
            d.setStroke(dp(1), 0x40FFFFFF);
            backKey.setBackground(d);
            click(backKey, new Runnable() { @Override public void run() { goBack(); updateBack(); } });
            addView(backKey);
        }
        boolean edgy = hosted != null || map != null;
        // Video phủ ô thì nút lên góc trên, tránh thanh điều khiển của video.
        // App chạy trong ô thì nút nằm giữa mép trái, tránh ô tìm và thanh dưới của bản đồ.
        int size = edgy ? dp(48) : dp(56), edge = edgy ? dp(4) : dp(12);
        LayoutParams lp = new LayoutParams(size, size, edgy ? Gravity.CENTER_VERTICAL | Gravity.START
                : videoView != null ? Gravity.TOP | Gravity.START : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(edge, edge, edge, edge);
        backKey.setLayoutParams(lp);
        backKey.bringToFront();
    }

    /** Các nút bong bóng nên tránh, theo toạ độ của ô: hard là nút quay lại, soft là nút trong ô trống. */
    void keys(java.util.List<View> hard, java.util.List<View> soft) {
        if (backKey != null) hard.add(backKey);
        if (map != null && map.bar() != null) hard.add(map.bar());
        if (lane != null && lane.pad() != null) hard.add(lane.pad());
        if (message != null) pills(message, soft);
    }

    private static void pills(View v, java.util.List<View> out) {
        if (v instanceof TextView && v.isClickable()) out.add(v);
        else if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) pills(((android.view.ViewGroup) v).getChildAt(i), out);
    }

    boolean isEmpty() { return web == null && app == null; }

    void setApp(Apps.Item item) {
        if (web != null) closeContent();
        app = item;
        hostError = null;
        dropLane();
        dropHosted();
        if (item != null && Apps.LANE.equals(item.id)) {
            clearMessage();
            lane = new LaneView(getContext(), new Runnable() { @Override public void run() { host.onKeys(); } });
            addView(lane, new LayoutParams(-1, -1));
            applyState();
        } else if (item != null && Apps.MAPS.equals(item.id)) {
            clearMessage();
            map = new MapsView(getContext(), new MapsView.Host() {
                @Override public void changed() { updateBack(); }
                @Override public void onGuide(String to, String at, int by) { host.onGuide(to, at, by); }
            });
            addView(map, new LayoutParams(-1, -1));
            applyState();
        } else if (item != null && Dash.owns(item.id)) {
            clearMessage();
            widgetTheme = theme;
            widget = host.buildWidget(this, item.id, theme);
            addView(widget, new LayoutParams(-1, -1));
            applyState();
        } else if (!runInPane()) showIdle();
    }

    /** Mở app ngay trong ô. false khi ô trống, ô đang chạy thứ khác, hoặc Shizuku chưa sẵn sàng. */
    boolean runInPane() {
        PaneHost host = PaneHost.get(getContext());
        if (surfaceGuest != null) { surfaceGuest.retry(); return true; }
        if (app != null && Apps.surface(app.id)) {
            clearMessage();
            if (android.os.Build.VERSION.SDK_INT < 30) {
                hostError = "Surface Frame cần Android 11 trở lên"; showIdle(); return true;
            }
            surfaceGuest = new SurfaceGuestPane(getContext(), new Runnable() { @Override public void run() { PaneView.this.host.onPaneTouched(PaneView.this); } });
            addView(surfaceGuest, new LayoutParams(-1, -1));
            applyState();
            return true;
        }
        if (hosted != null) return true;
        if (app == null || Apps.own(app.id) || !host.ready()) return false;
        hostError = null;
        clearMessage();
        hosted = new HostedView(getContext(), host, app.id, new HostedView.Host() {
            @Override public void onGone(HostedView v, String error) {
                if (v != hosted) return;
                dropHosted();
                hostError = error;
                showIdle();
            }
        });
        addView(hosted, 0, new LayoutParams(-1, -1));
        updateBack();
        return true;
    }

    /** Shizuku vừa bật hoặc vừa tắt. */
    void hostChanged() {
        if (PaneHost.get(getContext()).ready()) { if (hostError == null) runInPane(); }
        else if (hosted != null) dropHosted();
        if (hosted == null && web == null) showIdle();
    }

    boolean isHosted() { return hosted != null || surfaceGuest != null; }

    void surfacePanelHidden(boolean hidden) { surfacePanelHidden = hidden; applySurfaceState(); }
    void surfaceDragHidden(boolean hidden) { surfaceDragHidden = hidden; applySurfaceState(); }
    private void applySurfaceState() { if (surfaceGuest != null) surfaceGuest.setEnabledInPane(showing && resumed && !surfacePanelHidden && !surfaceDragHidden); }

    private void dropHosted() {
        if (surfaceGuest != null) { SurfaceGuestPane view = surfaceGuest; surfaceGuest = null; view.close(); removeView(view); }
        if (hosted == null) return;
        HostedView v = hosted;
        hosted = null;
        v.close();
        removeView(v);
        updateBack();
    }

    private void dropLane() {
        if (widget != null) { removeView(widget); widget = null; }
        if (map != null) { MapsView m = map; map = null; m.close(); removeView(m); updateBack(); }
        if (lane == null) return;
        lane.setOn(false);
        removeView(lane);
        lane = null;
    }

    private void showIdle() { if (widget != null || lane != null || map != null || hosted != null || surfaceGuest != null) return; if (app == null) showEmpty(); else showApp(); }

    private void showEmpty() { showMessage(R.string.empty_hint, R.string.empty_open, 0, new Runnable() {
        @Override public void run() { host.onPick(PaneView.this); }
    }); addWeb((LinearLayout) message); }

    /** Hai trang web nằm cùng một hàng, để bong bóng còn chỗ ở trên và dưới. */
    private void addWeb(LinearLayout box) {
        LinearLayout row = new LinearLayout(getContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(52)), next = new LinearLayout.LayoutParams(-2, dp(52));
        next.setMargins(dp(8), 0, 0, 0);
        row.addView(pill(R.string.youtube_short, theme.bg, theme.ink, new Runnable() {
            @Override public void run() { host.onYouTube(PaneView.this); }
        }), lp);
        row.addView(pill(R.string.maps_short, theme.bg, theme.ink, new Runnable() {
            @Override public void run() { host.onMaps(PaneView.this); }
        }), next);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, -2);
        at.setMargins(0, dp(10), 0, 0);
        box.addView(row, at);
    }

    /** Lối tắt vào bản web, vì app YouTube của máy chỉ mở được toàn màn hình. */
    private void addYouTube(LinearLayout box) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(52));
        lp.setMargins(0, dp(10), 0, 0);
        box.addView(pill(R.string.youtube_here, theme.bg, theme.ink, new Runnable() {
            @Override public void run() { host.onYouTube(PaneView.this); }
        }), lp);
    }

    private void addMaps(LinearLayout box) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(52));
        lp.setMargins(0, dp(10), 0, 0);
        box.addView(pill(R.string.maps_here, theme.bg, theme.ink, new Runnable() {
            @Override public void run() { host.onMaps(PaneView.this); }
        }), lp);
    }

    private void showApp() {
        clearMessage();
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(12), dp(8), dp(12), dp(8));
        box.setBackgroundColor(theme.pane);
        ImageView icon = new ImageView(getContext());
        icon.setImageDrawable(app.icon);
        box.addView(icon, new LinearLayout.LayoutParams(dp(72), dp(72)));
        TextView name = text(0, 20, theme.ink);
        name.setText(app.label);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(0, dp(8), 0, dp(12));
        box.addView(name);
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER);
        Runnable open = new Runnable() { @Override public void run() { host.onOpenApp(PaneView.this); } };
        row.addView(pill(R.string.open, theme.accent, theme.onAccent, open), new LinearLayout.LayoutParams(-2, dp(52)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(52));
        lp.setMargins(dp(10), 0, 0, 0);
        row.addView(pill(R.string.change, theme.bg, theme.ink, new Runnable() {
            @Override public void run() { host.onPick(PaneView.this); }
        }), lp);
        box.addView(row);
        if (hostError != null) {
            TextView n = text(0, 15, theme.quiet);
            n.setText(getContext().getString(R.string.host_error, hostError));
            n.setPadding(0, dp(10), 0, 0);
            box.addView(n);
            LinearLayout.LayoutParams full = new LinearLayout.LayoutParams(-2, dp(52));
            full.setMargins(0, dp(10), 0, 0);
            box.addView(pill(R.string.host_full, theme.bg, theme.ink, new Runnable() {
                @Override public void run() { host.onOpenFull(PaneView.this); }
            }), full);
        }
        if (!Apps.surface(app.id) && !PaneHost.get(getContext()).ready()) {
            LinearLayout.LayoutParams in = new LinearLayout.LayoutParams(-2, dp(52));
            in.setMargins(0, dp(10), 0, 0);
            box.addView(pill(R.string.host_run, theme.bg, theme.ink, new Runnable() {
                @Override public void run() { host.onRunInPane(PaneView.this); }
            }), in);
        }
        if (app.id.startsWith("com.google.android.youtube/")) addYouTube(box);
        if (app.id.startsWith("com.google.android.apps.maps/")) addMaps(box);
        click(box, open);
        message = box;
        addView(box, new LayoutParams(-1, -1));
    }

    private TextView pill(int label, int color, int ink, Runnable run) {
        TextView b = text(label, 18, ink);
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(12));
        b.setBackground(d);
        b.setPadding(dp(18), 0, dp(18), 0);
        b.setMaxLines(1);
        click(b, run);
        return b;
    }

    private static void click(View v, final Runnable run) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(new OnClickListener() { @Override public void onClick(View x) { run.run(); } });
    }

    private void showError() { showMessage(R.string.load_error, R.string.retry, 0, new Runnable() {
        @Override public void run() {
            failed = false;
            clearMessage();
            if (web != null) web.reload();
        }
    }); }

    private void showMessage(int title, int action, int note, final Runnable run) {
        clearMessage();
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(8), dp(16), dp(8), dp(16));
        box.setBackgroundColor(theme.pane);
        box.setClickable(true);
        box.addView(text(title, 20, theme.ink));
        if (action != 0) {
            TextView b = pill(action, theme.accent, theme.onAccent, run);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(56));
            lp.setMargins(0, dp(14), 0, 0);
            box.addView(b, lp);
        }
        if (note != 0) { TextView n = text(note, 15, theme.quiet); n.setPadding(0, dp(14), 0, 0); box.addView(n); }
        message = box;
        addView(box, new LayoutParams(-1, -1));
    }

    private void clearMessage() {
        if (message != null) removeView(message);
        message = null;
    }

    private TextView text(int res, int sp, int color) {
        TextView t = new TextView(getContext());
        if (res != 0) t.setText(res);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    @SuppressLint("SetJavaScriptEnabled")
    boolean openYouTube(String url) {
        if (web != null) return true;
        dropLane();
        dropHosted();
        final WebView w;
        try {
            w = new WebView(getContext());
        } catch (RuntimeException e) {
            // Máy không có hoặc đã tắt gói WebView.
            showMessage(R.string.no_webview, 0, 0, null);
            return false;
        }
        web = w;
        app = null;
        failed = false;
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        // Bài kế và nút phát trên vô lăng phải chạy được khi không có ngón tay chạm vào trang.
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        w.setBackgroundColor(Color.BLACK);
        w.setWebViewClient(new Client());
        w.setWebChromeClient(new Chrome());
        clearMessage();
        addView(w, new LayoutParams(-1, -1));
        progress = new ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal);
        addView(progress, new LayoutParams(-1, dp(4), Gravity.TOP));
        applyState();
        w.loadUrl(YouTubeRules.remember(url) ? url : YouTubeRules.HOME);
        return true;
    }

    /** Mở kết quả tìm trong khung này, khung đang trống thì mở YouTube luôn. */
    boolean search(String words) {
        String url = YouTubeRules.search(words);
        if (web == null) return openYouTube(url);
        leaveFullscreen();
        if (failed) { failed = false; clearMessage(); }
        web.loadUrl(url);
        return true;
    }

    void closeContent() {
        dropLane();
        dropHosted();
        hostError = null;
        leaveFullscreen();
        if (progress != null) removeView(progress);
        progress = null;
        if (web != null) {
            removeView(web);
            web.stopLoading();
            web.destroy();
        }
        web = null;
        app = null;
        failed = false;
        updateBack();
        showEmpty();
    }

    boolean goBack() {
        if (leaveFullscreen()) return true;
        if (hosted != null) { hosted.back(); return true; }
        if (map != null && map.canGoBack()) { map.goBack(); return true; }
        if (web != null && web.canGoBack()) { web.goBack(); return true; }
        return false;
    }

    /** Khung bị ẩn bởi bố cục, hoặc app ra nền, thì video dừng. */
    void setShowing(boolean v) { showing = v; setVisibility(v ? VISIBLE : GONE); applyState(); }
    void setResumed(boolean v) {
        if (!v && resumed && alive()) web.evaluateJavascript("window.__evl&&__evl.away(" + Store.flag(getContext(), Store.KEEP, true) + ")", null);
        resumed = v;
        applyState();
        if (v && web != null) web.evaluateJavascript("window.__evl&&__evl.away(false)", null);
    }
    /** Trang YouTube được chạy: đang hiện, hoặc được phép phát tiếp phía sau. */
    private boolean alive() { return web != null && showing && (resumed || Store.flag(getContext(), Store.KEEP, true)); }

    private void applyState() {
        applySurfaceState();
        if (widget instanceof Dash.Speed) ((Dash.Speed) widget).active(showing && resumed);
        if (lane != null) lane.setOn(showing && resumed);
        if (map != null) map.setOn(showing && resumed);
        if (web == null) return;
        if (alive()) web.onResume(); else web.onPause();
    }

    private boolean leaveFullscreen() {
        if (videoView == null) return false;
        removeView(videoView);
        videoView = null;
        WebChromeClient.CustomViewCallback cb = videoCallback;
        videoCallback = null;
        if (web != null) web.setVisibility(VISIBLE);
        if (cb != null) cb.onCustomViewHidden();
        updateBack();
        return true;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            if (!r.isForMainFrame() || YouTubeRules.allowed(r.getUrl().toString())) return false;
            Toast.makeText(getContext(), R.string.blocked, Toast.LENGTH_SHORT).show();
            return true;
        }

        @Override public void onPageStarted(WebView v, String url, Bitmap icon) {
            if (progress != null) progress.setVisibility(VISIBLE);
            // Phải vào trước khi YouTube đăng ký hàm chuyển bài.
            if (YouTubeRules.remember(url)) v.evaluateJavascript(keys(), null);
        }

        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
            if (YouTubeRules.remember(url)) host.onUrl(PaneView.this, url);
            updateBack();
        }

        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) { failed = true; showError(); }
        }

        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            // Không xử lý thì cả launcher bị tắt theo trang web.
            String last = v.getUrl();
            closeContent();
            if (d.didCrash()) return true;
            openYouTube(last);
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {
        @Override public void onProgressChanged(WebView v, int value) {
            if (progress == null) return;
            progress.setProgress(value);
            progress.setVisibility(value < 100 ? VISIBLE : GONE);
        }

        /** Chỉ cho trang YouTube dùng micro, không cho camera hay thứ khác. */
        @Override public void onPermissionRequest(PermissionRequest r) {
            boolean mic = false;
            for (String res : r.getResources()) mic |= PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res);
            if (mic && YouTubeRules.remember(r.getOrigin().toString())) host.onMicRequest(r);
            else r.deny();
        }

        @Override public void onPermissionRequestCanceled(PermissionRequest r) { host.onMicCanceled(r); }

        /** Nút toàn màn hình của YouTube phủ kín khung này, không che khung bên cạnh. */
        @Override public void onShowCustomView(View view, CustomViewCallback cb) {
            if (videoView != null) { cb.onCustomViewHidden(); return; }
            videoView = view;
            videoCallback = cb;
            view.setBackgroundColor(Color.BLACK);
            if (web != null) web.setVisibility(INVISIBLE);
            if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view);
            addView(view, new LayoutParams(-1, -1));
            updateBack();
        }

        @Override public void onHideCustomView() { leaveFullscreen(); }
    }
}
