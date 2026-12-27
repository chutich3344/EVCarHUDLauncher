package com.evcar.launcher.v34;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.io.FileInputStream;
import java.util.Locale;

// EVLauncher v3.4 — giao diện Dashboard full màn (WebView) + cầu nối dữ liệu thật.
// Phần 1: tốc độ GPS thật, RAM thật, nhiệt độ CPU (nếu đọc được). Chưa có nguồn thì để trống ('—'),
// KHÔNG hiện số mẫu. Biển báo/cảnh báo Waze và thời tiết sẽ nối ở bước sau.
public class MainActivity extends Activity {

    private WebView web;
    private boolean pageReady = false;
    private final Handler ui = new Handler(Looper.getMainLooper());

    // Giá trị sống mới nhất
    private Double speedKmh = null;   // từ GPS
    private String coords = null;

    private LocationManager lm;
    private final LocationListener loc = new LocationListener() {
        @Override public void onLocationChanged(Location l) {
            if (l.hasSpeed()) speedKmh = (double) (l.getSpeed() * 3.6f);
            coords = String.format(Locale.US, "%.4f°, %.4f°", l.getLatitude(), l.getLongitude());
            push();
        }
        @Override public void onProviderDisabled(String p) {}
        @Override public void onProviderEnabled(String p) {}
        @Override public void onStatusChanged(String p, int s, Bundle e) {}
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setTextZoom(100);
        web.setBackgroundColor(0xFF000000);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { pageReady = true; push(); }
        });
        web.loadUrl("file:///android_asset/home.html");
        setContentView(web);

        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
        startLocation();
        ui.postDelayed(tick, 1500);
    }

    private void startLocation() {
        try {
            lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return;
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, loc);
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1000, 0, loc);
        } catch (SecurityException ignored) {}
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        startLocation();
    }

    // Vòng lặp cập nhật RAM + nhiệt độ CPU mỗi 2s
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            push();
            ui.postDelayed(this, 2000);
        }
    };

    private void push() {
        if (!pageReady || web == null) return;
        double[] ram = readRam();          // [usedG, totalG] hoặc null bên trong
        Double cpu = readCpuTemp();
        StringBuilder j = new StringBuilder("{");
        j.append("\"speed\":").append(speedKmh == null ? "null" : String.format(Locale.US, "%.0f", speedKmh));
        j.append(",\"cpuTemp\":").append(cpu == null ? "null" : String.format(Locale.US, "%.1f", cpu));
        j.append(",\"ramUsedG\":").append(ram == null ? "null" : String.format(Locale.US, "%.1f", ram[0]));
        j.append(",\"ramTotalG\":").append(ram == null ? "null" : String.format(Locale.US, "%.1f", ram[1]));
        j.append(",\"coords\":").append(coords == null ? "null" : "\"" + coords + "\"");
        j.append("}");
        final String json = j.toString();
        web.evaluateJavascript("window.EVLiveUpdate && window.EVLiveUpdate(" + json + ")", null);
    }

    private double[] readRam() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            double totalG = mi.totalMem / 1.0e9;
            double usedG = (mi.totalMem - mi.availMem) / 1.0e9;
            return new double[]{usedG, totalG};
        } catch (Exception e) { return null; }
    }

    // Đọc nhiệt độ CPU từ thermal zone (nhiều ROM chặn, khi đó trả null → hiện '—').
    private Double readCpuTemp() {
        for (int i = 0; i < 20; i++) {
            File f = new File("/sys/class/thermal/thermal_zone" + i + "/temp");
            if (!f.exists()) continue;
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[16];
                int n = in.read(buf);
                if (n <= 0) continue;
                String raw = new String(buf, 0, n).trim();
                double v = Double.parseDouble(raw);
                if (v > 1000) v /= 1000.0;   // milli-°C
                if (v >= 20 && v <= 120) return v;
            } catch (Exception ignored) {}
        }
        return null;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        try { if (lm != null) lm.removeUpdates(loc); } catch (Exception ignored) {}
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
