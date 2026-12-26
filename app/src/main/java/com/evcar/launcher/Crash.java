package com.evcar.launcher;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** Ghi lại lỗi làm văng app, để lần mở sau hiện ra màn hình thay vì văng tiếp. */
final class Crash {
    private static boolean on;

    private static File file(Context c) { return new File(c.getFilesDir(), "crash.txt"); }

    static void install(Context c) {
        if (on) return;
        on = true;
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                save(app, t, e);
                if (old != null) old.uncaughtException(t, e);
            }
        });
    }

    static void save(Context c, Thread t, Throwable e) {
        try (FileOutputStream o = new FileOutputStream(file(c))) { o.write(words(t, e).getBytes("UTF-8")); }
        catch (IOException | RuntimeException x) { /* Hết chỗ ghi: đành để hệ thống báo như thường. */ }
    }

    /** Đủ để sửa mà vẫn vừa một ảnh chụp: mỗi nguyên nhân lấy vài dòng đầu. */
    static String words(Thread t, Throwable e) {
        StringBuilder b = new StringBuilder("Android ").append(Build.VERSION.RELEASE).append(", ").append(Build.MODEL).append(", ").append(t.getName());
        int causes = 0;
        for (Throwable x = e; x != null && causes < 4; x = x.getCause(), causes++) {
            String s = x.toString();
            b.append("\n\n").append(s, 0, Math.min(s.length(), 300));
            StackTraceElement[] at = x.getStackTrace();
            for (int i = 0; i < Math.min(at.length, 5); i++) b.append("\n  ").append(at[i]);
        }
        return b.toString();
    }

    static String last(Context c) {
        File f = file(c);
        if (!f.exists()) return null;
        try (FileInputStream i = new FileInputStream(f)) {
            byte[] d = new byte[8192];
            int n = i.read(d);
            return n <= 0 ? null : new String(d, 0, n, "UTF-8");
        } catch (IOException e) { return null; }
    }

    static void clear(Context c) { file(c).delete(); }
}
