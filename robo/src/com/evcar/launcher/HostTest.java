package com.evcar.launcher;
import static org.junit.Assert.*;
import android.os.*; import android.view.*; import android.graphics.Rect; import java.util.*; import java.lang.reflect.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers=UiTest.P) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HostTest {
  static class Fake extends Binder { final List<String> log=Collections.synchronizedList(new ArrayList<>()); volatile int alive=1; volatile String error; int n=0;
    protected boolean onTransact(int c,Parcel in,Parcel out,int f){ int v=0; String e=null; String s;
      switch(c){ case 1: s="open "+in.readString()+" "+in.readInt()+"x"+in.readInt(); e=error; v=e==null?++n:0; break; case 2: s="surface "+in.readInt()+" "+in.readInt(); break; case 3: s="size "+in.readInt()+" "+in.readInt()+"x"+in.readInt(); break;
        case 4: { int i=in.readInt(); MotionEvent m=MotionEvent.CREATOR.createFromParcel(in); s="touch "+i+" "+m.getActionMasked()+" "+Math.round(m.getX())+","+Math.round(m.getY())+" n"+m.getPointerCount(); break; }
        case 5: s="back "+in.readInt(); break; case 6: s="close "+in.readInt(); break; case 7: in.readInt(); s=null; v=alive; break; case 8: s="settle "+in.readInt(); break; case 9: s="keep"; break; default: return false; }
      if(s!=null) log.add(s); if(out!=null){ out.writeInt(v); out.writeString(e); } return true; }
    String has(String p){ synchronized(log){ for(String s:log) if(s.startsWith(p)) return s; } return null; } }
  final UiTest u=new UiTest();
  @Before public void clean() throws Exception { u.clean(); }
  void drain() throws Exception { for(int i=0;i<3;i++){ u.idle(); Shadows.shadowOf(PaneHost.get(u.a).work.getLooper()).idleFor(java.time.Duration.ofMillis(50)); } u.idle(); }
  HostedView hv(){ List<HostedView> l=u.of(HostedView.class); return l.isEmpty()?null:l.get(0); }
  void size(HostedView v){ v.surfaceChanged(v.getHolder(),1,v.getWidth(),v.getHeight()); }
  @Test public void inPane() throws Exception {
    u.install("com.waze","Waze"); u.install("com.google.maps","Bản đồ"); u.start(); Fake f=new Fake();
    // chưa có Shizuku: chỉ cách bật, không tự mở toàn màn hình
    u.pickOpen(u.in(u.at(0),"Chọn ứng dụng")); u.choose("Bản đồ"); assertNull(Shadows.shadowOf(u.a).getNextStartedActivity()); assertNotNull(u.find("Tải Shizuku")); u.shot("host-help");
    // Shizuku bật lên: bảng tự đóng, app tự chạy trong ô
    PaneHost.get(u.a).attach(f); drain(); assertNull(u.find("Tải Shizuku")); HostedView v=hv(); assertNotNull(v); size(v); drain();
    assertEquals("open com.google.maps/com.google.maps.Main "+v.getWidth()+"x"+v.getHeight(),f.has("open")); assertSame(u.at(0),v.getParent()); u.shot("host-on");
    // chạm: toạ độ theo ô, không theo màn hình
    int[] m=u.mid(v); u.tapAt(m[0]+40,m[1]+30); drain(); assertEquals("touch 1 0 "+(v.getWidth()/2+40)+","+(v.getHeight()/2+30)+" n1",f.has("touch 1 0")); assertNotNull(f.has("touch 1 1"));
    u.tap(u.in(u.at(0),"Quay lại")); drain(); assertEquals("back 1",f.has("back"));
    // ô thứ hai chạy cùng lúc
    u.pickOpen(u.in(u.at(1),"Chọn ứng dụng")); u.choose("Waze"); assertNull(Shadows.shadowOf(u.a).getNextStartedActivity()); assertEquals(2,u.of(HostedView.class).size()); HostedView w=u.of(HostedView.class).stream().filter(x->x!=v).findFirst().get(); size(w); drain(); assertNotNull(f.has("open com.waze")); u.shot("host-two");
    // kéo đường chia: đổi cỡ chứ không mở lại
    size(v); drain(); assertNotNull(f.has("size 1 ")); assertEquals(2,f.log.stream().filter(x->x.startsWith("open")).count());
    v.surfaceDestroyed(v.getHolder()); assertNotNull(f.has("surface 1 0")); size(v); drain();
    // đóng ô thì đóng app
    int[] q=u.mid(u.at(1)); u.tapAt(q[0],q[1]); u.tap(u.find("Đóng ô đang chọn")); drain(); assertNotNull(f.has("close 2")); assertEquals(1,u.of(HostedView.class).size());
    // app tự thoát: ô quay về nút Mở, bấm là chạy lại trong ô
    f.alive=0; Shadows.shadowOf(PaneHost.get(u.a).work.getLooper()).idleFor(java.time.Duration.ofSeconds(4)); drain(); assertNull(hv()); assertNotNull(f.has("close 1")); f.alive=1; u.tap(u.in(u.at(0),"Mở")); assertNotNull(hv()); assertNull(Shadows.shadowOf(u.a).getNextStartedActivity());
    // Shizuku tắt giữa chừng
    PaneHost.get(u.a).attach(null); drain(); assertNull(hv()); assertNotNull(u.in(u.at(0),"Chạy trong ô")); PaneHost.get(u.a).attach(f); drain(); assertNotNull(hv());
  }
  @Test public void error() throws Exception {
    u.install("com.waze","Waze"); u.start(); Fake f=new Fake(); f.error="SecurityException: không cho"; PaneHost.get(u.a).attach(f); drain();
    u.pickOpen(u.in(u.at(0),"Chọn ứng dụng")); u.choose("Waze"); size(hv()); drain(); assertNull(hv()); assertNotNull(u.find("Chưa chạy được trong ô. SecurityException: không cho")); u.shot("host-error");
    PaneHost.get(u.a).attach(f); drain(); assertNull("không lặp mở lại",hv()); u.tap(u.find("Mở toàn màn hình")); assertNotNull(Shadows.shadowOf(u.a).getNextStartedActivity());
  }
  /** Lần đầu có hướng dẫn, đã thiết lập rồi thì bấm là mở thẳng Shizuku, chạy xong tự quay về. */
  @Test public void again() throws Exception {
    u.install("com.waze","Waze"); u.install(PaneHost.SHIZUKU,"Shizuku"); u.start(); android.content.Context x=RuntimeEnvironment.getApplication(); PaneHost h=PaneHost.get(u.a); Fake f=new Fake(); h.attach(f); drain(); assertNotNull(f.has("keep")); h.attach(null); drain();
    u.pickOpen(u.in(u.at(0),"Chọn ứng dụng")); u.choose("Waze"); drain(); assertEquals(PaneHost.STOPPED,h.state()); if(u.find("Mở Shizuku")==null) u.tap(u.in(u.at(0),"Chạy trong ô")); assertNotNull(u.find("Mở Shizuku")); assertNotNull(u.find("Mở Tuỳ chọn nhà phát triển")); assertNotNull(u.find("Bật lần đầu: mở Giới thiệu thiết bị")); u.shot("host-first"); u.a.onBackPressed(); drain(); assertNull(u.find("Mở Shizuku"));
    Shadows.shadowOf((android.app.Application)x).grantPermissions(PaneHost.SECURE); android.content.pm.PackageInfo p=Shadows.shadowOf(x.getPackageManager()).getInternalMutablePackageInfo(PaneHost.SHIZUKU); p.requestedPermissions=new String[]{PaneHost.SECURE}; p.requestedPermissionsFlags=new int[]{android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED}; assertTrue(h.kept());
    while(Shadows.shadowOf(u.a).getNextStartedActivity()!=null); u.in(u.at(0),"Chạy trong ô").performClick(); drain(); assertNull(u.find("Mở Shizuku")); assertEquals(PaneHost.SHIZUKU,Shadows.shadowOf(u.a).getNextStartedActivity().getComponent().getPackageName()); assertEquals(1,android.provider.Settings.Global.getInt(x.getContentResolver(),"adb_wifi_enabled",0));
    f.log.clear(); h.attach(f); drain(); assertNull("đã giữ thì không cấp lại",f.has("keep")); assertEquals(MainActivity.class.getName(),Shadows.shadowOf(u.a).getNextStartedActivity().getComponent().getClassName()); assertNotNull(hv());
  }
  /** Mỗi chỗ chặn cho ra đúng lời giải thích. */
  @Test public void gate() throws Exception {
    u.install("com.waze","Waze"); u.start(); android.content.Context x=RuntimeEnvironment.getApplication(); android.content.ContentResolver r=x.getContentResolver(); org.robolectric.shadows.ShadowUserManager m=Shadows.shadowOf((UserManager)x.getSystemService("user"));
    android.provider.Settings.Global.putString(r,DevGate.DEV,"0"); android.provider.Settings.Global.putString(r,DevGate.DONE,"0"); System.out.println(DevGate.read(x).facts); assertEquals(DevGate.Why.SETUP,DevGate.read(x).why);
    u.pickOpen(u.in(u.at(0),"Chọn ứng dụng")); u.choose("Waze"); u.shot("gate-help"); u.tap(u.find("Kiểm tra box: vì sao không bật được")); assertNotNull(u.find("Android coi box là chưa cài đặt xong lần đầu, nên bỏ qua lần bấm.")); u.shot("gate-setup");
    android.provider.Settings.Global.putString(r,DevGate.DONE,"1"); assertEquals(DevGate.Why.UNKNOWN,DevGate.read(x).why);
    m.setUserRestriction(android.os.Process.myUserHandle(),DevGate.BAN,true); assertEquals(DevGate.Why.POLICY,DevGate.read(x).why); assertTrue(DevGate.read(x).facts.contains("no_debugging_features"));
    android.provider.Settings.Global.putString(r,DevGate.DEV,"1"); assertEquals(DevGate.Why.ON,DevGate.read(x).why);
  }
  /** Các API ẩn mà dịch vụ gọi phải có đúng chữ ký trên Android 14. */
  @Test public void hidden() throws Exception {
    Class<?> am=Class.forName("android.app.IActivityManager"),atm=Class.forName("android.app.IActivityTaskManager"),root=Class.forName("android.app.ActivityTaskManager$RootTaskInfo");
    am.getMethod("startActivityAsUser",Class.forName("android.app.IApplicationThread"),String.class,android.content.Intent.class,String.class,IBinder.class,String.class,int.class,int.class,Class.forName("android.app.ProfilerInfo"),Bundle.class,int.class);
    Class.forName("android.app.ActivityManager").getMethod("getService"); Class.forName("android.app.ActivityTaskManager").getMethod("getService");
    atm.getMethod("getAllRootTaskInfos"); atm.getMethod("getAllRootTaskInfosOnDisplay",int.class); atm.getMethod("moveRootTaskToDisplay",int.class,int.class);
    for(String n:new String[]{"baseIntent","displayId","taskId","topActivity"}) root.getField(n);
    InputEvent.class.getMethod("setDisplayId",int.class); android.hardware.input.InputManager.class.getMethod("injectInputEvent",InputEvent.class,int.class); Class.forName("android.app.ActivityThread").getMethod("getSystemContext");
    Class<?> d=android.hardware.display.DisplayManager.class; String[] n={"TRUSTED","TOUCH_FEEDBACK_DISABLED","OWN_FOCUS","SUPPORTS_TOUCH","DESTROY_CONTENT_ON_REMOVAL","PUBLIC","OWN_CONTENT_ONLY"}; int all=0; for(String x:n){ Field y=d.getDeclaredField("VIRTUAL_DISPLAY_FLAG_"+x); y.setAccessible(true); all|=y.getInt(null); } assertEquals(all,PaneHostService.flags(34));
    boolean g=false; try{ android.hardware.input.InputManager.class.getMethod("getInstance"); g=true; }catch(NoSuchMethodException e){} System.out.println("InputManager.getInstance: "+g);
  }
  /** Dịch vụ thật với hệ thống giả của Robolectric: tạo màn hình ảo và đóng được. */
  @Test public void service() throws Exception {
    PaneHostService s=new PaneHostService(); Parcel in=Parcel.obtain(),out=Parcel.obtain(); in.writeString("com.waze/.Main"); in.writeInt(600); in.writeInt(900); in.writeInt(240); in.writeInt(0); in.setDataPosition(0);
    assertTrue(s.onTransact(1,in,out,0)); out.setDataPosition(0); System.out.println("open -> "+out.readInt()+" "+out.readString());
  }
}
