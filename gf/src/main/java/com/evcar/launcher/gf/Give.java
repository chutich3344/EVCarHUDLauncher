package com.evcar.launcher.gf;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/** Trả lời EVLauncher. Chỉ app cùng chữ ký mới gọi được. */
public final class Give extends ContentProvider {
    @Override public Bundle call(String what, String arg, Bundle in) {
        // call() không tự kiểm quyền như query() trên mọi đời máy, nên kiểm lại ở đây.
        getContext().enforceCallingOrSelfPermission("com.evcar.launcher.permission.GF", null);
        Eyes e = Heard.eyes;
        if (e != null) e.scan();
        Bundle b = new Bundle();
        b.putBoolean("access", e != null || Heard.notes != null);
        b.putInt("limit", Heard.limit());
        b.putStringArrayList("lines", new java.util.ArrayList<>(Heard.lines().subList(0, Math.min(12, Heard.lines().size()))));
        return b;
    }
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
