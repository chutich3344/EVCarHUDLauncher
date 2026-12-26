package com.evcar.launcher;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;

/**
 * GOFA không có đường chia sẻ dữ liệu, nên phải nghe thông báo và chữ trên màn của nó. Việc nghe nằm ở app nhỏ "EVLauncher GF"
 * cài riêng, vì Android hay chặn cài một app vừa đòi quyền trợ năng vừa đòi quyền thông báo; tách ra thì EVLauncher không bị vạ lây.
 */
final class GofaLink {
    interface Host { void onGofa(); }

    static final int NO_GOFA = 0, NO_HELPER = 1, NEED_ACCESS = 2, LISTENING = 3, LIVE = 4;
    static final String GOFA = "com.gofa.mobile", HELPER = "com.evcar.launcher.gf";
    private static final Uri AT = Uri.parse("content://" + HELPER);
    private final Context c;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    int state = NO_GOFA, limit;
    /** Chữ đọc được gần đây, để biết GOFA cho được gì. */
    List<String> lines = new ArrayList<>();
    private boolean on, busy;

    GofaLink(Context c, Host host) { this.c = c; this.host = host; }

    static boolean has(Context c, String app) {
        try { c.getPackageManager().getPackageInfo(app, 0); return true; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return false; }
    }

    static int words(int state) {
        return new int[]{R.string.gofa_missing, R.string.gofa_helper, R.string.gofa_access, R.string.gofa_listen, R.string.gofa_live}[state];
    }

    void start() { on = true; check(); }
    void stop() { on = false; limit = 0; lines = new ArrayList<>(); }

    /** Hỏi mỗi giây, ở luồng riêng. */
    void check() {
        if (!on || busy) return;
        if (!has(c, HELPER)) { take(has(c, GOFA) ? NO_HELPER : NO_GOFA, null); return; }
        busy = true;
        new Thread("gofa") { @Override public void run() {
            Bundle got = null;
            try { got = c.getContentResolver().call(AT, "now", null, null); }
            catch (RuntimeException e) { android.util.Log.w("EVLauncher", "GOFA", e); }
            final Bundle b = got;
            main.post(new Runnable() { @Override public void run() {
                busy = false;
                if (on) take(b == null || !b.getBoolean("access") ? NEED_ACCESS : b.getInt("limit") > 0 ? LIVE : LISTENING, b);
            } });
        } }.start();
    }

    void take(int state, Bundle b) {
        int v = b == null ? 0 : b.getInt("limit");
        ArrayList<String> l = b == null ? null : b.getStringArrayList("lines");
        if (l == null) l = new ArrayList<>();
        boolean same = state == this.state && v == limit && l.equals(lines);
        this.state = state;
        limit = v >= 5 && v <= 120 && state == LIVE ? v : 0;
        lines = l;
        if (!same) host.onGofa();
    }
}
