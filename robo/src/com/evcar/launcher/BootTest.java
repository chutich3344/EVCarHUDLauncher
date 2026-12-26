package com.evcar.launcher;
import static org.junit.Assert.*;
import android.content.Intent; import android.os.*; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import rikka.shizuku.Shizuku;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers=UiTest.P) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BootTest {
  final UiTest u=new UiTest();
  @Before public void clean() throws Exception { u.clean(); }
  /** Shizuku báo tới từ luồng khác rồi chết: đi qua các lớp đã đổi từ lambda. */
  @Test public void shizukuComesAndGoes() throws Exception {
    u.start(); final int[] n=new int[3]; final IBinder.DeathRecipient[] dead=new IBinder.DeathRecipient[1];
    Shizuku.OnBinderReceivedListener got=()->n[0]++; Shizuku.OnBinderDeadListener gone=()->n[1]++; Shizuku.addBinderReceivedListenerSticky(got); Shizuku.addBinderDeadListener(gone); Shizuku.addRequestPermissionResultListener((c,r)->n[2]+=c+r);
    Binder b=new Binder(){ protected boolean onTransact(int c,Parcel in,Parcel out,int f){ return false; /* máy chủ đời cũ: báo tới ngay, không qua bindApplication */ } @Override public void linkToDeath(IBinder.DeathRecipient r,int f){ dead[0]=r; } };
    Thread t=new Thread(()->Shizuku.onBinderReceived(b,"com.evcar.launcher")); t.start(); t.join(); u.idle(); assertEquals(1,n[0]); assertTrue(Shizuku.pingBinder()); assertNotEquals(PaneHost.MISSING,PaneHost.get(u.a).state());
    assertTrue(Shizuku.removeBinderReceivedListener(got)); assertNotNull(dead[0]); t=new Thread(()->dead[0].binderDied()); t.start(); t.join(); u.idle(); assertEquals(1,n[1]); assertFalse(Shizuku.pingBinder());
  }
  /** Văng rồi mở lại: hiện lỗi một lần, bấm nút là vào launcher bình thường. */
  @Test public void crashScreen() throws Exception {
    android.app.Application app=RuntimeEnvironment.getApplication(); Crash.save(app,Thread.currentThread(),new RuntimeException("ngoài",new IllegalStateException("gốc lỗi")));
    var m=Robolectric.buildActivity(MainActivity.class); m.create(); assertTrue(m.get().isFinishing()); assertEquals(CrashActivity.class.getName(),Shadows.shadowOf(m.get()).getNextStartedActivity().getComponent().getClassName()); m.destroy();
    var c=Robolectric.buildActivity(CrashActivity.class).setup(); android.view.View root=c.get().getWindow().getDecorView(); ArrayList<android.view.View> all=new ArrayList<>(); root.findViewsWithText(all,"gốc lỗi",1); assertEquals(1,all.size());
    android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(root.getWidth(),root.getHeight(),android.graphics.Bitmap.Config.ARGB_8888); root.draw(new android.graphics.Canvas(b)); try(java.io.FileOutputStream o=new java.io.FileOutputStream("shots/crash.png")){ b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,o); }
    all.clear(); root.findViewsWithText(all,"Mở lại EVLauncher",1); all.get(0).performClick(); assertNull(Crash.last(app)); assertEquals(MainActivity.class.getName(),Shadows.shadowOf(c.get()).getNextStartedActivity().getComponent().getClassName()); u.start(); assertFalse(u.a.isFinishing());
  }
}
