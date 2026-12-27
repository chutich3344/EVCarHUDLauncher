package com.evcar.launcher.auto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.view.MotionEvent;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi")
public class CarActivityTest {
    /** Cả vòng đời khi chưa có Shizuku: mở, chạm hai ô, bấm ba nút, xe che đi rồi trở lại, đóng. */
    @Test public void livesThroughACarSession() {
        ActivityController<CarActivity> c = Robolectric.buildActivity(CarActivity.class).setup();
        ShadowLooper.idleMainLooper();
        View root = c.get().getWindow().getDecorView();
        assertEquals(1280, Seen.w);
        int before = Seen.taps;
        touch(root, 300, 300); touch(root, 1100, 300);
        assertEquals(before + 2, Seen.taps);
        for (int text : new int[]{R.string.back, R.string.swap, R.string.ratio, R.string.ratio}) {
            java.util.ArrayList<View> found = new java.util.ArrayList<>();
            root.findViewsWithText(found, c.get().getString(text), View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            assertEquals(1, found.size());
            found.get(0).performClick();
        }
        c.get().onBackPressed();
        assertFalse(c.get().isFinishing());
        c.pause().stop(); c.restart().start().resume();
        c.pause().stop().destroy();
        ShadowLooper.idleMainLooper();
    }

    private static void touch(View v, float x, float y) {
        for (int a : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) { MotionEvent e = MotionEvent.obtain(1, 2, a, x, y, 0); v.dispatchTouchEvent(e); e.recycle(); }
    }

    /** Android Auto tìm app qua CAR_LAUNCHER; xe chạy thì phải che được, nên không được khai distractionOptimized. */
    @Test public void carFindsItAndMayCoverIt() throws Exception {
        PackageManager pm = RuntimeEnvironment.getApplication().getPackageManager();
        List<ResolveInfo> l = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.CAR_LAUNCHER"), PackageManager.GET_META_DATA);
        assertEquals(1, l.size());
        assertEquals(CarActivity.class.getName(), l.get(0).activityInfo.name);
        assertFalse(l.get(0).activityInfo.metaData != null && l.get(0).activityInfo.metaData.containsKey("distractionOptimized"));
        assertNotNull(pm.getApplicationInfo(RuntimeEnvironment.getApplication().getPackageName(), PackageManager.GET_META_DATA).metaData.get("com.google.android.gms.car.application"));
    }
}
