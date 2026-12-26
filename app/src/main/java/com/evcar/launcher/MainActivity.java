package com.evcar.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.PermissionRequest;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity implements PaneView.Host, PaneLayout.Host, PaneHost.Watcher {
    private static final int[] MODE_NAME = {R.string.single, R.string.dual, R.string.three,
            R.string.stack_right, R.string.stack_left};

    private Store s;
    private Theme t;
    private FrameLayout root;
    private LinearLayout column, rail;
    private ScrollView railBox;
    private PaneMap map;
    private PaneLayout layout;
    private FrameLayout stage;
    private BubbleLayer bubbles;
    private BubblePrefs bubblePrefs;
    private final PaneView[] panes = new PaneView[3];
    private View overlay;
    private static final int ASK_MIC = 1, ASK_VOICE = 2, ASK_PLACE = 3, ASK_WAZE = 4;
    private PermissionRequest micRequest;
    private int active, usedDpi;
    private PaneHost host;
    private boolean helpOpen;
    private boolean nativePairOpen, nativeSplit, nativeLaunching, nativeRailRight;
    private int nativeSlot, nativeReplaceSlot = -1;
    private boolean nativeWebMedia, splitNativeSelected = true;
    private String pendingNativeId;
    private final Runnable nativePositionWatch = new Runnable() {
        @Override public void run() {
            if (root == null || isDestroyed() || !MainActivity.this.started || !nativeSplit) return;
            if (outerRailRight() != nativeRailRight || !isInMultiWindowMode()) syncNativeMode();
            if (nativeSplit) { root.removeCallbacks(this); root.postDelayed(this, 700); }
        }
    };
    private MediaControls nativeControls;
    private Theme nativeControlsTheme;
    private final Runnable nativeTimeout = () -> {
        if (isDestroyed() || root == null) return;
        nativeLaunching = false;
        syncNativeMode();
        if (!nativeSplit && this.front) Toast.makeText(this, "Android chưa chia cửa sổ; hãy thử chọn lại app.", Toast.LENGTH_LONG).show();
    };

    /** Đo vùng hiển thị trước khi dựng giao diện, rồi chọn mật độ điểm ảnh cho vừa. */
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        Configuration now = base.getResources().getConfiguration();
        usedDpi = ScreenFit.dpi(now.densityDpi, now.screenWidthDp, now.screenHeightDp, new Store(base).size);
        Configuration fit = new Configuration();
        fit.fontScale = 0;
        fit.densityDpi = usedDpi;
        applyOverrideConfiguration(fit);
    }

    /** Box đổi độ phân giải khi nối với xe thì đo lại. Trang YouTube được mở lại đúng địa chỉ nếu phải dựng lại. */
    @Override public void onConfigurationChanged(Configuration now) {
        super.onConfigurationChanged(now);
        if (root == null || nativePairOpen || nativeSplit || isInMultiWindowMode()) { if (root != null) root.post(this::syncNativeMode); return; }
        int system = getApplicationContext().getResources().getConfiguration().densityDpi;
        if (ScreenFit.dpi(system, now.screenWidthDp, now.screenHeightDp, s.size) != usedDpi) recreate();
        else resized();
    }

    private void resized() {
        if (root == null || isDestroyed()) return;
        if (nativeSplit || nativeLaunching || isInMultiWindowMode()) { syncNativeMode(); return; }
        hideOverlay(); refresh();
    }
    /** Keep the companion of the selected native slot (never retain the web map it replaces). */
    private int retainedSlot() {
        int count = LayoutMath.count(s.mode);
        if (nativeReplaceSlot >= 0) {
            for (int i = 0; i < count; i++) {
                int slot = s.order[i];
                if (slot != nativeReplaceSlot && (s.youtube[slot] || s.app[slot] != null)) return slot;
            }
            for (int i = 0; i < count; i++) if (s.order[i] != nativeReplaceSlot) return s.order[i];
            return nativeReplaceSlot;
        }
        for (int i = 0; i < count; i++) {
            int slot = s.order[i];
            if (Apps.surface(s.app[slot]) || Apps.LANE.equals(s.app[slot])) return slot;
        }
        return s.order[Math.min(active, count - 1)];
    }
    private int splitNativePosition() { return nativeRailRight ? 0 : 1; }
    private PaneView selectedPane() {
        if (!nativeSplit) return activePane();
        return splitNativeSelected ? panes[externalSlot()] : panes[nativeSlot];
    }
    private int externalSlot() {
        if (nativeReplaceSlot >= 0 && nativeReplaceSlot != nativeSlot) return nativeReplaceSlot;
        for (int slot : s.order) if (slot != nativeSlot) return slot;
        return nativeSlot;
    }
    private void rememberNativeSelection() {
        if (pendingNativeId == null || nativeReplaceSlot < 0 || nativeReplaceSlot == nativeSlot) return;
        String id = pendingNativeId; pendingNativeId = null;
        Apps.Item item = Apps.find(this, id);
        if (item == null) return;
        PaneView pane = panes[nativeReplaceSlot];
        // Save explicit app selections only. Web navigation deep links keep the saved web map.
        pane.closeContent(); forget(pane.slot); s.app[pane.slot] = id;
        pane.setApp(item); s.save();
    }
    private boolean nativeWebSession() {
        return nativePairOpen && nativeWebMedia && nativeSlot >= 0 && nativeSlot < panes.length
                && panes[nativeSlot] != null && panes[nativeSlot].hasYouTube();
    }
    private boolean nativeMediaKey(String key) {
        return nativeWebSession() && panes[nativeSlot].mediaKey(key);
    }
    private void refreshMediaPolling() {
        if (media == null || mediaKeys == null) return;
        media.removeCallbacks(listen);
        if (nativePairOpen && !nativeWebSession()) { mediaKeys.state(0); return; }
        if (started || front) media.post(listen);
    }
    private void watchNativePosition() {
        root.removeCallbacks(nativePositionWatch);
        if (started && nativeSplit) root.postDelayed(nativePositionWatch, 700);
    }
    private boolean outerRailRight() {
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Rect window = getWindowManager().getCurrentWindowMetrics().getBounds();
            android.graphics.Rect screen = getWindowManager().getMaximumWindowMetrics().getBounds();
            if (window.width() < screen.width()) return window.centerX() > screen.centerX();
        }
        return s.railRight;
    }
    private void syncNativeMode() {
        if (root == null || s == null || isDestroyed() || isFinishing()) return;
        boolean split = isInMultiWindowMode();
        if (split) { nativeLaunching = false; root.removeCallbacks(nativeTimeout); }
        nativePairOpen = split || nativeLaunching;
        if (nativePairOpen) root.removeCallbacks(wake);
        boolean right = split && outerRailRight();
        if (split != nativeSplit || (split && right != nativeRailRight)) {
            boolean entering = split && !nativeSplit;
            nativeSplit = split; nativeRailRight = right;
            if (entering) {
                nativeSlot = retainedSlot();
                splitNativeSelected = true;
                rememberNativeSelection();
                int desired = -1;
                for (int i = 0; i < LayoutMath.count(s.mode); i++) if (s.order[i] == nativeReplaceSlot) desired = i;
                if (s.mode == LayoutMath.DUAL && desired >= 0 && desired != splitNativePosition())
                    Toast.makeText(this, "App đang nằm khác ô đã chọn. Bấm đúp vạch chia để đổi bên.", Toast.LENGTH_LONG).show();
            }
            if (!split) { nativeReplaceSlot = -1; nativeWebMedia = false; pendingNativeId = null; }
            hideOverlay(); refresh(); runBubbles();
            watchNativePosition();
        }
        if (started && split) for (PaneView p : panes) p.setResumed(p.slot == nativeSlot);
        else if (front) for (PaneView p : panes) p.setResumed(true);
        refreshMediaPolling();
    }
    @Override public void onMultiWindowModeChanged(boolean mode, Configuration config) {
        super.onMultiWindowModeChanged(mode, config);
        if (root != null) root.post(this::syncNativeMode);
    }


    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Crash.install(this);
        // Lần trước bị văng: chỉ hiện lỗi, chưa dựng gì khác, để không văng lặp lại
        if (Crash.last(this) != null) { startActivity(new Intent(this, CrashActivity.class)); finish(); return; }
        // TextClock lấy tên thứ theo ngôn ngữ mặc định của tiến trình.
        java.util.Locale.setDefault(new java.util.Locale("vi", "VN"));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        s = new Store(this);
        widgets = new WidgetShelf(this, state, s.app, (slot, id) -> {
            PaneView target = panes[slot];
            if (nativeSplit && slot != nativeSlot) return false;
            place(target, Dash.item(this, id));
            return id.equals(s.app[slot]);
        });
        nativeSplit = isInMultiWindowMode(); nativePairOpen = nativeSplit;
        if (state != null && nativeSplit) {
            nativeReplaceSlot = state.getInt("nativeReplaceSlot", -1);
            nativeWebMedia = state.getBoolean("nativeWebMedia", false);
            splitNativeSelected = state.getBoolean("splitNativeSelected", true);
        }
        nativeSlot = retainedSlot(); nativeRailRight = nativeSplit && outerRailRight();
        root = new FrameLayout(this) {
            @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
                super.onSizeChanged(w, h, oldW, oldH);
                // Chỉ theo chiều ngang, vì bàn phím hiện lên cũng làm đổi chiều cao.
                if (oldW > 0 && w != oldW) post(new Runnable() { @Override public void run() { resized(); } });
            }
        };
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.HORIZONTAL);
        rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(4), dp(8), dp(4), dp(8));
        railBox = new ScrollView(this);
        railBox.setFillViewport(true);
        railBox.setVerticalScrollBarEnabled(false);
        railBox.addView(rail);
        for (int i = 0; i < 3; i++) panes[i] = new PaneView(this, i, this);
        layout = new PaneLayout(this, panes, this);
        bubblePrefs = new BubblePrefs(this);
        bubbles = new BubbleLayer(this, layout);
        bubbles.ask = new Runnable() { @Override public void run() { askWaze(); } };
        stage = new FrameLayout(this);
        stage.addView(layout, new FrameLayout.LayoutParams(-1, -1));
        stage.addView(bubbles, new FrameLayout.LayoutParams(-1, -1));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                    pad(i.left, i.top, i.right, i.bottom);
                } else pad(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                        in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
                return in;
            }
        });
        setContentView(root);
        refresh();
        for (PaneView p : panes) {
            if (s.youtube[p.slot]) s.youtube[p.slot] = p.openYouTube(s.url[p.slot]);
            else if (s.app[p.slot] != null) p.setApp(Apps.find(this, s.app[p.slot]));
        }
        host = PaneHost.get(this);
        host.watch(this);
        startMediaKeys();
        host.connect();
        if (state == null) fromVoiceKey(getIntent());
    }

    private final int[] inset = new int[4];

    private void pad(int l, int top, int r, int b) {
        inset[0] = l; inset[1] = top; inset[2] = r; inset[3] = b;
        int m = dp(s.margin * 12);
        column.setPadding(l + m, top + m, r + m, b + m);
    }

    private void refresh() {
        pad(inset[0], inset[1], inset[2], inset[3]);
        t = Theme.ALL[s.theme];
        if (active >= LayoutMath.count(s.mode)) active = 0;
        root.setBackgroundColor(t.bg);
        buildRail();
        LinearLayout.LayoutParams railLp = new LinearLayout.LayoutParams(dp(RAIL), -1);
        if (stage.getParent() == null) column.addView(stage, new LinearLayout.LayoutParams(0, -1, 1));
        // Chỉ dời cột điều khiển, không gỡ các ô ra để video không bị ngắt.
        else column.removeView(railBox);
        column.addView(railBox, (nativeSplit ? nativeRailRight : s.railRight) ? 1 : 0, railLp);
        // Temporary layout only; retain all saved home slots and ratios.
        if (nativeSplit) {
            Store splitStore = new Store(this);
            splitStore.mode = LayoutMath.SINGLE; splitStore.round = s.round;
            splitStore.order = new int[]{nativeSlot, (nativeSlot + 1) % 3, (nativeSlot + 2) % 3};
            layout.apply(splitStore, t); layout.setActive(0);
        } else {
            layout.apply(s, t); layout.setActive(active);
        }
        if (nativeSplit && (nativeControls == null || nativeControlsTheme != t)) {
            if (nativeControls != null) stage.removeView(nativeControls);
            nativeControls = new MediaControls(this, t, this::nativeMediaKey); nativeControlsTheme = t;
            stage.addView(nativeControls, new FrameLayout.LayoutParams(-1, dp(84), Gravity.BOTTOM));
        }
        if (nativeControls != null) {
            nativeControls.setVisibility(nativeSplit ? View.VISIBLE : View.GONE);
            if (nativeSplit) nativeControls.refresh();
        }
        for (View content : new View[]{layout, bubbles}) {
            FrameLayout.LayoutParams fp = (FrameLayout.LayoutParams) content.getLayoutParams();
            fp.bottomMargin = nativeSplit ? dp(84) : 0; content.setLayoutParams(fp);
        }
        systemBars();
        s.save();
    }

    private static final int RAIL = 88;

    /** Cột điều khiển: đồng hồ, sơ đồ các ô, việc của ô đang chọn, rồi việc chung. */
    private void buildRail() {
        rail.removeAllViews();
        int high = Math.round(getResources().getDisplayMetrics().heightPixels / getResources().getDisplayMetrics().density) - s.margin * 24;
        boolean tall = high >= 560;
        int used = 16 + (tall ? 80 : 32) + (tall && s.date ? 22 : 0) + (tall ? 72 : 52);
        int key = Math.max(44, Math.min(78, (high - used) / 8));
        if (tall) {
            rail.addView(clockText("HH", 32, t.ink, true), new LinearLayout.LayoutParams(-1, dp(38)));
            rail.addView(clockText("mm", 32, t.accent, true), new LinearLayout.LayoutParams(-1, dp(42)));
            if (s.date) rail.addView(clockText("EEE dd/MM", 14, t.quiet, false), new LinearLayout.LayoutParams(-1, dp(22)));
        } else rail.addView(clockText("HH:mm", 20, t.ink, true), new LinearLayout.LayoutParams(-1, dp(32)));
        key(R.drawable.ic_arrange, R.string.key_layout, R.string.layout, key, new Runnable() { @Override public void run() { showLayouts(); } });
        int railMode = nativeSplit ? LayoutMath.DUAL : s.mode;
        int railActive = nativeSplit ? (splitNativeSelected ? splitNativePosition() : 1 - splitNativePosition()) : active;
        map = new PaneMap(this, railMode, s.ratios, railActive, t, t.bg, t.pane, new PaneMap.Host() {
            @Override public void onSelect(int i) { select(i); }
        });
        LinearLayout.LayoutParams mapLp = new LinearLayout.LayoutParams(-1, dp(tall ? 56 : 44));
        mapLp.setMargins(dp(6), dp(tall ? 8 : 4), dp(6), dp(tall ? 8 : 4));
        rail.addView(map, mapLp);
        key(R.drawable.ic_change, R.string.key_change, R.string.change_app, key, new Runnable() { @Override public void run() { onPick(selectedPane()); } });
        key(R.drawable.ic_close, R.string.key_clear, R.string.clear, key, new Runnable() { @Override public void run() { clearActive(); } });
        if (Build.VERSION.SDK_INT >= 32) key(R.drawable.ic_change, R.string.native_pair, R.string.native_pair, key, this::showNativeChoices);
        key(R.drawable.ic_play, R.string.media_control, R.string.media_control, key, () -> showMediaControls());
        rail.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1));
        key(R.drawable.ic_search, R.string.search_go, R.string.search, key, new Runnable() { @Override public void run() { showSearch(); } });
        key(R.drawable.ic_settings, R.string.settings, R.string.settings, key, new Runnable() { @Override public void run() { showSettings(); } });
        key(R.drawable.ic_exit, R.string.key_exit, R.string.exit, key, new Runnable() { @Override public void run() { leave(); } });
    }

    /** Về màn hình chính của box. Các ô được nhớ cho lần mở sau. */
    private void leave() {
        if (nativeSplit) {
            Toast.makeText(this, "Kéo vạch chia về phía app native để trở lại Launcher toàn màn hình.", Toast.LENGTH_LONG).show();
            return;
        }
        BubbleService.hide(this);
        try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (ActivityNotFoundException e) { /* Không có màn chính thì chỉ đóng app. */ }
        finish();
    }

    /** Nút có chữ bên dưới; màn thấp thì chỉ còn biểu tượng. */
    private void key(int icon, int label, int name, int heightDp, Runnable run) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(getString(name));
        b.setTooltipText(getString(name));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(t.light ? 0x22000000 : 0x33FFFFFF), null, shape(Color.WHITE, 12)));
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setColorFilter(t.ink);
        b.addView(i, new LinearLayout.LayoutParams(dp(28), dp(28)));
        if (heightDp >= 60) {
            TextView n = text(getString(label), 15, t.ink);
            n.setMaxLines(1);
            n.setGravity(Gravity.CENTER);
            n.setPadding(0, dp(2), 0, 0);
            b.addView(n);
        }
        click(b, run);
        rail.addView(b, new LinearLayout.LayoutParams(-1, dp(heightDp)));
    }

    private void select(int position) {
        if (nativeSplit) {
            splitNativeSelected = position == splitNativePosition();
            if (map != null) map.setActive(position);
            return;
        }
        active = position;
        for (PaneView p : panes) if (p != activePane() && p.hasMap()) p.map().stopCount();
        layout.setActive(position);
        map.setActive(position);
    }

    private PaneView activePane() { return panes[nativeSplit ? nativeSlot : s.order[active]]; }

    private void clearActive() {
        if (nativeSplit && splitNativeSelected) {
            Toast.makeText(this, "Android quản lý app native. Kéo vạch chia để đóng cửa sổ, sau đó xóa ô đã lưu.", Toast.LENGTH_LONG).show();
            return;
        }
        PaneView p = activePane();
        p.closeContent();
        forget(p.slot);
        s.save();
    }

    private void forget(int slot) { widgets.release(s.app[slot]); s.youtube[slot] = false; s.url[slot] = null; s.app[slot] = null; }

    static final String YOUTUBE = "youtube";

    /** Vị trí ô đang hiện app này, trừ ô skip. Trả về -1 nếu chưa ô nào dùng. */
    private int placeOf(String id, PaneView skip) {
        for (int i = 0; i < LayoutMath.count(s.mode); i++) {
            int slot = s.order[i];
            if (slot != skip.slot && (YOUTUBE.equals(id) ? s.youtube[slot] : id.equals(s.app[slot]))) return i;
        }
        return -1;
    }

    private void place(PaneView p, Apps.Item item) {
        if (Build.VERSION.SDK_INT >= 32 && !YOUTUBE.equals(item.id) && !Apps.own(item.id) && !Apps.surface(item.id)) {
            if (nativeSplit && p.slot == nativeSlot) {
                Toast.makeText(this, "Chọn ô native để đổi app ngoài Launcher.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (openNativePair(NativePairActivity.launchIntent(item.id), p.slot)) return;
            toast(R.string.open_failed); return;
        }
        // App còn nằm ở ô đang ẩn thì chuyển sang ô này, để không bao giờ trùng khi đổi bố cục.
        for (PaneView o : panes) if (o != p && (YOUTUBE.equals(item.id) ? s.youtube[o.slot] : item.id.equals(s.app[o.slot]))) {
            o.closeContent();
            forget(o.slot);
        }
        hideOverlay();
        if (YOUTUBE.equals(item.id)) {
            if (!s.youtube[p.slot]) { forget(p.slot); s.youtube[p.slot] = p.openYouTube(null); }
        } else {
            forget(p.slot);
            s.app[p.slot] = item.id;
            p.setApp(item);
        }
        s.save();
        // Chọn xong là chạy luôn trong ô. Chưa có Shizuku thì chỉ cách bật, không tự nhảy ra toàn màn hình.
        if (!YOUTUBE.equals(item.id) && !Apps.own(item.id) && !p.isHosted()) onRunInPane(p);
    }

    @Override public void onYouTube(PaneView pane) {
        int used = placeOf(YOUTUBE, pane);
        if (used < 0) place(pane, new Apps.Item(YOUTUBE, getString(R.string.youtube_web), null));
        else Toast.makeText(this, getString(R.string.taken, getString(R.string.youtube_web), used + 1), Toast.LENGTH_SHORT).show();
    }

    @Override public void onMaps(PaneView pane) {
        int used = placeOf(Apps.MAPS, pane);
        if (used < 0) place(pane, Apps.maps(this));
        else Toast.makeText(this, getString(R.string.taken, getString(R.string.maps_name), used + 1), Toast.LENGTH_SHORT).show();
    }

    private WidgetShelf widgets;

    @Override public View buildWidget(PaneView pane, String id, Theme theme) {
        if (WidgetShelf.external(id)) return widgets.view(id, theme, () -> onPick(pane));
        return Dash.build(this, id, theme, key -> nativeSplit ? nativeMediaKey(key) :
                !nativePairOpen && tellPlayer(key), this::askPlace);
    }

    @Override public void onPick(final PaneView pane) {
        if (nativeSplit && splitNativeSelected && pane.slot == externalSlot()) {
            pick(pane, true);
            return;
        }
        int index = 0;
        while (index < 3 && s.order[index] != pane.slot) index++;
        enter("widgets");
        WidgetPicker picker = new WidgetPicker(this, t, index + 1, new WidgetPicker.Actions() {
            public void close() { hideOverlay(); }
            public void apps() { pick(pane, false); }
            public void clear() {
                hideOverlay();
                pane.closeContent();
                forget(pane.slot);
                s.save();
            }
            public void choose(Apps.Item item) {
                int used = placeOf(item.id, pane);
                if (used >= 0) {
                    Toast.makeText(MainActivity.this, getString(R.string.taken, item.label, used + 1), Toast.LENGTH_SHORT).show();
                    return;
                }
                if (Dash.SPEED.equals(item.id) && !Drive.allowed(MainActivity.this)) {
                    place(pane, item);
                    askPlace();
                } else place(pane, item);
            }
            public void bind(android.appwidget.AppWidgetProviderInfo info) {
                hideOverlay();
                widgets.begin(pane.slot, info);
            }
        });
        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0xAA000000);
        dim.setOnClickListener(v -> hideOverlay());
        FrameLayout.LayoutParams inner = new FrameLayout.LayoutParams(-1, -1);
        inner.setMargins(dp(12) + inset[0], dp(10) + inset[1], dp(12) + inset[2], dp(10) + inset[3]);
        dim.addView(picker, inner);
        setOverlay(dim, new FrameLayout.LayoutParams(-1,-1));
    }
    private void pick(final PaneView pane, boolean nativeOnly) {
        int at = 0;
        for (int i = 0; i < 3; i++) if (s.order[i] == pane.slot) at = i;
        enter("pick");
        final LinearLayout box = panel();
        box.addView(head(nativeOnly ? getString(R.string.native_pair) : getString(R.string.pick, at + 1)));
        final boolean retainedOnly = nativeSplit && !nativeOnly;
        final TextView wait = text(getString(R.string.loading), 18, t.quiet);
        wait.setGravity(Gravity.CENTER);
        box.addView(wait, new LinearLayout.LayoutParams(-1, 0, 1));
        box.setBackground(shape(t.pane, 20));
        box.setClickable(true);
        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0x99000000);
        click(dim, new Runnable() { @Override public void run() { hideOverlay(); } });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        lp.setMargins(dp(20) + column.getPaddingLeft(), dp(16) + column.getPaddingTop(),
                dp(20) + column.getPaddingRight(), dp(16) + column.getPaddingBottom());
        dim.addView(box, lp);
        setOverlay(dim, new FrameLayout.LayoutParams(-1, -1));
        new Thread() {
            @Override public void run() {
                final java.util.List<Apps.Item> items = Apps.all(MainActivity.this);
                items.removeIf(item -> {
                    android.content.ComponentName n = android.content.ComponentName.unflattenFromString(item.id);
                    if (n == null) return false;
                    String pkg = n.getPackageName();
                    return (retainedOnly && !Apps.surface(item.id)) || pkg.startsWith("com.evcar.launcher.test.") || pkg.startsWith("com.evcar.launcher.nativepair.")
                        || (pkg.startsWith("com.evcar.launcher.surfaceguest.") && (nativeOnly || !Apps.surface(item.id)));
                });
                if (!nativeOnly) {
                    items.add(0, new Apps.Item(YOUTUBE, getString(R.string.youtube_web), getDrawable(R.drawable.ic_play)));
                    items.add(1, Apps.maps(MainActivity.this));
                    items.add(2, Apps.lane(MainActivity.this));
                }
                runOnUiThread(new Runnable() { @Override public void run() {
                    if (!box.isAttachedToWindow()) return;
                    box.removeView(wait);
                    box.addView(grid(items, pane, nativeOnly), new LinearLayout.LayoutParams(-1, 0, 1));
                } });
            }
        }.start();
    }

    private GridView grid(final java.util.List<Apps.Item> items, final PaneView pane, boolean nativeOnly) {
        GridView g = new GridView(this);
        g.setNumColumns(GridView.AUTO_FIT);
        g.setColumnWidth(dp(132));
        g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        g.setVerticalSpacing(dp(6));
        g.setSelector(ripple());
        g.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                LinearLayout cell = (LinearLayout) old;
                if (cell == null) {
                    cell = new LinearLayout(MainActivity.this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    cell.setPadding(dp(6), dp(12), dp(6), dp(6));
                    cell.addView(new ImageView(MainActivity.this), new LinearLayout.LayoutParams(dp(56), dp(56)));
                    TextView n = text("", 16, t.ink), where = text("", 14, t.accent);
                    n.setMaxLines(1);
                    n.setGravity(Gravity.CENTER);
                    where.setGravity(Gravity.CENTER);
                    n.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    n.setPadding(0, dp(6), 0, 0);
                    cell.addView(n);
                    cell.addView(where);
                }
                Apps.Item item = items.get(i);
                int used = nativeOnly ? -1 : placeOf(item.id, pane);
                ImageView icon = (ImageView) cell.getChildAt(0);
                icon.setImageDrawable(item.icon);
                if (YOUTUBE.equals(item.id) || Apps.own(item.id)) icon.setColorFilter(t.accent); else icon.clearColorFilter();
                ((TextView) cell.getChildAt(1)).setText(item.label);
                ((TextView) cell.getChildAt(2)).setText(used >= 0 ? getString(R.string.in_pane, used + 1)
                        : YOUTUBE.equals(item.id) || Apps.MAPS.equals(item.id) ? getString(R.string.web_note) : Apps.LANE.equals(item.id) ? getString(R.string.lane_note)
                        : item.id.startsWith("com.google.android.youtube/") ? getString(R.string.app_note) : "");
                icon.setAlpha(used < 0 ? 1f : 0.35f);
                cell.getChildAt(1).setAlpha(used < 0 ? 1f : 0.5f);
                return cell;
            }
        });
        g.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> v, View cell, int i, long id) {
                Apps.Item item = items.get(i);
                if (nativeOnly) { if (!openNativePair(NativePairActivity.launchIntent(item.id), pane.slot)) toast(R.string.open_failed); return; }
                int used = placeOf(item.id, pane);
                if (used < 0) place(pane, item);
                else Toast.makeText(MainActivity.this, getString(R.string.taken, item.label, used + 1), Toast.LENGTH_SHORT).show();
            }
        });
        return g;
    }

    @Override public void onHostState() {
        for (PaneView p : panes) p.hostChanged();
        backFromShizuku();
        if (!helpOpen) return;
        if (host.ready()) shut(); else showHostHelp(activePane());
    }

    @Override public void onRunInPane(PaneView pane) {
        onPaneTouched(pane);
        if (pane.runInPane()) return;
        if (Build.VERSION.SDK_INT >= 32 && s.app[pane.slot] != null && !Apps.own(s.app[pane.slot]) && !Apps.surface(s.app[pane.slot])) {
            openNativePair(NativePairActivity.launchIntent(s.app[pane.slot]), pane.slot); return;
        }
        int st = host.state();
        if (st == PaneHost.STARTING) host.connect();
        // Đã thiết lập một lần thì làm thẳng bước còn thiếu, không hiện bảng hướng dẫn nữa.
        if (st == PaneHost.STOPPED && host.kept() && openShizuku()) return;
        showHostHelp(pane);
        if (st == PaneHost.ASK) host.ask();
    }

    /** Đang chờ người dùng bấm Khởi động bên Shizuku. */
    private boolean away;

    private boolean openShizuku() {
        Intent i = getPackageManager().getLaunchIntentForPackage(PaneHost.SHIZUKU);
        if (i == null) return false;
        toast(host.wake() ? R.string.host_tap : R.string.host_tap_first);
        away = true;
        hideOverlay();
        startActivity(i);
        return true;
    }

    /** Shizuku chạy rồi thì tự quay về và xin quyền luôn. Về được khi EVLauncher có quyền hiển thị trên ứng dụng khác. */
    private void backFromShizuku() {
        int st = host.state();
        if (!away || st == PaneHost.MISSING || st == PaneHost.STOPPED) return;
        away = false;
        try { startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP)); }
        catch (RuntimeException e) { /* Người dùng tự quay lại. */ }
        if (st == PaneHost.ASK) host.ask();
    }

    /** Cho biết Shizuku đang ở bước nào và nút cho đúng bước đó. */
    private void showHostHelp(final PaneView pane) {
        final int st = host.state();
        enter("host");
        LinearLayout box = panel();
        box.addView(head(R.string.host_title));
        TextView say = text(getString(new int[]{R.string.host_missing, R.string.host_stopped, R.string.host_ask,
                R.string.host_starting, R.string.host_ready}[st]), 18, t.ink);
        say.setLineSpacing(0, 1.2f);
        say.setPadding(dp(16), dp(4), dp(16), dp(12));
        box.addView(say);
        if (st == PaneHost.MISSING) link(box, R.string.host_get, new Runnable() { @Override public void run() { openStore(); } });
        if (st == PaneHost.STOPPED) link(box, R.string.host_open, new Runnable() { @Override public void run() { openShizuku(); } });
        if ((st == PaneHost.MISSING || st == PaneHost.STOPPED) && android.provider.Settings.Global.getInt(getContentResolver(), "development_settings_enabled", 0) == 0)
            link(box, R.string.host_about, new Runnable() { @Override public void run() {
                toast(R.string.host_about_tip);
                // Bản cài đặt riêng của box hay giấu mục này, nên gọi thẳng màn gốc của Android.
                for (String to : new String[]{android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS, android.provider.Settings.ACTION_SETTINGS})
                    try { startActivity(new Intent(to)); return; } catch (RuntimeException e) { /* Thử màn kế tiếp. */ }
                toast(R.string.setting_missing);
            } });
        if (st == PaneHost.MISSING || st == PaneHost.STOPPED && !host.kept()) link(box, R.string.host_dev, new Runnable() { @Override public void run() {
            try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
            catch (RuntimeException e) { toast(R.string.setting_missing); }
        } });
        if (st == PaneHost.ASK) link(box, R.string.host_allow, new Runnable() { @Override public void run() { host.ask(); } });
        if (s.app[pane.slot] != null && !Apps.own(s.app[pane.slot]) && st != PaneHost.READY)
            link(box, R.string.host_full, new Runnable() { @Override public void run() { hideOverlay(); onOpenFull(pane); } });
        link(box, R.string.close, new Runnable() { @Override public void run() { shut(); } });
        showPanel(box, 560);
        helpOpen = true;
    }

    private void openStore() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + PaneHost.SHIZUKU))); }
        catch (ActivityNotFoundException e) { toast(R.string.host_no_store); }
    }

    @Override public void onOpenApp(PaneView pane) { if (!pane.runInPane()) { if (Build.VERSION.SDK_INT >= 32) onRunInPane(pane); else onOpenFull(pane); } }

    @Override public void onOpenFull(PaneView pane) {
        android.graphics.Rect at = null;
        if (s.windows && Apps.windows(this)) {
            int[] p = new int[2];
            pane.getLocationOnScreen(p);
            at = new android.graphics.Rect(p[0], p[1], p[0] + pane.getWidth(), p[1] + pane.getHeight());
        }
        String app = s.app[pane.slot];
        BubbleService.show(this, app);
        if (!Apps.open(this, app, at)) { BubbleService.hide(this); toast(R.string.open_failed); }
        else if (bubblePrefs.on(BubblePrefs.OVER) && !BubbleService.allowed(this) && bubblePrefs.first("over"))
            Toast.makeText(getApplicationContext(), R.string.over_hint, Toast.LENGTH_LONG).show();
    }

    @Override public void onPaneTouched(PaneView pane) {
        if (nativeSplit) { select(1 - splitNativePosition()); return; }
        for (int i = 0; i < 3; i++) if (s.order[i] == pane.slot && i != active) select(i);
    }

    @Override public void onUrl(PaneView pane, String url) { s.url[pane.slot] = url; s.save(); }

    @Override public void onRatios(float[] r) { s.ratios = r; refresh(); }

    private void swap() {
        int n = LayoutMath.count(s.mode), last = s.order[n - 1];
        if (n < 2) return;
        for (int i = n - 1; i > 0; i--) s.order[i] = s.order[i - 1];
        s.order[0] = last;
        active = (active + 1) % n;
        refresh();
    }

    /** Đang tìm nơi trên bản đồ thay vì bài hát. Mặc định theo ô đang chọn. */
    private boolean place;

    private PaneView mapPane() {
        if (activePane().hasMap()) return activePane();
        for (int i = 0; i < LayoutMath.count(s.mode); i++) if (panes[s.order[i]].hasMap()) return panes[s.order[i]];
        return null;
    }

    private void showSearch() { byWheel = false; place = nativeSplit && splitNativeSelected ? nativeWebMedia : activePane().hasMap(); board(); }

    /** Ô tìm của app, có bàn phím riêng to hơn bàn phím của box. */
    private void board() {
        enter("search");
        float d = getResources().getDisplayMetrics().density;
        int free = Math.round((root.getHeight() - column.getPaddingTop() - column.getPaddingBottom()) / d);
        SearchBoard board = new SearchBoard(this, t, Math.max(34, Math.min(66, (free - 214) / 4)), voiceIntent().resolveActivity(getPackageManager()) != null, mapPane() != null, place,
                new SearchBoard.Host() {
                    @Override public void onSearch(String words) { search(words); }
                    @Override public void onVoice() { startVoice(); }
                    @Override public void onClose() { shut(); }
                    @Override public void onSwitch() { place = !place; board(); }
                });
        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0x99000000);
        click(dim, new Runnable() { @Override public void run() { shut(); } });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(column.getPaddingLeft() + dp(8), column.getPaddingTop() + dp(4), column.getPaddingRight() + dp(8), column.getPaddingBottom() + dp(8));
        dim.addView(board, lp);
        setOverlay(dim, new FrameLayout.LayoutParams(-1, -1));
    }

    private void search(String words) {
        if (words.trim().isEmpty()) return;
        Say h = Say.hear(words, place);
        boolean wheel = byWheel;
        byWheel = false;
        if (wheel && (h.what == Say.What.PLACE || h.what == Say.What.ROUTE) && activePane().hasMap()) {
            SearchBoard.remember(this, h.words, true);
            hideOverlay();
            activePane().goMap(h.words, true);
            if (!Store.routeInPane(this)) activePane().map().count();
            return;
        }
        if (h.what != Say.What.SONG) { go(h); return; }
        PaneView p = searchPane();
        if (p == null) { toast(R.string.no_room); return; }
        SearchBoard.remember(this, words, false);
        hideOverlay();
        s.youtube[p.slot] = p.search(words);
        s.save();
    }

    /** The web preference never falls back to a native Intent, even with all slots full. */
    private void go(Say h) {
        SearchBoard.remember(this, h.words, true);
        hideOverlay();
        RoutePolicy.Target target = RoutePolicy.target(h.what, Store.routeInPane(this), bubblePrefs.mapsLead());
        if (target == RoutePolicy.Target.GOOGLE && gmaps(h.words, null)) return;
        if (target == RoutePolicy.Target.WAZE && waze(h.words, null)) return;
        showInMap(h.words, null, target != RoutePolicy.Target.SEARCH);
    }

    private void showInMap(String text, String point, boolean route) {
        String destination = RoutePolicy.destination(text, point);
        if (destination == null) { toast(R.string.maps_none); return; }
        PaneView p = mapPane();
        if (nativeSplit) {
            p = panes[nativeSlot];
            if (!p.hasMap() && !p.isEmpty()) { toast(R.string.route_no_room); return; }
        } else if (p == null) {
            if (activePane().isEmpty()) p = activePane();
            for (int i=0; p==null && i<LayoutMath.count(s.mode); i++)
                if (panes[s.order[i]].isEmpty()) p = panes[s.order[i]];
        }
        if (p == null) { toast(R.string.route_no_room); return; }
        if (!p.hasMap()) onMaps(p);
        if (!p.hasMap()) return;
        if (route) p.map().preview(text, point);
        else p.goMap(destination, false);
    }

    private static final String GMAPS = "com.google.android.apps.maps";

    /** Bóng tốc độ và biển nằm trên app vừa mở, như khi mở app từ ô. */
    private void cover(String app) { BubbleService.show(this, app); }

    private boolean waze(String to, String at) {
        if (Build.VERSION.SDK_INT >= 32) {
            String pkg=WazeLink.app(this); if(pkg==null)return false;
            return openNativePair(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Say.waze(to,at))).setPackage(pkg), navSlot());
        }
        if (!WazeWake.guide(this, Say.waze(to, at))) return false;
        lead(false, false);
        return true;
    }

    /** Giao cho app Google Maps dẫn. false khi box chưa có app đó. */
    private boolean gmaps(String to, String at) {
        Intent i = to == null ? getPackageManager().getLaunchIntentForPackage(GMAPS)
                : new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Say.gmaps(to, at))).setPackage(GMAPS);
        if (i == null) return false;
        if (Build.VERSION.SDK_INT >= 32) return openNativePair(i, navSlot());
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { android.util.Log.w("EVLauncher", "mở Google Maps", e); return false; }
        boolean behind = to != null && mapsBehind();
        if (to != null) lead(true, behind);
        cover(GMAPS + "/");
        if (behind) {
            for (PaneView p : panes) if (p.hasMap()) p.map().guided(to);
            WazeWake.guideMaps(this);
        }
        return true;
    }

    private int navSlot() {
        PaneView map = mapPane();
        return map == null ? activePane().slot : map.slot;
    }
    private boolean openNativePair(Intent target) {
        return openNativePair(target, activePane().slot);
    }
    private boolean openNativePair(Intent target, int replaceSlot) {
        if (Build.VERSION.SDK_INT < 32) return false;
        if (target == null) { pick(activePane(), true); return true; }
        hideOverlay(); WazeWake.stop(); BubbleService.hide(this);
        if (!nativeSplit) { nativeReplaceSlot = replaceSlot; nativeSlot = retainedSlot(); }
        else if (nativeReplaceSlot < 0) nativeReplaceSlot = externalSlot();
        pendingNativeId = null;
        String pkg = target.getComponent() != null ? target.getComponent().getPackageName() : target.getPackage();
        nativeWebMedia = GMAPS.equals(pkg) || "vn.vietmap.live".equals(pkg) ||
                (pkg != null && (pkg.equals(WazeLink.app(this)) || pkg.startsWith("com.waze")));
        for (PaneView pane : panes) {
            if (pane.hasYouTube() && (pane.slot != nativeSlot || !nativeWebMedia)) pane.mediaKey(MediaKeys.PAUSE);
        }
        nativeLaunching = true; nativePairOpen = true;
        root.removeCallbacks(wake);
        refreshMediaPolling();
        Intent i = new Intent(target).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
        try { startActivity(i); }
        catch (RuntimeException e) {
            if (i.getDataString() != null && i.getDataString().startsWith("https://waze.com/ul?")) {
                try {
                    i.setData(android.net.Uri.parse(i.getDataString().replace("https://waze.com/ul?", "waze://?")));
                    startActivity(i);
                } catch (RuntimeException failed) { nativeLaunching = false; syncNativeMode(); return false; }
            } else { nativeLaunching = false; syncNativeMode(); return false; }
        }
        if (target.getComponent() != null && Intent.ACTION_MAIN.equals(target.getAction()) && nativeReplaceSlot != nativeSlot) {
            pendingNativeId = target.getComponent().flattenToString();
            if (nativeSplit) rememberNativeSelection();
        }
        root.removeCallbacks(nativeTimeout); root.postDelayed(nativeTimeout, 2200);
        return true;
    }

    private void showNativeChoices() {
        enter("native_choices"); LinearLayout b = panel(); b.addView(head(R.string.native_pair));
        link(b, R.string.native_web_choice, () -> pick(nativeSplit ? panes[externalSlot()] : activePane(), true));
        link(b, R.string.native_oem_choice, this::showOemPair);
        showPanel(b, 440);
    }

    private void showOemPair() {
        enter("oem_pair"); LinearLayout b = panel(); b.addView(head(R.string.native_oem_choice));
        note(b, "Chọn 2 ứng dụng bằng chức năng chia màn hình của launcher zin Carlinkit. EV giữ menu nổi; không tự ép app chia đôi.");
        if (!BubbleService.allowed(this)) {
            note(b, "Cho phép Hiển thị trên ứng dụng khác, quay lại đây rồi bấm Mở launcher zin.");
            link(b, R.string.over_allow, this::askOverlay);
        } else link(b, R.string.native_oem_open, this::startOemPair);
        link(b, R.string.native_oem_stop, () -> { stopService(new Intent(this, OemPairRailService.class)); hideOverlay(); });
        showPanel(b, 500);
    }

    private void startOemPair() {
        Intent stock = OemPairRailService.stock(this);
        if (stock == null) { Toast.makeText(this, "Không tìm thấy launcher zin Carlinkit", Toast.LENGTH_LONG).show(); return; }
        if (!OemPairRailService.start(this)) { Toast.makeText(this, "Chưa mở được menu nổi", Toast.LENGTH_LONG).show(); return; }
        hideOverlay(); WazeWake.stop(); BubbleService.hide(this);
        if (media != null) media.removeCallbacks(listen);
        if (mediaKeys != null) mediaKeys.state(0);
        for (PaneView p : panes) if (p != null && p.hasYouTube()) p.mediaKey(MediaKeys.PAUSE);
        try { startActivity(stock); }
        catch (RuntimeException e) { stopService(new Intent(this, OemPairRailService.class)); Toast.makeText(this, "Box không mở được launcher zin", Toast.LENGTH_LONG).show(); }
    }

    private void showMediaControls(){
        enter("media"); LinearLayout b=panel(); b.addView(head("Âm thanh / Nhạc"));
        b.addView(new MediaControls(this, t, key -> nativeSplit ? nativeMediaKey(key) : !nativePairOpen && tellPlayer(key)),new LinearLayout.LayoutParams(-1,-2));
        link(b, R.string.native_oem_choice, this::showOemPair);
        note(b, splitPairAudit());
        showPanel(b,500);
    }

    private String splitPairAudit() {
        String name = "com.android.launcher3.permission.MANAGE_SPLIT_PAIRS";
        StringBuilder out = new StringBuilder("API chia cặp zin (chỉ đọc):\n");
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            android.content.pm.PermissionInfo pi = pm.getPermissionInfo(name, 0);
            int base = pi.getProtection();
            String type = base == 0 ? "NORMAL" : base == 1 ? "DANGEROUS" : base == 2 ? "SIGNATURE" : base == 3 ? "SIGNATURE_OR_SYSTEM" : "OTHER(" + base + ")";
            out.append("MANAGE_SPLIT_PAIRS: ").append(type).append(" flags=0x").append(Integer.toHexString(pi.getProtectionFlags()));
            out.append("\nQuyền Launcher: ").append(checkSelfPermission(name) == android.content.pm.PackageManager.PERMISSION_GRANTED ? "GRANTED" : "DENIED");
            android.content.ComponentName a = new android.content.ComponentName("com.android.launcher3", "com.android.launcher3.apppairs.api.SplitPairLaunchActivity");
            android.content.ComponentName s = new android.content.ComponentName("com.android.launcher3", "com.android.launcher3.apppairs.api.SplitPairService");
            android.content.pm.ActivityInfo ai = pm.getActivityInfo(a, 0);
            android.content.pm.ServiceInfo si = pm.getServiceInfo(s, 0);
            out.append("\nActivity exported=").append(ai.exported).append(" permission=").append(ai.permission)
               .append("\nService exported=").append(si.exported).append(" permission=").append(si.permission);
        } catch (Exception e) { out.append("\nKhông đọc đủ API: ").append(e.getClass().getSimpleName()); }
        return out.toString();
    }

    /** Google Maps dẫn và đọc đường ở phía sau. Đang tắt hoặc thiếu quyền thì ở lại app Google Maps như cũ. */
    private boolean mapsBehind() { return bubblePrefs.mapsBack() && BubbleService.allowed(this); }

    /** App nào vừa nhận dẫn thì bóng theo app đó, và ô bản đồ web về trang trơn. keep: cũng Google Maps vẽ nên giữ đường. */
    private void lead(boolean maps, boolean keep) {
        bubblePrefs.mapsLead(maps);
        if (!keep) for (PaneView p : panes) p.plainMap();
        runBubbles();
    }

    @Override public void onGuide(String to, String at, int by) {
        // Both the launcher's footer and the web page's Start/intent callback arrive here.
        if (Store.routeInPane(this)) {
            showInMap(to, at, true);
            return;
        }
        boolean maps = by == MapsView.GMAPS || bubblePrefs.mapsLead();
        if (!(maps ? gmaps(to, at) : waze(to, at))) toast(maps ? R.string.no_gmaps : R.string.no_waze);
        // Xác nhận bằng vô lăng rồi thì trả nút ‹ › lại cho nhạc.
        else if (by == MapsView.WHEEL) for (int i = 0; i < LayoutMath.count(s.mode); i++) if (panes[s.order[i]].hasYouTube()) { select(i); break; }
    }

    /** Vừa bấm › ›: nơi sắp nói sẽ được vẽ đường rồi đếm 5 giây tự đi. */
    private boolean byWheel;
    private boolean front;

    private final MediaKeys.Pilot pilot = new MediaKeys.Pilot() {
        @Override public boolean on() { return !nativePairOpen && front && overlay == null && activePane().hasMap(); }
        @Override public boolean counting() { return activePane().hasMap() && activePane().map().counting(); }
        @Override public void tap(String key) {
            MapsView m = activePane().map();
            if (MediaKeys.VOICE.equals(key)) { echo("› ›  " + getString(R.string.place_say)); voiceSearch(); byWheel = true; }
            else if (m.counting()) {
                if (MediaKeys.NEXT.equals(key)) { echo("›  " + getString(R.string.maps_now)); m.leave(); }
                else { m.stopCount(); echo("‹  " + getString(R.string.maps_stay)); }
            } else if (MediaKeys.NEXT.equals(key)) { m.show(); echo("›  " + getString(R.string.maps_show)); }
            else { m.hide(); echo("‹  " + getString(R.string.maps_hide)); }
        }
        @Override public boolean hold(long ms) {
            MapsView m = activePane().map();
            m.stopCount();
            if (m.dest() == null) { echo(getString(R.string.maps_hold_none)); return true; }
            if (ms >= MediaKeys.HOLD) { m.leave(); return true; }
            int left = (int) Math.ceil((MediaKeys.HOLD - ms) / 1000f);
            if (left != holdLeft) { holdLeft = left; echo(getString(Store.routeInPane(MainActivity.this) ? R.string.route_hold : R.string.maps_hold, left)); }
            return false;
        }
        private int holdLeft;
    };

    /** Ưu tiên ô đang có YouTube, sau đó tới ô trống. Không đè lên app đã chọn. */
    private PaneView searchPane() {
        PaneView p = activePane();
        if (p.hasYouTube()) return p;
        int n = LayoutMath.count(s.mode);
        for (int i = 0; i < n; i++) if (panes[s.order[i]].hasYouTube()) return panes[s.order[i]];
        if (p.isEmpty()) return p;
        for (int i = 0; i < n; i++) if (panes[s.order[i]].isEmpty()) return panes[s.order[i]];
        return null;
    }

    private Intent voiceIntent() {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(place ? R.string.place_say : R.string.search_hint));
    }

    /** Từ nút giọng nói: nói tên bài là tìm luôn. Box không có bộ nhận giọng nói thì mở ô gõ chữ. */
    private void voiceSearch() {
        byWheel = false;
        place = activePane().hasMap();
        if (voiceIntent().resolveActivity(getPackageManager()) != null) { hideOverlay(); startVoice(); }
        else { showSearch(); toast(R.string.voice_failed); }
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); fromVoiceKey(i); }

    /** Box mở EVLauncher bằng nút giọng nói, khi người dùng chọn EVLauncher làm app nhận nút đó. */
    private void fromVoiceKey(Intent i) {
        String what = i == null ? null : i.getAction();
        if (!Intent.ACTION_VOICE_COMMAND.equals(what) && !Intent.ACTION_ASSIST.equals(what)) return;
        i.setAction(Intent.ACTION_MAIN);
        root.post(new Runnable() { @Override public void run() { if (!isFinishing()) voiceSearch(); } });
    }

    /** Mỗi xe, mỗi box gửi một mã nút khác nhau, nên cho người lái chạm nút trên hình rồi bấm nút thật. */
    private void showKeys() {
        if (mediaKeys == null) return;
        enter("wheel");
        LinearLayout box = panel();
        box.addView(head(R.string.wheel));
        box.addView(new WheelPage(this, t, mediaKeys, getResources().getDisplayMetrics().widthPixels >= dp(780), new WheelPage.Host() {
            @Override public boolean tell(String action) { return tellPlayer(action); }
            @Override public void onClose() { shut(); }
        }));
        showPanel(box, 780);
    }

    /** Chụp trang này là biết nút nào tới box, tới lúc nào và app đã làm gì. */
    private void showKeyLog() {
        if (mediaKeys == null) return;
        enter("keylog");
        LinearLayout box = panel();
        box.addView(head(R.string.keylog));
        note(box, R.string.keylog_hint);
        final TextView all = text("", 15, t.ink);
        all.setPadding(dp(16), dp(4), dp(16), dp(12));
        all.setLineSpacing(dp(3), 1);
        final Runnable fill = new Runnable() { @Override public void run() {
            String v = mediaKeys == null ? "" : mediaKeys.log();
            all.setText(v.isEmpty() ? getString(R.string.keylog_empty) : v);
        } };
        all.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { if (mediaKeys != null) mediaKeys.logged = fill; fill.run(); }
            @Override public void onViewDetachedFromWindow(View v) { if (mediaKeys != null && mediaKeys.logged == fill) mediaKeys.logged = null; }
        });
        go(box, R.string.keylog_clear, null, new Runnable() { @Override public void run() { if (mediaKeys != null) mediaKeys.clearLog(); fill.run(); } });
        box.addView(all);
        showPanel(box, 780);
    }

    private void startVoice() {
        try { startActivityForResult(voiceIntent(), ASK_VOICE); }
        catch (ActivityNotFoundException | SecurityException e) { toast(R.string.voice_failed); }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (widgets != null && widgets.result(code, result)) return;
        if (code == ASK_WAZE) { Drive.get(this).retryWaze(); return; }
        if (code != ASK_VOICE) return;
        if (result == RESULT_CANCELED) { byWheel = false; return; }
        java.util.ArrayList<String> heard = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (result == RESULT_OK && heard != null && !heard.isEmpty()) search(heard.get(0)); else toast(R.string.voice_failed);
    }

    @Override public void onMicRequest(PermissionRequest r) {
        if (micRequest != null) micRequest.deny();
        micRequest = r;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) answerMic(true);
        else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK_MIC);
    }

    @Override public void onMicCanceled(PermissionRequest r) { if (micRequest == r) micRequest = null; }

    private void answerMic(boolean ok) {
        PermissionRequest r = micRequest;
        micRequest = null;
        if (r == null) return;
        if (ok) r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE}); else r.deny();
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == ASK_PLACE) { Drive.get(this).listen(); return; }
        if (code != ASK_MIC) return;
        boolean ok = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        answerMic(ok);
        if (!ok) toast(R.string.mic_denied);
    }

    private void showLayouts() {
        enter(LAYOUTS);
        LinearLayout box = panel();
        if (nativeSplit) {
            box.addView(head(R.string.layout));
            note(box, "Đang chia màn hình Android: kéo vạch giữa để chỉnh tỷ lệ, bấm đúp để đổi bên. Kéo tới mép app native để trở về giao diện gốc và chọn bố cục 1–3 ô.");
            link(box, R.string.close, () -> hideOverlay());
            showPanel(box, 440); return;
        }
        TextView title = text(getString(R.string.layout), 22, t.ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(8), dp(6), dp(8), dp(10));
        box.addView(title);
        LinearLayout line = null;
        for (int i = 0; i < MODE_NAME.length; i++) {
            final int mode = i;
            boolean on = s.mode == i;
            if (i % 3 == 0) box.addView(line = new LinearLayout(this));
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(12), dp(12), dp(12), dp(8));
            tile.setBackground(shape(on ? t.accent : t.bg, 12));
            tile.setSelected(on);
            tile.addView(new PaneMap(this, i, LayoutMath.defaults(), -1, t, on ? t.accent : t.bg, t.pane, null),
                    new LinearLayout.LayoutParams(-1, dp(64)));
            TextView n = text(getString(MODE_NAME[i]), 16, on ? t.onAccent : t.ink);
            n.setGravity(Gravity.CENTER);
            n.setPadding(0, dp(8), 0, 0);
            tile.addView(n);
            click(tile, new Runnable() { @Override public void run() { s.mode = mode; hideOverlay(); refresh(); } });
            tile(line, tile);
        }
        // Ô cuối của lưới là lệnh đảo vị trí.
        LinearLayout turn = new LinearLayout(this);
        if (s.mode != LayoutMath.SINGLE) {
            turn.setOrientation(LinearLayout.VERTICAL);
            turn.setGravity(Gravity.CENTER);
            ImageView i = new ImageView(this);
            i.setImageResource(R.drawable.ic_turn);
            i.setColorFilter(t.accent);
            turn.addView(i, new LinearLayout.LayoutParams(dp(40), dp(40)));
            TextView n = text(getString(R.string.swap), 16, t.ink);
            n.setGravity(Gravity.CENTER);
            n.setPadding(0, dp(8), 0, 0);
            turn.addView(n);
            click(turn, new Runnable() { @Override public void run() { hideOverlay(); swap(); } });
        }
        tile(line, turn);
        final Runnable again = new Runnable() { @Override public void run() { showLayouts(); } };
        flag(box, R.string.over_panes, BubblePrefs.PANES, again);
        link(box, R.string.bubbles_manage, new Runnable() { @Override public void run() { showBubbles(); } });
        showPanel(box, 520);
    }

    private void tile(LinearLayout line, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(120), 1);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        line.addView(v, lp);
    }

    private void showSettings() {
        enter(SET);
        LinearLayout box = panel();
        box.addView(head(R.string.settings));
        group(box, R.string.group_look);
        swatches(box);
        choice(box, R.string.size, new int[]{R.string.size_0, R.string.size_1, R.string.size_2}, s.size, new Pick() {
            @Override public void on(int n) {
                if (n == s.size) return;
                s.size = n;
                s.save();
                recreate();
            }
        });
        choice(box, R.string.margin, new int[]{R.string.margin_0, R.string.margin_1, R.string.margin_2, R.string.margin_3},
                s.margin, new Pick() { @Override public void on(int n) { s.margin = n; reopenSettings(); } });
        choice(box, R.string.grip, new int[]{R.string.grip_0, R.string.grip_1, R.string.grip_2, R.string.grip_3},
                s.grip, new Pick() { @Override public void on(int n) { s.grip = n; reopenSettings(); } });
        boolean two = getResources().getDisplayMetrics().widthPixels >= dp(600);
        LinearLayout a = pair(box, two), b = two ? pair(box, true) : a;
        toggle(a, R.string.rail_right, s.railRight, new Runnable() { @Override public void run() { s.railRight = !s.railRight; } });
        toggle(a, R.string.round, s.round, new Runnable() { @Override public void run() { s.round = !s.round; } });
        toggle(b, R.string.show_date, s.date, new Runnable() { @Override public void run() { s.date = !s.date; } });
        toggle(b, R.string.full, s.full, new Runnable() { @Override public void run() { s.full = !s.full; } });
        group(box, R.string.group_work);
        boolean inPane = Store.routeInPane(this);
        toggle(box, R.string.route_in_pane, inPane, () -> {
            boolean next = !Store.routeInPane(this);
            Store.put(this, Store.ROUTE_IN_PANE, next);
            if (next) { root.removeCallbacks(wake); WazeWake.stop(); }
            for (PaneView p : panes) if (p.hasMap()) p.map().policyChanged();
        });
        note(box, inPane ? R.string.route_preview_note : R.string.route_native_note);
        if (!inPane) {
            choice(box, R.string.lead, new int[]{R.string.lead_0, R.string.lead_1}, bubblePrefs.mapsLead() ? 1 : 0, new Pick() {
                @Override public void on(int n) { bubblePrefs.mapsLead(n == 1); runBubbles(); reopenSettings(); } });
            note(box, bubblePrefs.mapsLead() ? R.string.lead_note_1 : R.string.lead_note_0);
            if (bubblePrefs.mapsLead()) {
                toggle(box, R.string.maps_back, bubblePrefs.mapsBack(), new Runnable() { @Override public void run() { bubblePrefs.mapsBack(!bubblePrefs.mapsBack()); } });
                note(box, R.string.maps_back_note);
                if (bubblePrefs.mapsBack() && !BubbleService.allowed(this)) link(box, R.string.over_allow, new Runnable() { @Override public void run() { askOverlay(); } });
            }
        }
        toggle(box, R.string.keep_music, Store.flag(this, Store.KEEP, true), new Runnable() { @Override public void run() {
            Store.put(MainActivity.this, Store.KEEP, !Store.flag(MainActivity.this, Store.KEEP, true)); } });
        note(box, R.string.keep_music_note);
        toggle(box, R.string.auto_next, Store.flag(this, Store.NEXT, true), new Runnable() { @Override public void run() {
            Store.put(MainActivity.this, Store.NEXT, !Store.flag(MainActivity.this, Store.NEXT, true));
            for (PaneView p : panes) p.refreshKeys();
        } });
        go(box, R.string.bubbles, getString(R.string.bubbles_hint), new Runnable() { @Override public void run() { showBubbles(); } });
        go(box, R.string.wheel, getString(R.string.wheel_hint), new Runnable() { @Override public void run() { showKeys(); } });
        go(box, R.string.keylog, getString(R.string.keylog_row), new Runnable() { @Override public void run() { showKeyLog(); } });
        go(box, R.string.host_title, getString(host.ready() ? R.string.host_on : R.string.host_off), new Runnable() { @Override public void run() { showHostHelp(activePane()); } });
        if (Apps.windows(this))
            toggle(box, R.string.windows, s.windows, new Runnable() { @Override public void run() { s.windows = !s.windows; } });
        group(box, R.string.group_screen);
        go(box, R.string.rest, null, new Runnable() { @Override public void run() { showRest(); } });
        go(box, R.string.exit, null, new Runnable() { @Override public void run() { leave(); } });
        TextView info = text(deviceInfo(), 15, t.quiet);
        info.setPadding(dp(16), dp(12), dp(16), dp(12));
        box.addView(info);
        showPanel(box, 600);
    }

    private void group(LinearLayout box, int name) {
        TextView v = text(getString(name), 14, t.quiet);
        v.setPadding(dp(16), dp(12), dp(16), dp(2));
        box.addView(v);
    }

    /** Hàng chứa hai công tắc cạnh nhau; màn hẹp thì xếp dọc. */
    private LinearLayout pair(LinearLayout box, boolean two) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(two ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        box.addView(l);
        return l;
    }

    /** Dòng mở sang mục khác. */
    private void go(LinearLayout box, int name, String small, Runnable run) {
        LinearLayout row = new LinearLayout(this), words = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(4), dp(12), dp(4));
        row.setMinimumHeight(dp(56));
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(getString(name), 18, t.ink));
        if (small != null) words.addView(text(small, 14, t.quiet));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView i = new ImageView(this);
        i.setImageResource(R.drawable.ic_next);
        i.setColorFilter(t.quiet);
        row.addView(i, new LinearLayout.LayoutParams(dp(22), dp(22)));
        row.setBackground(new Ui(this, t).touch(0, 12));
        click(row, run);
        box.addView(row);
    }

    private static final int[] PAINT = {R.string.theme_0, R.string.theme_1, R.string.theme_2, R.string.theme_3, R.string.theme_4, R.string.theme_5};

    /** Sáu ô màu tròn cho nền và cột điều khiển. */
    private void swatches(LinearLayout box) {
        LinearLayout row = new LinearLayout(this), words = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(4), dp(8), dp(4));
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(getString(R.string.theme), 18, t.ink));
        words.addView(text(getString(PAINT[s.theme]), 14, t.quiet));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        for (int i = 0; i < Theme.ALL.length; i++) {
            final int n = i;
            boolean on = s.theme == i;
            GradientDrawable ring = shape(0, 23), dot = shape(Theme.ALL[i].bg, 18);
            if (on) ring.setStroke(dp(3), t.accent);
            dot.setStroke(dp(1), Ui.mix(t.ink, t.pane, .35f));
            android.graphics.drawable.LayerDrawable both = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{ring, dot});
            both.setLayerInset(1, dp(6), dp(6), dp(6), dp(6));
            View v = new View(this);
            v.setBackground(both);
            v.setSelected(on);
            v.setContentDescription(getString(R.string.theme_name, getString(PAINT[i])));
            click(v, new Runnable() { @Override public void run() { s.theme = n; reopenSettings(); } });
            row.addView(v, new LinearLayout.LayoutParams(dp(46), dp(46)));
        }
        box.addView(row);
    }

    private void link(LinearLayout box, int name, Runnable run) {
        TextView v = text(getString(name), 18, t.accent);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(16), 0, dp(16), 0);
        click(v, run);
        box.addView(v, new LinearLayout.LayoutParams(-1, dp(56)));
    }

    /** Công tắc của bong bóng: có tác dụng ngay. */
    private void flag(LinearLayout box, int name, final String key, final Runnable after) {
        android.widget.Switch sw = toggleRow(box, name, bubblePrefs.on(key));
        click(sw, new Runnable() { @Override public void run() {
            bubblePrefs.set(key, !bubblePrefs.on(key));
            runBubbles();
            after.run();
        } });
    }

    private void note(LinearLayout box, int words) { note(box, getString(words)); }

    private void note(LinearLayout box, String words) {
        TextView n = text(words, 14, t.quiet);
        n.setPadding(dp(16), 0, dp(90), dp(8));
        box.addView(n);
    }

    /** Mỗi nguồn một biểu tượng, bấm biểu tượng nào thì chỉ hiện cài đặt của nguồn đó. */
    private static final String ALL = "all";
    private static final String[] TABS = {ALL, BubblePrefs.WAZE, BubblePrefs.GF, BubblePrefs.LANE, BubblePrefs.XADAS};
    private static final int[] TAB_NAMES = {R.string.tab_all, R.string.tab_wz, R.string.tab_gf, R.string.tab_lane, R.string.tab_xadas},
            TAB_COLORS = {0, 0xFF157A9C, 0xFF1F5FA8, 0xFF1F7A4D, 0xFF6B3FA0}, USES = {0, R.string.use_wz, R.string.use_gf, R.string.use_lane, R.string.use_xadas};
    private String tab = ALL;

    private void showBubbles() {
        enter(BUBBLES);
        LinearLayout box = panel(), row = new LinearLayout(this);
        box.addView(head(R.string.bubbles));
        int at = 0;
        for (int i = 0; i < TABS.length; i++) {
            final String k = TABS[i];
            boolean on = k.equals(tab);
            if (on) at = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setSelected(on);
            cell.setContentDescription(getString(R.string.tab_name, getString(TAB_NAMES[i])));
            cell.setBackground(new Ui(this, t).touch(on ? Ui.mix(t.accent, t.pane, .18f) : 0, 14));
            FrameLayout face = new FrameLayout(this);
            View inner;
            if (i == 0) {
                ImageView v = new ImageView(this);
                v.setImageResource(R.drawable.ic_bubble);
                v.setColorFilter(t.ink);
                v.setPadding(dp(9), dp(9), dp(9), dp(9));
                inner = v;
            } else {
                TextView v = text(getString(TAB_NAMES[i]).substring(0, 1), 21, Color.WHITE);
                v.setTypeface(Typeface.DEFAULT_BOLD);
                v.setGravity(Gravity.CENTER);
                inner = v;
            }
            inner.setBackground(shape(i == 0 ? t.bg : TAB_COLORS[i], 13));
            face.addView(inner, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER));
            if (i > 0 && bubblePrefs.using(k)) {
                View dot = new View(this);
                GradientDrawable g = shape(0xFF4BE08F, 7);
                g.setStroke(dp(2), t.pane);
                dot.setBackground(g);
                face.addView(dot, new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.TOP | Gravity.END));
            }
            cell.addView(face, new LinearLayout.LayoutParams(dp(54), dp(52)));
            TextView name = text(getString(TAB_NAMES[i]), 14, on ? t.ink : t.quiet);
            name.setGravity(Gravity.CENTER);
            cell.addView(name);
            click(cell, new Runnable() { @Override public void run() { tab = k; if (sheet != null) sheet.scrollTo(0, 0); showBubbles(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(82), 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            row.addView(cell, lp);
        }
        box.addView(row);
        View line = new View(this);
        line.setBackgroundColor(Ui.mix(t.quiet, t.pane, .25f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
        lp.setMargins(dp(8), dp(8), dp(8), dp(6));
        box.addView(line, lp);
        if (at == 0) commonTab(box);
        else {
            use(box, TABS[at], USES[at], getString(TAB_NAMES[at == 1 ? 2 : at == 2 ? 1 : at == 3 ? 4 : 3]));
            if (bubblePrefs.using(tab)) {
                if (at == 1) wazeTab(box); else if (at == 2) gofaTab(box); else if (at == 3) laneTab(box); else xadasTab(box);
            }
        }
        showPanel(box, 560, 580);
    }

    private final Runnable bubblesAgain = new Runnable() { @Override public void run() { showBubbles(); } };

    /** Công tắc của cả một nguồn. Bật nguồn này thì nguồn kia cùng loại tự tắt. */
    private void use(LinearLayout box, final String key, int name, String other) {
        final boolean on = bubblePrefs.using(key);
        LinearLayout row = new LinearLayout(this), words = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(6), dp(8), dp(6));
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(getString(name), 18, t.ink));
        words.addView(text(on ? getString(R.string.use_other_off, other) : bubblePrefs.using(BubblePrefs.other(key)) ? getString(R.string.use_other_goes, other) : getString(R.string.use_none), 14, t.quiet));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.Switch sw = paint(new android.widget.Switch(this), on);
        sw.setClickable(false);
        sw.setFocusable(false);
        sw.setPadding(0, 0, dp(8), 0);
        row.addView(sw);
        row.setBackground(new Ui(this, t).touch(Ui.mix(t.accent, t.pane, .12f), 14));
        click(row, new Runnable() { @Override public void run() {
            bubblePrefs.use(key, !on);
            Drive.get(MainActivity.this).sources();
            runBubbles();
            showBubbles();
        } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(6));
        box.addView(row, lp);
    }

    private void commonTab(LinearLayout box) {
        flag(box, R.string.over_panes, BubblePrefs.PANES, bubblesAgain);
        flag(box, R.string.over_apps, BubblePrefs.OVER, new Runnable() { @Override public void run() {
            if (bubblePrefs.on(BubblePrefs.OVER) && !BubbleService.allowed(MainActivity.this)) askOverlay();
            showBubbles();
        } });
        if (!BubbleService.allowed(this)) {
            note(box, R.string.over_need);
            link(box, R.string.over_allow, new Runnable() { @Override public void run() { askOverlay(); } });
        }
        flag(box, R.string.src_speed, BubblePrefs.SPEED, bubblesAgain);
        flag(box, R.string.src_air, BubblePrefs.AIR, bubblesAgain);
        if (!Drive.allowed(this)) {
            note(box, R.string.place_need);
            link(box, R.string.place_allow, new Runnable() { @Override public void run() { askPlace(); } });
        }
        flag(box, R.string.auto_hide, BubblePrefs.AUTO, bubblesAgain);
        go(box, R.string.bubble_size, getString(R.string.sizes_now, bubblePrefs.size(BubblePrefs.SIZE_SPEED), bubblePrefs.size(BubblePrefs.SIZE_REST)),
                new Runnable() { @Override public void run() { showSizes(); } });
        link(box, R.string.places_reset, new Runnable() { @Override public void run() { bubblePrefs.resetPlaces(); bubbles.bubbles.seat(true); toast(R.string.places_done); } });
    }

    private void wazeTab(LinearLayout box) {
        int waze = WazeLink.provider(this) == null ? WazeLink.MISSING : Math.max(WazeLink.WAITING, Drive.get(this).waze.state);
        note(box, waze == WazeLink.MISSING ? R.string.waze_missing : waze == WazeLink.LIVE ? R.string.waze_live
                : waze == WazeLink.NEED_ACCESS ? R.string.waze_need : R.string.waze_wait);
        if (waze == WazeLink.NEED_ACCESS || waze == WazeLink.WAITING) link(box, R.string.waze_allow, new Runnable() { @Override public void run() { askWaze(); } });
        flag(box, R.string.src_signs, BubblePrefs.WAZE, bubblesAgain);
        flag(box, R.string.src_nav, BubblePrefs.NAV, bubblesAgain);
        flag(box, R.string.src_eta, BubblePrefs.ETA, bubblesAgain);
        note(box, bubblePrefs.mapsLead() ? R.string.nav_maps : R.string.nav_idle);
        if (waze == WazeLink.MISSING) return;
        if (Store.routeInPane(this)) { note(box, R.string.route_no_wake); return; }
        flag(box, R.string.wake, BubblePrefs.WAKE, bubblesAgain);
        note(box, BubbleService.allowed(this) ? R.string.wake_note : R.string.wake_need);
        if (WazeWake.result != 0) note(box, WazeWake.result);
        link(box, R.string.wake_try, new Runnable() { @Override public void run() { hideOverlay(); WazeWake.start(MainActivity.this); } });
    }

    private void gofaTab(LinearLayout box) {
        final GofaLink g = Drive.get(this).gofa;
        note(box, GofaLink.words(g.state));
        if (g.state == GofaLink.NO_GOFA || g.state == GofaLink.NO_HELPER) { note(box, R.string.gofa_how); return; }
        link(box, R.string.gofa_open, new Runnable() { @Override public void run() {
            Intent i = getPackageManager().getLaunchIntentForPackage(GofaLink.HELPER);
            if (i != null) startActivity(i);
        } });
        flag(box, R.string.src_signs, BubblePrefs.GF, bubblesAgain);
        note(box, R.string.gofa_only);
        note(box, R.string.gofa_read);
        if (g.lines.isEmpty()) note(box, R.string.gofa_empty);
        for (String x : g.lines) note(box, x);
        link(box, R.string.gofa_again, bubblesAgain);
    }

    private void laneTab(LinearLayout box) {
        note(box, LaneView.help(this, Drive.get(this).lane));
        flag(box, R.string.src_lane, BubblePrefs.LANE, bubblesAgain);
        link(box, LaneLink.code(this).isEmpty() ? R.string.lane_enter : R.string.lane_change, new Runnable() { @Override public void run() { onLaneCode(); } });
    }

    private void xadasTab(LinearLayout box) {
        int st = Drive.get(this).xadas.state;
        note(box, new int[]{R.string.xadas_missing, R.string.xadas_wait, R.string.xadas_need, R.string.xadas_off, R.string.xadas_old, R.string.xadas_live}[st]);
        final Intent open = XadasLink.access(this);
        if (st != XadasLink.MISSING && st != XadasLink.LIVE && open != null) link(box, R.string.xadas_open, new Runnable() { @Override public void run() {
            try { startActivity(open); } catch (RuntimeException e) { toast(R.string.open_failed); }
        } });
        flag(box, R.string.src_xadas, BubblePrefs.XADAS, bubblesAgain);
        note(box, R.string.xadas_note);
    }

    /** Chỉnh cỡ bằng thanh trượt. Hình xem trước dùng đúng bong bóng thật, đúng cỡ sẽ hiện trên màn. */
    private void showSizes() {
        enter("sizes");
        final LinearLayout box = panel();
        box.addView(head(R.string.bubble_size));
        final FrameLayout show = new FrameLayout(this);
        GradientDrawable road = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2D7FAB, 0xFF24414D});
        road.setCornerRadius(dp(16));
        show.setBackground(road);
        show.setContentDescription(getString(R.string.size_preview));
        box.addView(show, new LinearLayout.LayoutParams(-1, dp(308)));
        final Runnable draw = new Runnable() { @Override public void run() { preview(show); bubbles.bubbles.sync(); } };
        slide(box, R.string.size_speed, BubblePrefs.SIZE_SPEED, draw);
        slide(box, R.string.size_rest, BubblePrefs.SIZE_REST, draw);
        link(box, R.string.size_reset, new Runnable() { @Override public void run() {
            bubblePrefs.size(BubblePrefs.SIZE_SPEED, 100);
            bubblePrefs.size(BubblePrefs.SIZE_REST, 100);
            bubbles.bubbles.sync();
            showSizes();
        } });
        preview(show);
        showPanel(box, 620);
    }

    private void preview(FrameLayout show) {
        show.removeAllViews();
        String[] all = {BubbleView.SPEED, BubbleView.SIGN, BubbleView.AIR, BubbleView.ETA};
        int[] at = {Gravity.START | Gravity.TOP, Gravity.END | Gravity.TOP, Gravity.END | Gravity.CENTER_VERTICAL, Gravity.END | Gravity.BOTTOM};
        for (int i = 0; i < all.length; i++) {
            BubbleView b = new BubbleView(this, all[i], bubblePrefs.zoom(all[i], layout.getHeight(), getResources().getDisplayMetrics().density));
            b.sample();
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, at[i]);
            lp.setMargins(dp(12), dp(8), dp(12), dp(8));
            show.addView(b, lp);
        }
    }

    private void slide(LinearLayout box, int name, final String key, final Runnable draw) {
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(16), dp(8), dp(16), 0);
        line.addView(text(getString(name), 18, t.ink), new LinearLayout.LayoutParams(0, -2, 1));
        final TextView now = text(bubblePrefs.size(key) + "%", 18, t.ink);
        now.setTypeface(Typeface.DEFAULT_BOLD);
        line.addView(now);
        box.addView(line);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax((BubblePrefs.LARGEST - BubblePrefs.SMALLEST) / 5);
        bar.setProgress((bubblePrefs.size(key) - BubblePrefs.SMALLEST) / 5);
        bar.setContentDescription(getString(name));
        bar.setProgressTintList(ColorStateList.valueOf(t.accent));
        GradientDrawable knob = new GradientDrawable();
        knob.setShape(GradientDrawable.OVAL);
        knob.setColor(t.accent);
        knob.setSize(dp(32), dp(32));
        bar.setThumb(knob);
        bar.setSplitTrack(false);
        bar.setPadding(dp(16), 0, dp(16), 0);
        bar.setThumbOffset(dp(16));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int v, boolean byUser) {
                int size = BubblePrefs.SMALLEST + v * 5;
                bubblePrefs.size(key, size);
                now.setText(size + "%");
                draw.run();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) { }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
        box.addView(bar, lp);
    }

    /** Mã 6 số hiện trên LANE ở điện thoại. Bàn số vẽ sẵn, không cần bàn phím của box. */
    @Override public void onKeys() { bubbles.bubbles.seat(true); }

    private void onLaneCode() {
        enter("code");
        LinearLayout box = panel();
        box.addView(head(R.string.lane_enter));
        TextView how = text(getString(R.string.lane_how), 16, t.quiet);
        how.setPadding(dp(8), 0, dp(8), dp(8));
        box.addView(how);
        final StringBuilder code = new StringBuilder();
        final TextView shown = text(dots(code), 34, t.ink);
        shown.setTypeface(Typeface.MONOSPACE);
        shown.setGravity(Gravity.CENTER);
        box.addView(shown, new LinearLayout.LayoutParams(-1, dp(60)));
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫"};
        LinearLayout line = null;
        for (int i = 0; i < keys.length; i++) {
            if (i % 3 == 0) box.addView(line = new LinearLayout(this));
            final String k = keys[i];
            TextView b = text(k, 24, t.ink);
            b.setGravity(Gravity.CENTER);
            if (!k.isEmpty()) {
                b.setBackground(shape(t.bg, 14));
                if (i == 11) b.setContentDescription(getString(R.string.lane_erase));
                click(b, new Runnable() { @Override public void run() {
                    if (!Character.isDigit(k.charAt(0))) { if (code.length() > 0) code.setLength(code.length() - 1); }
                    else if (code.length() < 6) code.append(k);
                    shown.setText(dots(code));
                    if (code.length() < 6) return;
                    Drive.get(MainActivity.this).pairLane(code.toString());
                    shut();
                } });
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(60), 1);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(b, lp);
        }
        showPanel(box, 400);
    }

    private static String dots(StringBuilder code) {
        StringBuilder b = new StringBuilder(code);
        while (b.length() < 6) b.append('·');
        return b.insert(3, ' ').toString();
    }

    private void runBubbles() {
        if (!started || nativeSplit || !bubblePrefs.on(BubblePrefs.PANES)) bubbles.bubbles.stop();
        else if (bubbles.bubbles.running()) bubbles.bubbles.sync();
        else bubbles.bubbles.start();
    }

    private boolean started;

    private void askPlace() {
        // Đã từ chối hẳn thì hệ thống không hỏi nữa, phải vào phần quyền của app.
        if (bubblePrefs.first("place") || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION))
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, ASK_PLACE);
        else openSetting(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
    }

    private void askOverlay() { openSetting(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION); }

    private void openSetting(String action) {
        try { startActivity(new Intent(action, android.net.Uri.parse("package:" + getPackageName()))); }
        catch (RuntimeException e) { toast(R.string.setting_missing); }
    }

    private void askWaze() {
        java.util.List<String> all = WazeLink.hosts(this);
        if (all.size() < 2) { openWazeAccess(); return; }
        // Máy có hai bản Waze Mod: để người lái chọn, mỗi bản cấp phép riêng.
        enter("which");
        LinearLayout box = panel();
        box.addView(head(R.string.waze_which));
        for (final String p : all) {
            TextView v = text(p.equals("com.waze") ? "Waze Mod" : p.equals("com.chisadin.wazemod") ? "Waze Mod Dual" : p, 20, t.accent);
            v.setPadding(dp(16), dp(16), dp(16), dp(16));
            v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) {
                bubblePrefs.wazeHost(p);
                shut();
                openWazeAccess();
            } });
            box.addView(v);
        }
        showPanel(box, 420);
    }

    private void openWazeAccess() {
        Intent i = WazeLink.access(this);
        try { if (i != null) startActivityForResult(i, ASK_WAZE); else toast(R.string.waze_missing); }
        catch (RuntimeException e) { toast(R.string.waze_failed); }
    }

    private interface Pick { void on(int n); }

    /** Thanh chọn mảnh: nhìn thấp nhưng vùng chạm vẫn cao đủ ngón tay. */
    private void choice(LinearLayout box, int name, int[] names, int selected, final Pick pick) {
        LinearLayout row = new LinearLayout(this), bar = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(1), dp(8), dp(1));
        row.addView(text(getString(name), 18, t.ink), new LinearLayout.LayoutParams(0, -2, 1));
        bar.setBackground(new android.graphics.drawable.InsetDrawable(shape(Ui.mix(t.quiet, t.pane, .2f), 12), 0, dp(5), 0, dp(5)));
        bar.setPadding(dp(3), 0, dp(3), 0);
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            boolean on = selected == i;
            TextView b = text(getString(names[i]), 16, on ? t.onAccent : t.ink);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setBackground(new android.graphics.drawable.InsetDrawable(shape(on ? t.accent : 0, 9), 0, dp(8), 0, dp(8)));
            b.setPadding(dp(13), 0, dp(13), 0);
            b.setSelected(on);
            click(b, new Runnable() { @Override public void run() { pick.on(n); } });
            bar.addView(b, new LinearLayout.LayoutParams(-2, dp(50)));
        }
        row.addView(bar);
        box.addView(row);
    }

    private String deviceInfo() {
        PackageInfo web = null;
        try { web = WebView.getCurrentWebViewPackage(); } catch (RuntimeException e) { /* Máy không có WebView. */ }
        int system = getApplicationContext().getResources().getConfiguration().densityDpi;
        return getString(R.string.info, root.getWidth(), root.getHeight(), system, usedDpi,
                Build.MANUFACTURER + " " + Build.MODEL, Build.VERSION.RELEASE,
                web == null ? getString(R.string.info_none) : web.versionName,
                Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : Build.HARDWARE,
                getString(Apps.windows(this) ? R.string.yes : R.string.no));
    }

    private void reopenSettings() { refresh(); showSettings(); }

    private void toggle(LinearLayout box, int name, boolean on, final Runnable change) {
        click(toggleRow(box, name, on), new Runnable() { @Override public void run() { change.run(); reopenSettings(); } });
    }

    private android.widget.Switch toggleRow(LinearLayout box, int name, boolean on) {
        android.widget.Switch sw = paint(new android.widget.Switch(this), on);
        sw.setText(name);
        sw.setTextSize(18);
        sw.setTextColor(t.ink);
        sw.setPadding(dp(16), 0, dp(16), 0);
        boolean side = box.getOrientation() == LinearLayout.HORIZONTAL;
        box.addView(sw, new LinearLayout.LayoutParams(side ? 0 : -1, dp(52), side ? 1 : 0));
        return sw;
    }

    private android.widget.Switch paint(android.widget.Switch sw, boolean on) {
        sw.setChecked(on);
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{t.accent, t.quiet}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{t.accent, t.quiet}));
        return sw;
    }

    /** Màn nghỉ: nền đen, giờ nhỏ ở góc dưới để không chói khi chạy đêm. */
    private void showRest() {
        enter("rest");
        FrameLayout rest = new FrameLayout(this);
        rest.setBackgroundColor(Color.BLACK);
        rest.setContentDescription(getString(R.string.rest_exit));
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.BOTTOM);
        TextClock h = clockText("HH:mm", 44, (t.light ? 0xFF3DBE8B : t.accent) & 0x00FFFFFF | 0x99000000, true);
        c.addView(h);
        TextClock d = clockText("EEEE, d MMMM", 18, 0x80FFFFFF, false);
        d.setPadding(dp(16), 0, 0, dp(8));
        c.addView(d);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        lp.setMargins(dp(32), dp(32), dp(32), dp(28));
        rest.addView(c, lp);
        click(rest, new Runnable() { @Override public void run() { hideOverlay(); } });
        setOverlay(rest, new FrameLayout.LayoutParams(-1, -1));
    }

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(10), dp(10), dp(10));
        return box;
    }

    /** Bảng nào mở từ bảng nào: đóng mục con thì quay lại đúng mục đã bấm vào nó, đúng chỗ đang cuộn. */
    private final java.util.ArrayList<String> trail = new java.util.ArrayList<>();
    private final java.util.HashMap<String, Integer> scrolls = new java.util.HashMap<>();
    private String page;
    private ScrollView sheet;
    private static final String SET = "set", BUBBLES = "bubbles", LAYOUTS = "layouts";

    /** Gọi ở đầu mỗi bảng, trước khi dựng. */
    private void enter(String kind) {
        if (overlay == null) { trail.clear(); scrolls.clear(); }
        else {
            scrolls.put(page, sheet == null ? 0 : sheet.getScrollY());
            if (!kind.equals(page)) {
                int i = trail.indexOf(kind);
                if (i < 0) trail.add(page); else while (trail.size() > i) trail.remove(trail.size() - 1);
            }
        }
        page = kind;
    }

    /** Đóng bảng đang mở: về bảng đã mở ra nó, hết thì về màn chính. */
    private boolean shut() {
        if (overlay == null) return false;
        String up = trail.isEmpty() ? "" : trail.get(trail.size() - 1);
        switch (up) {
            case SET: showSettings(); return true;
            case BUBBLES: showBubbles(); return true;
            case LAYOUTS: showLayouts(); return true;
            default: return hideOverlay();
        }
    }

    private void showPanel(View content, int widthDp) { showPanel(content, widthDp, 0); }

    /** highDp khác 0 thì bảng giữ một chiều cao, để không nhảy khi đổi nội dung. */
    private void showPanel(View content, int widthDp, int highDp) {
        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0x99000000);
        click(dim, new Runnable() { @Override public void run() { shut(); } });
        final ScrollView scroll = new ScrollView(this);
        scroll.setBackground(shape(t.pane, 20));
        scroll.setClickable(true);
        scroll.addView(content);
        final int back = scrolls.containsKey(page) ? scrolls.remove(page) : 0;
        if (back > 0) scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int a, int b, int c, int d, int e, int f, int g, int h) {
                scroll.removeOnLayoutChangeListener(this);
                scroll.scrollTo(0, back);
            }
        });
        int w = Math.min(dp(widthDp), getResources().getDisplayMetrics().widthPixels - dp(32));
        // Bảng mở ra từ cột điều khiển nếu còn đủ chỗ.
        int room = getResources().getDisplayMetrics().widthPixels - column.getPaddingLeft() - column.getPaddingRight() - w;
        int side = dp(RAIL + 28) <= room ? dp(RAIL + 12) : Math.max(0, room / 2);
        int most = root.getHeight() - column.getPaddingTop() - column.getPaddingBottom() - dp(24);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, highDp == 0 || most <= 0 ? -2 : Math.min(dp(highDp), most), Gravity.CENTER_VERTICAL | (s.railRight ? Gravity.END : Gravity.START));
        lp.setMargins(s.railRight ? 0 : column.getPaddingLeft() + side, column.getPaddingTop() + dp(12),
                s.railRight ? column.getPaddingRight() + side : 0, column.getPaddingBottom() + dp(12));
        dim.addView(scroll, lp);
        setOverlay(dim, new FrameLayout.LayoutParams(-1, -1));
        sheet = scroll;
    }

    private void setOverlay(View v, FrameLayout.LayoutParams lp) {
        // Đang mở bảng khác thì không tự đi sau lưng người lái.
        for (PaneView p : panes) if (p.hasMap()) p.map().stopCount();
        drop(); overlay = v; root.addView(v, lp);
        for (PaneView p : panes) p.surfacePanelHidden(true); }

    private void drop() {
        helpOpen = false;
        sheet = null;
        if (overlay != null) root.removeView(overlay);
        overlay = null;
    }

    private boolean hideOverlay() {
        boolean open = overlay != null;
        drop();
        trail.clear();
        scrolls.clear();
        page = null;
        for (PaneView p : panes) p.surfacePanelHidden(false);
        return open;
    }

    private LinearLayout head(int title) { return head(getString(title)); }

    /** Tên bảng và nút đóng. */
    private LinearLayout head(String title) {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), 0, 0, 0);
        TextView v = text(title, 22, t.ink);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(button(R.drawable.ic_close, R.string.close, new Runnable() { @Override public void run() { shut(); } }));
        return head;
    }

    private ImageView button(int icon, int name, Runnable run) {
        ImageView b = new ImageView(this);
        b.setImageResource(icon);
        b.setColorFilter(t.ink);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setContentDescription(getString(name));
        b.setTooltipText(getString(name));
        b.setBackground(ripple());
        click(b, run);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(60), dp(56));
        b.setLayoutParams(lp);
        return b;
    }

    private static void click(View v, final Runnable run) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { run.run(); } });
    }

    private RippleDrawable ripple() {
        return new RippleDrawable(ColorStateList.valueOf(t.light ? 0x22000000 : 0x33FFFFFF), null, shape(Color.WHITE, 28));
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String v, int sp, int color) {
        TextView x = new TextView(this);
        x.setText(v);
        x.setTextSize(sp);
        x.setTextColor(color);
        return x;
    }

    private TextClock clockText(String format, int sp, int color, boolean bold) {
        TextClock c = new TextClock(this);
        c.setFormat24Hour(format);
        c.setFormat12Hour(format);
        c.setGravity(Gravity.CENTER);
        c.setTextSize(sp);
        c.setTextColor(color);
        if (bold) c.setTypeface(Typeface.DEFAULT_BOLD);
        return c;
    }

    private void toast(int res) { Toast.makeText(this, res, Toast.LENGTH_SHORT).show(); }

    private void systemBars() {
        getWindow().setStatusBarColor(t.bg);
        getWindow().setNavigationBarColor(t.bg);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(t.light ? light : 0, light);
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (s.full && !nativeSplit) c.hide(WindowInsets.Type.systemBars()); else c.show(WindowInsets.Type.systemBars());
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            if (t.light) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            if (s.full) f |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            root.setSystemUiVisibility(f);
        }
    }

    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus && root != null) { syncNativeMode(); systemBars(); if (nativeControls != null) nativeControls.refresh(); } }
    @Override protected void onStart() {
        super.onStart();
        if (widgets != null) widgets.start();
        started = true;
        watchNativePosition();
        BubbleService.hide(this);
        root.removeCallbacks(wake);
        if (!nativePairOpen && !Store.routeInPane(this)) root.postDelayed(wake, WazeWake.WAIT);
        if (bubblePrefs.on(BubblePrefs.PANES) && !Drive.allowed(this) && !bubblePrefs.asked("place")) askPlace();
        runBubbles();
        WazeWake.stop();
    }
    /** Vào EVLauncher mà Waze Mod chưa có số liệu thì mở nó lên một lần rồi tự quay về. */
    private final Runnable wake = new Runnable() { @Override public void run() {
        if (!started || nativePairOpen || Store.routeInPane(MainActivity.this) || isFinishing() || !WazeWake.needed(MainActivity.this)) return;
        // Đang mở bảng hay đang hỏi quyền thì để lát nữa.
        if (overlay != null || !hasWindowFocus()) { root.postDelayed(this, WazeWake.WAIT); return; }
        if (!BubbleService.allowed(MainActivity.this)) {
            WazeWake.result = R.string.wake_blocked;
            if (!wakeAsked) { wakeAsked = true; askWake(); }
            return;
        }
        // Waze đang chạy sẵn trong một ô thì không đụng tới.
        String p = WazeLink.provider(MainActivity.this);
        WazeWake.result = R.string.wake_ready;
        for (PaneView v : panes) if (v.isHosted() && s.app[v.slot] != null && s.app[v.slot].startsWith(p + "/")) return;
        Toast.makeText(getApplicationContext(), R.string.wake_now, Toast.LENGTH_LONG).show();
        WazeWake.start(MainActivity.this);
    } };

    /** Hỏi một lần mỗi lượt chạy, vì thiếu quyền này thì Waze mở lên sẽ không tự quay về được. */
    private boolean wakeAsked;

    private void askWake() {
        enter("wake");
        LinearLayout box = panel();
        TextView title = text(getString(R.string.wake), 22, t.ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(16), dp(8), dp(16), dp(4));
        box.addView(title);
        note(box, R.string.wake_ask);
        link(box, R.string.over_allow, new Runnable() { @Override public void run() { hideOverlay(); askOverlay(); } });
        link(box, R.string.wake_once, new Runnable() { @Override public void run() { hideOverlay(); WazeWake.start(MainActivity.this); } });
        link(box, R.string.wake_never, new Runnable() { @Override public void run() { bubblePrefs.set(BubblePrefs.WAKE, false); hideOverlay(); } });
        link(box, R.string.close, new Runnable() { @Override public void run() { hideOverlay(); } });
        showPanel(box, 560);
    }

    @Override protected void onStop() { if (widgets != null) widgets.stop(); if (root != null) { root.removeCallbacks(wake); root.removeCallbacks(nativePositionWatch); started = false; for (PaneView p : panes) p.setResumed(false); runBubbles(); } if (nativePairOpen) { if (media != null) media.removeCallbacks(listen); if (mediaKeys != null) mediaKeys.state(0); } super.onStop(); }
    @Override protected void onResume() {
        super.onResume();
        front = true;
        syncNativeMode();
    }
    @Override protected void onPause() {
        front = false;
        // Nhạc còn chạy phía sau thì vẫn nhận nút vô lăng.
        boolean keep = !isFinishing() && (nativeWebSession() && started || !nativePairOpen && Store.flag(this, Store.KEEP, true) && mediaKeys != null && mediaKeys.playing());
        if (media != null && !keep) media.removeCallbacks(listen);
        for (PaneView p : panes) p.setResumed(started && (nativeSplit || nativeLaunching) && p.slot == nativeSlot);
        if (mediaKeys != null && !keep) mediaKeys.state(0);
        super.onPause();
    }

    private View media;
    private MediaKeys mediaKeys;
    private PaneView player;

    private void startMediaKeys() {
        media = root;
        mediaKeys = new MediaKeys(this, new MediaKeys.Target() { @Override public boolean onMediaKey(String key) {
            if (MediaKeys.VOICE.equals(key)) { voiceSearch(); return true; }
            if (MediaKeys.FIND.equals(key)) { showSearch(); return true; }
            if (MediaKeys.PANE.equals(key)) { select((active + 1) % LayoutMath.count(s.mode)); return true; }
            return tellPlayer(key);
        } });
        mediaKeys.pilot = pilot;
        mediaKeys.echo = new MediaKeys.Echo() { @Override public void onPress(String button, boolean two, final String done) {
            root.removeCallbacks(check);
            String sign = MediaKeys.NEXT.equals(button) ? "›" : MediaKeys.PREV.equals(button) ? "‹" : "";
            if (two) sign += " " + sign;
            if (done.isEmpty()) { echo(sign); return; }
            if (mediaKeys.real() <= 0) { echo(sign + "  " + getString(R.string.wheel_idle)); return; }
            did = (sign + "  " + getString(WheelPage.name(done))).trim();
            echo(did);
            want = MediaKeys.PAUSE.equals(done) ? 1 : MediaKeys.PLAY.equals(done) ? 2 : 0;
            if (want != 0) root.postDelayed(check, 1500);
        } };
    }

    private Toast pressed;
    private String did;
    private int want;

    private void echo(String words) {
        if (pressed != null) pressed.cancel();
        pressed = Toast.makeText(this, words, Toast.LENGTH_SHORT);
        pressed.show();
    }

    /** Bấm rồi mà video không theo thì nói ra, đừng im lặng. */
    private final Runnable check = new Runnable() { @Override public void run() {
        if (player == null) return;
        final int to = want;
        player.playing(new android.webkit.ValueCallback<Integer>() { @Override public void onReceiveValue(Integer v) {
            if (isDestroyed() || mediaKeys == null) return;
            mediaKeys.log(getString(R.string.log_after, getString(v == 2 ? R.string.log_on : v == 1 ? R.string.log_off : R.string.log_none)));
            if (v > 0 && v != to) echo(did + ". " + getString(R.string.wheel_deaf));
        } });
    } };

    /** Ô đang phát trước, rồi tới ô đang chọn, rồi ô YouTube nào cũng được. */
    private boolean tellPlayer(String key) {
        if (nativePairOpen) return nativeMediaKey(key);
        if (player != null && player.mediaKey(key) || activePane().mediaKey(key)) return true;
        for (PaneView p : panes) if (p.mediaKey(key)) return true;
        return false;
    }

    /** Hỏi các ô YouTube mỗi 2 giây để Android biết ô nào đang phát mà chuyển nút vô lăng tới. */
    private final Runnable listen = new Runnable() { @Override public void run() {
        if (isDestroyed() || mediaKeys == null) return;
        if (nativePairOpen) {
            if (!started || !nativeWebSession()) { mediaKeys.state(0); return; }
            final PaneView retained = panes[nativeSlot];
            retained.playing(v -> {
                if (isDestroyed() || mediaKeys == null || !started || !nativeWebSession() || retained != panes[nativeSlot]) return;
                player = retained;
                mediaKeys.state(v);
                if (v > 0) mediaKeys.title(retained.title());
            });
            media.removeCallbacks(this); media.postDelayed(this, 2000);
            return;
        }
        final int[] best = {0}, left = {panes.length};
        for (final PaneView p : panes) p.playing(new android.webkit.ValueCallback<Integer>() { @Override public void onReceiveValue(Integer v) {
            if (v > best[0]) { best[0] = v; if (v == 2 || player == null || !player.hasYouTube()) player = p; }
            if (--left[0] != 0 || mediaKeys == null || isDestroyed() || nativePairOpen) return;
            mediaKeys.state(best[0]);
            if (best[0] > 0 && player != null) mediaKeys.title(player.title());
        } });
        media.removeCallbacks(this);
        media.postDelayed(this, 2000);
    } };

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (nativePairOpen && !nativeWebSession()) {
            if (mediaKeys != null) mediaKeys.saw(e, R.string.log_screen);
            return super.dispatchKeyEvent(e);
        }
        // YouTube web đang dừng thì để Android tự chọn, có thể app nhạc khác đang phát.
        // Nút OK chỉ dừng/phát khi không mở bảng nào, để vẫn chọn được mục trong bảng.
        boolean mine = mediaKeys != null && (mediaKeys.learning() || mediaKeys.playing() || mediaKeys.resting() || mediaKeys.extra(MediaKeys.id(e)) || mediaKeys.steers(e))
                && (overlay == null || mediaKeys.learning() || e.getKeyCode() != android.view.KeyEvent.KEYCODE_DPAD_CENTER);
        if (mediaKeys != null) {
            mediaKeys.saw(e, R.string.log_screen);
            if (!mine && e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && MediaKeys.name(e.getKeyCode()) != null) mediaKeys.log(getString(R.string.log_not_mine, mediaKeys.page()));
        }
        return mine && mediaKeys.key(e) || super.dispatchKeyEvent(e);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (widgets != null) widgets.save(state);
        state.putInt("nativeReplaceSlot", nativeReplaceSlot);
        state.putBoolean("nativeWebMedia", nativeWebMedia);
        state.putBoolean("splitNativeSelected", splitNativeSelected);
    }
    @Override protected void onDestroy() {
        if (root != null) { root.removeCallbacks(nativeTimeout); root.removeCallbacks(nativePositionWatch); }
        if (media != null) media.removeCallbacks(listen);
        if (host != null) { host.unwatch(this); for (PaneView p : panes) p.closeContent(); }
        if (mediaKeys != null) { mediaKeys.release(); mediaKeys = null; }
        if (widgets != null) widgets.close(isFinishing());
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (shut() || activePane().goBack()) return;
        super.onBackPressed();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
