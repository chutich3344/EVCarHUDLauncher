package com.evcar.launcher;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Chạy trong tiến trình riêng do Shizuku mở, với quyền của ADB. Mỗi ô là một màn hình ảo vẽ thẳng vào Surface của ô đó,
 * app được mở trên màn hình ảo, chạm được chuyển vào đúng màn hình ảo. Cách gọi API ẩn học theo scrcpy (Apache 2.0).
 */
@SuppressLint({"PrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi", "DiscouragedPrivateApi"})
public final class PaneHostService extends Binder {
    static final int OPEN = 1, SURFACE = 2, SIZE = 3, TOUCH = 4, BACK = 5, CLOSE = 6, ALIVE = 7, SETTLE = 8, KEEP = 9;
    /** Mã Shizuku gửi khi muốn dịch vụ tự tắt. */
    static final int DESTROY = 16777115;
    private static final String SHELL = "com.android.shell";

    private final SparseArray<Pane> panes = new SparseArray<>();
    private int next = 1;

    private static final class Pane {
        VirtualDisplay display;
        String component;
        int id() { return display.getDisplay().getDisplayId(); }
    }

    public PaneHostService() { }

    @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) {
        if (code == DESTROY) { closeAll(); System.exit(0); return true; }
        // Không giữ khoá, để chạm trong ô không phải chờ.
        if (code == KEEP) { if (out != null) { out.writeInt(keep()); out.writeString(null); } return true; }
        if (code < OPEN || code > SETTLE) return false;
        String error = null;
        int value = 0;
        try {
            synchronized (this) {
                switch (code) {
                    case OPEN: {
                        String component = in.readString();
                        int w = in.readInt(), h = in.readInt(), dpi = in.readInt();
                        value = open(component, w, h, dpi, surface(in));
                        break;
                    }
                    case SURFACE: { Pane p = panes.get(in.readInt()); Surface s = surface(in); if (p != null) p.display.setSurface(s); break; }
                    case SIZE: { Pane p = panes.get(in.readInt()); int w = in.readInt(), h = in.readInt(), d = in.readInt(); if (p != null) p.display.resize(w, h, d); break; }
                    case TOUCH: { Pane p = panes.get(in.readInt()); MotionEvent e = MotionEvent.CREATOR.createFromParcel(in); if (p != null) inject(e, p.id()); e.recycle(); break; }
                    case BACK: { Pane p = panes.get(in.readInt()); if (p != null) back(p.id()); break; }
                    case CLOSE: { int k = in.readInt(); Pane p = panes.get(k); panes.remove(k); if (p != null) p.display.release(); break; }
                    case ALIVE: { Pane p = panes.get(in.readInt()); value = p != null && alive(p.id()) ? 1 : 0; break; }
                    case SETTLE: { Pane p = panes.get(in.readInt()); if (p != null) bring(p); break; }
                }
            }
        } catch (Throwable t) {
            Throwable c = t instanceof InvocationTargetException && t.getCause() != null ? t.getCause() : t;
            error = c.getClass().getSimpleName() + ": " + c.getMessage();
        }
        if (out != null) { out.writeInt(value); out.writeString(error); }
        return true;
    }

    /**
     * Để lần sau box khởi động lại không phải thiết lập từ đầu: Shizuku được tự bật Gỡ lỗi qua Wi-Fi và không bị hệ thống tắt ngầm,
     * EVLauncher được bật Gỡ lỗi qua Wi-Fi giúp người dùng. Trả về số lệnh thành công.
     */
    private static int keep() {
        int ok = 0;
        for (String[] cmd : KEEP_COMMANDS) {
            Process p = null;
            try {
                p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new java.io.File("/dev/null")).start();
                if (p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0) ok++;
            } catch (java.io.IOException e) { /* Lệnh sau vẫn thử. */ }
            catch (InterruptedException e) { return ok; }
            finally { if (p != null) p.destroy(); }
        }
        return ok;
    }

    static final String[][] KEEP_COMMANDS = {
            {"pm", "grant", "com.evcar.launcher", PaneHost.SECURE},
            {"pm", "grant", PaneHost.SHIZUKU, PaneHost.SECURE},
            {"cmd", "deviceidle", "whitelist", "+" + PaneHost.SHIZUKU},
    };

    private static Surface surface(Parcel in) { return in.readInt() == 0 ? null : Surface.CREATOR.createFromParcel(in); }

    private synchronized void closeAll() {
        for (int i = 0; i < panes.size(); i++) panes.valueAt(i).display.release();
        panes.clear();
    }

    static int flags(int sdk) {
        int f = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                | 1 << 6      // SUPPORTS_TOUCH
                | 1 << 8;     // DESTROY_CONTENT_ON_REMOVAL: đóng ô thì app đóng theo, không nhảy ra toàn màn hình
        // TRUSTED để app được nhận bàn phím và mở tiếp màn khác. TOUCH_FEEDBACK_DISABLED.
        if (sdk >= 33) f |= 1 << 10 | 1 << 13;
        // OWN_FOCUS: chạm một ô không làm ô khác mất tiêu điểm.
        if (sdk >= 34) f |= 1 << 14;
        // Không dùng nhóm màn hình riêng, để các ô sáng cùng màn chính.
        return f;
    }

    private int open(String component, int w, int h, int dpi, Surface s) throws Exception {
        Constructor<DisplayManager> make = DisplayManager.class.getDeclaredConstructor(Context.class);
        make.setAccessible(true);
        Pane p = new Pane();
        p.component = component;
        p.display = make.newInstance(shell()).createVirtualDisplay("EVLauncher " + next, w, h, dpi, s, flags(Build.VERSION.SDK_INT));
        if (p.display == null) throw new IllegalStateException("Không tạo được màn hình ảo");
        try {
            bring(p);
            start(p);
        } catch (Exception e) { p.display.release(); throw e; }
        panes.put(next, p);
        return next++;
    }

    /** Tên gói phải khớp với quyền ADB, nếu không hệ thống từ chối tạo màn hình ảo. */
    private static Context shell() throws Exception {
        Class<?> c = Class.forName("android.app.ActivityThread");
        Object thread = c.getMethod("currentActivityThread").invoke(null);
        Context system = (Context) c.getMethod("getSystemContext").invoke(thread);
        return new ContextWrapper(system) {
            @Override public String getPackageName() { return SHELL; }
            @Override public String getOpPackageName() { return SHELL; }
            @Override public Context getApplicationContext() { return this; }
        };
    }

    private static void start(Pane p) throws Exception {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName.unflattenFromString(p.component))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        Bundle where = ActivityOptions.makeBasic().setLaunchDisplayId(p.id()).toBundle();
        Object am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        Method m = am.getClass().getMethod("startActivityAsUser", Class.forName("android.app.IApplicationThread"), String.class,
                Intent.class, String.class, IBinder.class, String.class, int.class, int.class,
                Class.forName("android.app.ProfilerInfo"), Bundle.class, int.class);
        int r = (Integer) m.invoke(am, null, SHELL, i, null, null, null, 0, 0, null, where, -2);
        if (r < 0) throw new IllegalStateException("Android từ chối mở app, mã " + r);
    }

    private static Object tasks() throws Exception { return Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null); }

    /** App đang chạy sẵn ở màn hình khác thì chuyển nguyên trạng thái vào ô. Máy không hỗ trợ thì bỏ qua. */
    private static void bring(Pane p) {
        try {
            String pkg = ComponentName.unflattenFromString(p.component).getPackageName();
            Object atm = tasks();
            for (Object t : (List<?>) atm.getClass().getMethod("getAllRootTaskInfos").invoke(atm)) {
                Intent base = (Intent) t.getClass().getField("baseIntent").get(t);
                if (base == null || base.getComponent() == null || !pkg.equals(base.getComponent().getPackageName())) continue;
                if (t.getClass().getField("displayId").getInt(t) == p.id()) continue;
                atm.getClass().getMethod("moveRootTaskToDisplay", int.class, int.class).invoke(atm, t.getClass().getField("taskId").getInt(t), p.id());
            }
        } catch (Exception e) { /* Không chuyển được thì lệnh mở app bên dưới vẫn chạy. */ }
    }

    /** false khi app trong ô đã tự đóng. Không hỏi được thì coi như còn chạy. */
    private static boolean alive(int display) {
        try {
            Object atm = tasks();
            for (Object t : (List<?>) atm.getClass().getMethod("getAllRootTaskInfosOnDisplay", int.class).invoke(atm, display))
                if (t.getClass().getField("topActivity").get(t) != null) return true;
            return false;
        } catch (Exception e) { return true; }
    }

    private static void back(int display) throws Exception {
        long now = SystemClock.uptimeMillis();
        for (int a = KeyEvent.ACTION_DOWN; a <= KeyEvent.ACTION_UP; a++)
            inject(new KeyEvent(now, SystemClock.uptimeMillis(), a, KeyEvent.KEYCODE_BACK, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), display);
    }

    private static Object input;
    private static Method toDisplay, send;

    private static void inject(InputEvent e, int display) throws Exception {
        if (input == null) {
            input = shell().getSystemService(Context.INPUT_SERVICE);
            toDisplay = InputEvent.class.getMethod("setDisplayId", int.class);
            send = android.hardware.input.InputManager.class.getMethod("injectInputEvent", InputEvent.class, int.class);
        }
        toDisplay.invoke(e, display);
        send.invoke(input, e, 0);
    }
}
