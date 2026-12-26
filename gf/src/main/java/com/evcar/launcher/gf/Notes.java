package com.evcar.launcher.gf;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Đọc thông báo của riêng GOFA. */
public final class Notes extends NotificationListenerService {
    @Override public void onListenerConnected() {
        Heard.notes = this;
        try { StatusBarNotification[] all = getActiveNotifications(); if (all != null) for (StatusBarNotification n : all) onNotificationPosted(n); }
        catch (RuntimeException e) { /* Chờ thông báo mới. */ }
    }
    @Override public void onListenerDisconnected() { Heard.notes = null; Heard.note = 0; }
    @Override public void onNotificationPosted(StatusBarNotification n) {
        if (n == null || !Heard.GOFA.equals(n.getPackageName()) || n.getNotification() == null) return;
        Bundle b = n.getNotification().extras;
        int limit = 0;
        for (String k : new String[]{Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT, Notification.EXTRA_SUB_TEXT}) {
            CharSequence v = b == null ? null : b.getCharSequence(k);
            if (v == null) continue;
            Heard.add("Thông báo", v.toString());
            if (limit == 0) limit = Read.limit(null, v.toString());
        }
        Heard.note = limit;
    }
    @Override public void onNotificationRemoved(StatusBarNotification n) { if (n != null && Heard.GOFA.equals(n.getPackageName())) Heard.note = 0; }
}
