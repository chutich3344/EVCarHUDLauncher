package com.evcar.launcher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.provider.Settings;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Danh sách ứng dụng có biểu tượng trên box, và cách mở chúng. */
final class Apps {
    static final class Item {
        final String id, label;
        final Drawable icon;
        Item(String id, String label, Drawable icon) { this.id = id; this.label = label; this.icon = icon; }
    }

    /** Ô LANE có sẵn trong EVLauncher, hình do điện thoại gửi sang. */
    static final String LANE = "lane";

    static Item lane(Context c) { return new Item(LANE, c.getString(R.string.lane_name), c.getDrawable(R.drawable.ic_lane)); }

    /** Google Maps bản web, chạy trong ô như YouTube. */
    static final String MAPS = "gmaps.web";

    static Item maps(Context c) { return new Item(MAPS, c.getString(R.string.maps_name), c.getDrawable(R.drawable.ic_map)); }

    /** Ô có sẵn trong EVLauncher, không phải app của máy. */
    static boolean own(String id) { return LANE.equals(id) || MAPS.equals(id) || Dash.owns(id); }

    static final String SURFACE_GUEST = "com.evcar.launcher.surfaceguest.v38";
    static final String SURFACE_CLASS = "com.evcar.launcher.surfaceguest.v27";
    static final String SURFACE_ID = new ComponentName(SURFACE_GUEST, SURFACE_CLASS + ".GuestActivity").flattenToString();
    static boolean surface(String id) { ComponentName n = id == null ? null : ComponentName.unflattenFromString(id); return n != null && SURFACE_GUEST.equals(n.getPackageName()); }

    private static final int FREEFORM = 5;

    /** Đọc nhãn và biểu tượng mất thời gian, gọi ở luồng nền. */
    static List<Item> all(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<Item> out = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            ActivityInfo a = r.activityInfo;
            if (a.packageName.equals(c.getPackageName())) continue;
            out.add(new Item(new ComponentName(a.packageName, a.name).flattenToString(),
                    String.valueOf(r.loadLabel(pm)), r.loadIcon(pm)));
        }
        final Collator order = Collator.getInstance(new Locale("vi"));
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item x, Item y) { return order.compare(x.label, y.label); }
        });
        return out;
    }

    /** null khi app đã bị gỡ hoặc bị tắt. */
    static Item find(Context c, String id) {
        if (Dash.owns(id)) return Dash.item(c, id);
        if (LANE.equals(id)) return lane(c);
        if (MAPS.equals(id)) return maps(c);
        ComponentName n = id == null ? null : ComponentName.unflattenFromString(id);
        if (n == null) return null;
        PackageManager pm = c.getPackageManager();
        try {
            ActivityInfo a = pm.getActivityInfo(n, 0);
            return new Item(id, String.valueOf(a.loadLabel(pm)), a.loadIcon(pm));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static boolean windows(Context c) {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
                || Settings.Global.getInt(c.getContentResolver(), "enable_freeform_support", 0) != 0;
    }

    /** window khác null: xin hệ thống mở app thành cửa sổ nằm đúng chỗ của ô. */
    static boolean open(Activity from, String id, Rect window) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName.unflattenFromString(id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (window != null) {
            Bundle b = ActivityOptions.makeBasic().setLaunchBounds(window).toBundle();
            b.putInt("android.activity.windowingMode", FREEFORM);
            try { from.startActivity(i, b); return true; }
            catch (RuntimeException e) { /* Box không cho cửa sổ, mở toàn màn hình. */ }
        }
        try { from.startActivity(i); return true; }
        catch (RuntimeException e) { return false; }
    }
}
