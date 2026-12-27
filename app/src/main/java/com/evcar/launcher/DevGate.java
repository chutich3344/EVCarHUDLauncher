package com.evcar.launcher;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.UserManager;
import android.provider.Settings;

/**
 * Tìm lý do bấm Số bản dựng mà không bật được Tuỳ chọn nhà phát triển.
 * Thứ tự theo BuildNumberPreferenceController của Android 14; chỉ đọc, không đổi gì trên box.
 */
final class DevGate {
    enum Why { ON, MONKEY, USER, SETUP, POLICY, UNKNOWN }

    static final String DEV = "development_settings_enabled", DONE = "device_provisioned", BAN = UserManager.DISALLOW_DEBUGGING_FEATURES;

    final Why why;
    /** Số liệu thô để chụp ảnh gửi lại. */
    final String facts;

    private DevGate(Why why, String facts) { this.why = why; this.facts = facts; }

    static DevGate read(Context c) {
        StringBuilder f = new StringBuilder();
        String dev = global(c, DEV), done = global(c, DONE);
        f.append("dev=").append(dev).append("  adb=").append(global(c, "adb_enabled")).append("  adb_wifi=").append(global(c, "adb_wifi_enabled"));
        f.append("\nprovisioned=").append(done).append("  setup=").append(secure(c, "user_setup_complete"));
        UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
        String admin = "?", ban = "?";
        try { admin = String.valueOf(um.isAdminUser()); } catch (RuntimeException | LinkageError e) { /* Máy cũ hoặc không cho đọc. */ }
        boolean first = um.isSystemUser(); // Người dùng 0 luôn là chủ máy.
        StringBuilder all = new StringBuilder();
        try {
            Bundle b = um.getUserRestrictions();
            for (String k : b.keySet()) if (b.getBoolean(k)) all.append(' ').append(k);
            ban = String.valueOf(b.getBoolean(BAN));
        } catch (RuntimeException e) { /* Không cho đọc. */ }
        boolean monkey = ActivityManager.isUserAMonkey();
        f.append("\nuser=").append(android.os.Process.myUid() / 100000).append("  system=").append(first).append("  admin=").append(admin).append("  monkey=").append(monkey);
        f.append("\nno_debug=").append(ban).append("\nlimits:").append(all.length() == 0 ? " -" : all);
        f.append("\npage=").append(page(c)).append("\nbuild=").append(android.os.Build.DISPLAY);
        Why w = "1".equals(dev) ? Why.ON : monkey ? Why.MONKEY : !first && !"true".equals(admin) ? Why.USER
                : done == null || "0".equals(done) ? Why.SETUP : "true".equals(ban) ? Why.POLICY : Why.UNKNOWN;
        return new DevGate(w, f.toString());
    }

    int text() {
        switch (why) {
            case ON: return R.string.gate_on;
            case MONKEY: return R.string.gate_monkey;
            case USER: return R.string.gate_user;
            case SETUP: return R.string.gate_setup;
            case POLICY: return R.string.gate_policy;
            default: return R.string.gate_unknown;
        }
    }

    private static String global(Context c, String key) {
        try { return Settings.Global.getString(c.getContentResolver(), key); } catch (RuntimeException e) { return "?"; }
    }

    private static String secure(Context c, String key) {
        try { return Settings.Secure.getString(c.getContentResolver(), key); } catch (RuntimeException e) { return "?"; }
    }

    /** Trang Tuỳ chọn nhà phát triển: 1 là đang mở, 0 hoặc 2 là đang tắt theo mặc định hoặc bị tắt. */
    private static String page(Context c) {
        try {
            return String.valueOf(c.getPackageManager().getComponentEnabledSetting(
                    new ComponentName("com.android.settings", "com.android.settings.Settings$DevelopmentSettingsDashboardActivity")));
        } catch (RuntimeException e) { return "?"; }
    }
}
