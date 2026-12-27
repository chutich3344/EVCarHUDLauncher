package com.evcar.launcher;

import android.app.Activity;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.Arrays;

/** Giữ widget của app khác. Chưa thêm xong thì ô cũ còn nguyên. */
final class WidgetShelf {
    interface Commit { boolean put(int slot, String id); }
    private static final int HOST = 3801, BIND = 3802, SETUP = 3803;
    private static final String PREFIX = "widget:";
    private final Activity owner;
    private final Commit commit;
    private AppWidgetHost host;
    private AppWidgetManager manager;
    private int pending = -1, target = -1;
    private String component;
    private boolean listening;

    static boolean external(String key) { return key != null && key.startsWith(PREFIX); }
    static int number(String key) {
        if (external(key)) try { return Integer.parseInt(key.substring(PREFIX.length())); }
        catch (NumberFormatException ignored) {}
        return -1;
    }

    WidgetShelf(Activity activity, Bundle state, String[] slots, Commit commit) {
        owner = activity;
        this.commit = commit;
        if (state != null) {
            pending = state.getInt("binding.id", -1);
            target = state.getInt("binding.slot", -1);
            component = state.getString("binding.component");
        }
        try {
            manager = AppWidgetManager.getInstance(owner);
            host = new AppWidgetHost(owner, HOST);
            // Trả lại các số bị bỏ dở, giữ số của ô đang ẩn và ô đang chờ.
            for (int id : host.getAppWidgetIds())
                if (id != pending && !Arrays.asList(slots).contains(PREFIX + id)) delete(id);
        } catch (RuntimeException ignored) { /* Có box bỏ hẳn dịch vụ widget. */ }
    }

    void save(Bundle out) {
        out.putInt("binding.id", pending);
        out.putInt("binding.slot", target);
        out.putString("binding.component", component);
    }
    void start() {
        if (host != null && !listening) try { host.startListening(); listening = true; }
        catch (RuntimeException ignored) {}
    }
    void stop() {
        if (listening) try { host.stopListening(); }
        catch (RuntimeException ignored) {} finally { listening = false; }
    }
    void close(boolean finishing) { stop(); if (finishing) reset(true); }
    private void delete(int id) {
        if (host != null && id > 0) try { host.deleteAppWidgetId(id); }
        catch (RuntimeException ignored) {}
    }
    void release(String key) { delete(number(key)); }
    private void reset(boolean discard) {
        if (discard) delete(pending);
        pending = target = -1;
        component = null;
    }
    private void unavailable() {
        reset(true);
        Toast.makeText(owner, R.string.widget_refused, Toast.LENGTH_LONG).show();
    }

    void begin(int slot, AppWidgetProviderInfo info) {
        if (host == null || manager == null) { unavailable(); return; }
        reset(true);
        try {
            target = slot;
            component = info.provider.flattenToString();
            pending = host.allocateAppWidgetId();
            if (pending <= 0) { unavailable(); return; }
            if (manager.bindAppWidgetIdIfAllowed(pending, info.provider)) {
                result(BIND, Activity.RESULT_OK);
            } else {
                Intent request = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
                owner.startActivityForResult(request, BIND);
            }
        } catch (RuntimeException e) { unavailable(); }
    }
    boolean result(int code, int result) {
        if (code != BIND && code != SETUP) return false;
        if (result != Activity.RESULT_OK || pending <= 0 || target < 0 || target > 2) {
            reset(true); return true;
        }
        try {
            AppWidgetProviderInfo info = manager.getAppWidgetInfo(pending);
            if (info == null || !info.provider.flattenToString().equals(component)) { unavailable(); return true; }
            if (code == BIND && info.configure != null) {
                host.startAppWidgetConfigureActivityForResult(owner, pending, 0, SETUP, null);
            } else if (commit.put(target, PREFIX + pending)) {
                reset(false);
            } else unavailable();
        } catch (RuntimeException e) { unavailable(); }
        return true;
    }
    View view(String key, Theme theme, Runnable retry) {
        int id = number(key);
        try {
            AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
            if (info != null) {
                final AppWidgetHostView v = host.createView(owner, id, info);
                v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View x, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                        if (r <= l || b <= t || (r - l == or - ol && b - t == ob - ot)) return;
                        float density = x.getResources().getDisplayMetrics().density;
                        int w = Math.round((r - l) / density), h = Math.round((b - t) / density);
                        try { v.updateAppWidgetSize(null, w, h, w, h); } catch (RuntimeException ignored) { /* Widget không nhận cỡ. */ }
                    }
                });
                return v;
            }
        } catch (RuntimeException ignored) {}
        TextView error = new Ui(owner,theme).text(owner.getString(R.string.widget_gone), 16, theme.ink);
        error.setGravity(Gravity.CENTER);
        Ui.click(error, retry);
        return error;
    }
}
