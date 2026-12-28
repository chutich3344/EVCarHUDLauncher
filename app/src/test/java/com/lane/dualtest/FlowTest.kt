package com.lane.dualtest

import android.app.Activity
import android.content.*
import android.content.pm.*
import android.os.Looper
import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], qualifiers="w960dp-h540dp-land-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class FlowTest {
    val ctx: Context = RuntimeEnvironment.getApplication()
    val pkg = "test.nav"
    private fun install(name: String) {
        val pm = shadowOf(ctx.packageManager)
        val info = PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo().apply {packageName=name;enabled=true;flags=ApplicationInfo.FLAG_INSTALLED}
        }
        pm.installPackage(info)
        val a = ActivityInfo().apply {
            packageName = name; this.name = name + ".App"; exported=true;enabled=true;applicationInfo=info.applicationInfo
        }
        pm.addOrUpdateActivity(a)
        pm.addIntentFilterForActivity(ComponentName(name,a.name), IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        })
    }
    private fun start(): MainActivity {
        install(pkg)
        LauncherPrefs.setHomeMainApp(ctx,pkg)
        LauncherPrefs.setAutoWakeWaze(ctx,false)
        return Robolectric.buildActivity(MainActivity::class.java).setup().windowFocusChanged(true).get()
    }
    @Test fun homeRequestsAdjacentApp() {
        val activity=start()
        activity.findViewById<View>(R.id.btnHomeLaunchRight).performClick()
        val i = shadowOf(activity).nextStartedActivity
        assertEquals(pkg,i.component!!.packageName)
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT != 0)
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
    @Test fun fullUsesNativeLauncher() {
        val activity=start()
        activity.findViewById<View>(R.id.btnHomeLaunchFull).performClick()
        val i = shadowOf(activity).nextStartedActivity
        assertEquals(pkg,i.component!!.packageName)
        assertEquals(0,i.flags and Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
    }
    @Test fun noBlindHandoffWithoutWindow() {
        val activity=start()
        install("test.second")
        val f = SplitFlow(activity)
        f.begin(pkg,"test.second")
        val i = shadowOf(activity).nextStartedActivity
        assertEquals(HybridAnchorActivity::class.java.name,i.component!!.className)
        shadowOf(Looper.getMainLooper()).idleFor(6,TimeUnit.SECONDS)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertFalse(f.busy)
    }
    private fun installProvider() {
        val pm=shadowOf(ctx.packageManager)
        val service=ServiceInfo().apply {
            name=pkg+".Service";packageName=pkg;exported=true;enabled=true
            applicationInfo=ctx.packageManager.getApplicationInfo(pkg,0)
        }
        pm.addOrUpdateService(service)
        pm.addIntentFilterForService(ComponentName(pkg,service.name),IntentFilter("com.wazemod.api.action.BIND"))
    }
    @Test fun wakeReturnsOnceAtThreeSeconds() {
        val activity=start()
        installProvider()
        val hub=TrafficDataHub.get(activity)
        assertTrue(hub.wakeWazeMod(activity))
        assertEquals(pkg,shadowOf(activity).nextStartedActivity.component!!.packageName)
        val clock=shadowOf(Looper.getMainLooper())
        clock.idleFor(2999,TimeUnit.MILLISECONDS)
        assertNull(shadowOf(activity).nextStartedActivity)
        clock.idleFor(1,TimeUnit.MILLISECONDS)
        assertEquals(MainActivity::class.java.name,shadowOf(activity).nextStartedActivity.component!!.className)
        assertTrue(hub.onLauncherResumed())
        clock.idleFor(5,TimeUnit.SECONDS)
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    private fun bindProvider(a: MainActivity,grant: Boolean) {
        val binder=object: android.os.Binder() {
            override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                if (code !in 3..5) return super.onTransact(code,data,reply,flags)
                data.enforceInterface("com.wazemod.api.IWazeModData")
                if (!grant) {
                    reply!!.writeException(SecurityException("No user grant"))
                    return true
                }
                reply!!.writeNoException()
                if (code == 3) reply.writeInt(0)
                return true
            }
        }
        shadowOf(a.application).setComponentNameAndServiceForBindService(ComponentName(pkg,pkg+".Service"),binder)
    }
    @Test fun accessCallbackAloneDoesNotLaunch() {
        val a = start()
        installProvider()
        bindProvider(a,false)
        shadowOf(a).callOnActivityResult(1008,Activity.RESULT_CANCELED,null)
        shadowOf(Looper.getMainLooper()).idleFor(7,TimeUnit.SECONDS)
        assertEquals(WazeLink.NEED_ACCESS,TrafficDataHub.get(a).waze.state)
        assertNull(shadowOf(a).nextStartedActivity)
    }
    @Test fun verifiedAccessLaunchesAndReturns() {
        val a = start()
        installProvider()
        a.window.decorView.requestFocus()
        assertTrue(a.hasWindowFocus())
        bindProvider(a,true)
        shadowOf(a).callOnActivityResult(1008,Activity.RESULT_OK,null)
        val time=shadowOf(Looper.getMainLooper())
        time.idleFor(180,TimeUnit.MILLISECONDS)
        assertEquals(DiagLog.getAllText(),WazeLink.LIVE,TrafficDataHub.get(a).waze.state)
        assertNotNull(DiagLog.getAllText(),shadowOf(a).peekNextStartedActivity())
        assertEquals(pkg,shadowOf(a).nextStartedActivity.component!!.packageName)
        time.idleFor(3000,TimeUnit.MILLISECONDS)
        assertEquals(MainActivity::class.java.name,shadowOf(a).nextStartedActivity.component!!.className)
    }
    @Test fun splitDispatchesEachAppFromItsOwnActivity() {
        val a = start()
        install("test.second")
        val flow=SplitFlow(a)
        flow.begin(pkg,"test.second")
        val i=shadowOf(a).nextStartedActivity
        val side=Robolectric.buildActivity(HybridAnchorActivity::class.java,i).setup().get()
        shadowOf(a).setInMultiWindowMode(true)
        shadowOf(side).setInMultiWindowMode(true)
        side.window.decorView.layout(0,0,475,540)
        val clock=shadowOf(Looper.getMainLooper())
        clock.idleFor(200,TimeUnit.MILLISECONDS)
        val right=shadowOf(side).nextStartedActivity
        assertEquals("test.second",right.component!!.packageName)
        assertEquals(0,right.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        clock.idleFor(500,TimeUnit.MILLISECONDS)
        val left=shadowOf(a).nextStartedActivity
        assertEquals(pkg,left.component!!.packageName)
        assertEquals(0,left.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        flow.cancel()
    }
    @Test fun widgetLayoutReversesAfterResize() {
        val a = start()
        val config=a.resources.configuration
        shadowOf(a).setInMultiWindowMode(true)
        a.onMultiWindowModeChanged(true,config)
        assertEquals(View.GONE,a.findViewById<View>(R.id.homeMainStageCard).visibility)
        assertEquals(View.VISIBLE,a.findViewById<View>(R.id.homeRightWidgetsCol).visibility)
        shadowOf(a).setInMultiWindowMode(false)
        a.onMultiWindowModeChanged(false,config)
        assertEquals(View.VISIBLE,a.findViewById<View>(R.id.homeMainStageCard).visibility)
    }
}
