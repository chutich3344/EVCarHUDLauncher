package com.evcar.launcher.gf;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/** Đọc chữ trên màn và bong bóng của riêng GOFA. Không bấm, không gõ gì. */
public final class Eyes extends AccessibilityService {
    private int found, left;
    private boolean clash;

    @Override protected void onServiceConnected() { Heard.eyes = this; }
    @Override public boolean onUnbind(android.content.Intent i) { Heard.eyes = null; Heard.screen = 0; return super.onUnbind(i); }
    @Override public void onInterrupt() { }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { scan(); }

    /** Gọi lại mỗi khi EVLauncher hỏi, để giới hạn cũ mất ngay khi GOFA không còn hiện nó. */
    synchronized void scan() {
        found = 0;
        clash = false;
        left = 600;
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && Heard.GOFA.contentEquals(String.valueOf(r.getPackageName()))) walk(r, 0);
            }
        } catch (RuntimeException e) { found = 0; }
        Heard.screen = clash ? 0 : found;
    }

    private void walk(AccessibilityNodeInfo n, int deep) {
        if (n == null || deep > 40 || left-- <= 0) return;
        String id = n.getViewIdResourceName();
        String at = id == null ? "" : id.substring(id.indexOf('/') + 1);
        CharSequence text = n.getText(), note = n.getContentDescription();
        for (CharSequence v : new CharSequence[]{text, note}) {
            if (v == null || v.length() == 0) continue;
            Heard.add(at.isEmpty() ? "Màn" : "Màn " + at, v.toString());
            int l = Read.limit(at, v.toString());
            if (l == 0) continue;
            if (found != 0 && found != l) clash = true;
            found = l;
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), deep + 1);
    }
}
