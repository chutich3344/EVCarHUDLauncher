package com.evcar.launcher;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/** Dữ liệu thật cho bong bóng: tốc độ từ GPS, thời tiết từ Open-Meteo, biển báo từ Waze Mod. Không có thì để trống. */
final class Drive implements LocationListener, WazeLink.Host, LaneLink.Host, XadasLink.Host, GofaLink.Host {
    interface Watcher { void onDrive(); }

    private static Drive one;
    static Drive get(Context c) { if (one == null) one = new Drive(c.getApplicationContext()); return one; }

    static final class Air { JSONObject daily; int temp, code, humidity, wind, aqi = -1; float pm = -1; }

    private static final long FRESH = 4000, WEATHER_EVERY = 15 * 60_000L, RETRY = 2 * 60_000L;
    private final Context c;
    private final LocationManager gps;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Watcher> watchers = new ArrayList<>();
    final WazeLink waze;
    final LaneLink lane;
    final XadasLink xadas;
    final GofaLink gofa;
    private final BubblePrefs prefs;
    Air air;
    boolean airFailed;
    private Location place;
    private float speed = -1;
    private long speedAt, airNext;
    private double airLat, airLon;
    private boolean busy, listening;

    private Drive(Context c) {
        this.c = c;
        gps = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        waze = new WazeLink(c, this);
        lane = new LaneLink(c, this);
        xadas = new XadasLink(c, this);
        gofa = new GofaLink(c, this);
        prefs = new BubblePrefs(c);
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    void watch(Watcher w) {
        if (watchers.contains(w)) return;
        watchers.add(w);
        listen();
        sources();
        main.removeCallbacks(tick);
        main.post(tick);
    }

    void unwatch(Watcher w) {
        if (!watchers.remove(w) || !watchers.isEmpty()) return;
        main.removeCallbacks(tick);
        waze.stop();
        lane.stop();
        xadas.stop();
        gofa.stop();
        if (listening) gps.removeUpdates(this);
        listening = false;
        speed = -1;
    }

    /** Gọi lại sau khi vừa được cấp quyền. */
    void listen() {
        if (listening || watchers.isEmpty() || gps == null || !allowed(c)) return;
        try {
            List<String> all = gps.getAllProviders();
            for (String p : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER}) {
                if (!all.contains(p)) continue;
                Location last = gps.getLastKnownLocation(p);
                if (last != null && (place == null || last.getTime() > place.getTime())) place = last;
                gps.requestLocationUpdates(p, LocationManager.GPS_PROVIDER.equals(p) ? 1000 : 30_000, 0, this, Looper.getMainLooper());
                listening = true;
            }
        } catch (SecurityException e) { listening = false; }
    }

    /** Chỉ nối với nguồn đang được chọn, nguồn kia ngắt hẳn. Ô LANE vẫn cần đường nối tới điện thoại nên LANE không ngắt. */
    void sources() {
        if (watchers.isEmpty()) return;
        lane.start();
        if (prefs.using(BubblePrefs.WAZE)) waze.start(); else waze.stop();
        if (prefs.using(BubblePrefs.GF)) gofa.start(); else gofa.stop();
        if (prefs.using(BubblePrefs.XADAS)) xadas.start(); else xadas.stop();
        tell();
    }

    /** Giới hạn tốc độ từ nguồn đang chọn, 0 là chưa có. */
    int limit() { return prefs.shows(BubblePrefs.WAZE) ? waze.limit : prefs.shows(BubblePrefs.GF) ? gofa.limit : 0; }

    boolean signs() { return prefs.shows(BubblePrefs.WAZE) && !waze.signs.isEmpty(); }

    /** Khoảng cách và cảnh báo từ LANE hoặc xADAS, null khi không có gì để hiện. */
    LaneLink.State guard() {
        // Ô LANE đang hiện đã có đủ hình và cảnh báo.
        if (prefs.shows(BubblePrefs.LANE)) return lane.live() && !lane.watched() ? lane.now : null;
        return prefs.shows(BubblePrefs.XADAS) ? xadas.now : null;
    }

    void retryWaze() { if (!watchers.isEmpty() && prefs.using(BubblePrefs.WAZE)) { waze.stop(); waze.start(); tell(); } }

    /** Lưu mã ghép rồi nối luôn. */
    void pairLane(String code) { lane.setCode(code); if (!watchers.isEmpty()) lane.start(); tell(); }

    /** Chỗ đang đứng, dạng "vĩ độ,kinh độ". null khi chưa biết. */
    String at() { return place == null ? null : String.format(Locale.US, "%.6f,%.6f", place.getLatitude(), place.getLongitude()); }

    boolean hasPlace() { return place != null; }

    /** km/h theo Waze Mod khi đang nối, không thì theo GPS của box, không nữa thì -1. */
    int speed() {
        int w = waze.freshSpeed(), v = w >= 0 ? w : gpsSpeed();
        return v;
    }

    boolean speedByWaze() { return waze.state == WazeLink.LIVE && waze.speed >= 0 && (waze.freshSpeed() >= 0); }

    int gpsSpeed() { return speed < 0 || SystemClock.elapsedRealtime() - speedAt > FRESH ? -1 : Math.round(speed); }

    @Override public void onLocationChanged(Location l) {
        place = l;
        // Vị trí từ mạng không có tốc độ dùng được.
        if (LocationManager.GPS_PROVIDER.equals(l.getProvider()) && l.hasSpeed()) {
            float v = l.getSpeed() * 3.6f;
            speed = v < 2 ? 0 : v;
            speedAt = l.getElapsedRealtimeNanos() / 1000000L;
        }
        tell();
    }
    @Override public void onStatusChanged(String p, int s, Bundle b) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
    @Override public void onWaze() { tell(); }
    @Override public void onLane() { tell(); }
    @Override public void onXadas() { tell(); }
    @Override public void onGofa() { tell(); }

    private void tell() { for (Watcher w : new ArrayList<>(watchers)) w.onDrive(); }

    private final Runnable tick = new Runnable() { @Override public void run() {
        weather();
        if (prefs.using(BubblePrefs.WAZE)) waze.check();
        if (prefs.using(BubblePrefs.XADAS)) xadas.check();
        if (prefs.using(BubblePrefs.GF)) gofa.check();
        tell();
        main.postDelayed(this, 1000);
    } };

    private void weather() {
        if (busy || place == null || !new BubblePrefs(c).on(BubblePrefs.AIR)) return;
        // Làm tròn khoảng 5 km: đủ cho thời tiết và không gửi vị trí chính xác của xe.
        final double lat = Math.round(place.getLatitude() * 20) / 20.0, lon = Math.round(place.getLongitude() * 20) / 20.0;
        long now = SystemClock.elapsedRealtime();
        if (now < airNext && lat == airLat && lon == airLon) return;
        if (now < airNext - WEATHER_EVERY + 60_000L) return;
        busy = true;
        airLat = lat; airLon = lon;
        new Thread("weather") { @Override public void run() {
            Air got = null;
            try { got = load(lat, lon); } catch (Exception e) { android.util.Log.w("EVLauncher", "thời tiết", e); }
            final Air a = got;
            main.post(new Runnable() { @Override public void run() {
                busy = false;
                airFailed = a == null;
                air = a;
                airNext = SystemClock.elapsedRealtime() + (a != null ? WEATHER_EVERY : RETRY);
                tell();
            } });
        } }.start();
    }

    private static Air load(double lat, double lon) throws Exception {
        String at = String.format(Locale.US, "latitude=%.2f&longitude=%.2f", lat, lon);
        Air a = weather(fetch("https://api.open-meteo.com/v1/forecast?" + at
                + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"));
        // Thiếu số không khí vẫn hiện được nhiệt độ.
        try { quality(a, fetch("https://air-quality-api.open-meteo.com/v1/air-quality?" + at + "&current=us_aqi,pm2_5")); }
        catch (Exception e) { android.util.Log.w("EVLauncher", "không khí", e); }
        return a;
    }

    static Air weather(String json) throws Exception {
        JSONObject n = new JSONObject(json).getJSONObject("current");
        Air a = new Air(); a.daily = new JSONObject(json).optJSONObject("daily");
        a.temp = (int) Math.round(n.getDouble("temperature_2m"));
        a.code = n.optInt("weather_code", -1);
        a.humidity = n.optInt("relative_humidity_2m", -1);
        a.wind = (int) Math.round(n.optDouble("wind_speed_10m", -1));
        return a;
    }

    static void quality(Air a, String json) throws Exception {
        JSONObject n = new JSONObject(json).getJSONObject("current");
        a.aqi = n.isNull("us_aqi") ? -1 : (int) Math.round(n.getDouble("us_aqi"));
        a.pm = n.isNull("pm2_5") ? -1 : (float) n.getDouble("pm2_5");
    }

    private static String fetch(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        try {
            if (h.getResponseCode() != 200) throw new java.io.IOException("HTTP " + h.getResponseCode());
            InputStream in = h.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0 && out.size() < 200_000; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally { h.disconnect(); }
    }

    /** Mã thời tiết của WMO. */
    static int sky(int code) {
        if (code == 0) return R.string.sky_clear;
        if (code == 1 || code == 2) return R.string.sky_part;
        if (code == 3) return R.string.sky_cloud;
        if (code == 45 || code == 48) return R.string.sky_fog;
        if (code >= 95) return R.string.sky_storm;
        if (code >= 51 && code <= 57) return R.string.sky_drizzle;
        if (code >= 61 && code <= 82) return R.string.sky_rain;
        return R.string.sky_unknown;
    }

    static int quality(int aqi) {
        return aqi <= 50 ? R.string.aqi_good : aqi <= 100 ? R.string.aqi_fair : aqi <= 150 ? R.string.aqi_poor
                : aqi <= 200 ? R.string.aqi_bad : R.string.aqi_worst;
    }

    static int qualityColor(int aqi) {
        return aqi <= 50 ? 0xFF4BC07A : aqi <= 100 ? 0xFFE9C73B : aqi <= 150 ? 0xFFF0912B : aqi <= 200 ? 0xFFE5534B : 0xFFB277D8;
    }
}
