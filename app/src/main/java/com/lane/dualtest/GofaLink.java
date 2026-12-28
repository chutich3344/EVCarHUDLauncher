package com.lane.dualtest;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;

public final class GofaLink {
    public interface Host { void onGofa(); }

    public static final int NO_GOFA = 0, NO_HELPER = 1, NEED_ACCESS = 2, LISTENING = 3, LIVE = 4;
    public static final String GOFA = "com.gofa.mobile";
    public static final String HELPER = "com.evcar.launcher.gf";
    private static final Uri AT = Uri.parse("content://" + HELPER);

    private final Context c;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    public int state = NO_GOFA;
    public int limit = 0;
    public List<String> lines = new ArrayList<>();
    private boolean on, busy;

    public GofaLink(Context c, Host host) {
        this.c = c.getApplicationContext();
        this.host = host;
    }

    public static boolean isInstalled(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; }
        catch (Exception e) { return false; }
    }

    public static String stateLabel(int st) {
        switch (st) {
            case NO_GOFA: return "Chưa cài GOFA";
            case NO_HELPER: return "Chưa cài app phụ EVLauncher GF";
            case NEED_ACCESS: return "Cần cấp quyền trong EVLauncher GF";
            case LISTENING: return "Đang lắng nghe GOFA...";
            case LIVE: return "GOFA đang hoạt động";
            default: return "Chờ dữ liệu GOFA";
        }
    }

    public void start() { on = true; check(); }
    public void stop() { on = false; limit = 0; lines = new ArrayList<>(); }

    public void check() {
        if (!on || busy) return;
        if (!isInstalled(c, HELPER)) { take(isInstalled(c, GOFA) ? NO_HELPER : NO_GOFA, null); return; }
        busy = true;
        new Thread(() -> {
            Bundle got = null;
            try { got = c.getContentResolver().call(AT, "now", null, null); } catch (RuntimeException ignored) { }
            final Bundle b = got;
            main.post(() -> {
                busy = false;
                if (on) {
                    int next = (b == null || !b.getBoolean("access")) ? NEED_ACCESS : (b.getInt("limit") > 0 ? LIVE : LISTENING);
                    take(next, b);
                }
            });
        }, "gofa-poll").start();
    }

    private void take(int nextState, Bundle b) {
        int v = b == null ? 0 : b.getInt("limit");
        ArrayList<String> l = b == null ? null : b.getStringArrayList("lines");
        if (l == null) l = new ArrayList<>();
        boolean same = nextState == this.state && v == limit && l.equals(lines);
        this.state = nextState;
        limit = (v >= 5 && v <= 120 && nextState == LIVE) ? v : 0;
        lines = l;
        if (!same) host.onGofa();
    }
}
