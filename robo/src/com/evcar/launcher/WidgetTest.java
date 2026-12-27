package com.evcar.launcher;
import static org.junit.Assert.*;
import android.appwidget.*; import android.content.*; import android.view.*; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers=UiTest.P) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WidgetTest {
  final UiTest u=new UiTest();
  @Before public void clean() throws Exception { u.clean(); }
  void card(String n) throws Exception { android.widget.GridView g=u.of(android.widget.GridView.class).get(0); for(int i=0;i<g.getAdapter().getCount();i++){ Object e=g.getAdapter().getItem(i); java.lang.reflect.Field f=e.getClass().getDeclaredField("name"); f.setAccessible(true); if(n.equals(f.get(e))){ g.performItemClick(g.getChildAt(i),i,i); u.idle(); return; } } fail("không có "+n); }
  String app(int slot){ return new Store(u.a).app[slot]; }
  void open(int i) throws Exception { int[] m=u.mid(u.at(i)); u.tapAt(m[0],m[1]); u.a.onPick(u.at(i)); for(int k=0;k<20&&u.of(android.widget.GridView.class).isEmpty();k++){ Thread.sleep(50); u.idle(); } u.choose("Widget"); for(int k=0;k<6;k++){ Thread.sleep(50); u.idle(); } }
  /** Ba ô có sẵn: chọn được, nhớ qua lần mở sau, đổi màu không hỏng, mỗi thứ một ô. */
  @Test public void builtIn() throws Exception {
    u.start(); open(0); u.shot("w-pick"); assertNotNull(u.find("Chọn widget cho ô 1")); assertNull("web và LANE nằm ở bảng ứng dụng",u.find("YouTube web")); card("Đồng hồ và lịch"); assertEquals(Dash.CLOCK,app(0));
    open(1); card("Điều khiển nhạc"); assertEquals(Dash.MUSIC,app(1)); assertNotNull(u.find("Bài tiếp")); u.noOverlap(); u.shot("w-two");
    open(0); card("Điều khiển nhạc"); assertEquals("đang ở ô 2 thì không trùng",Dash.CLOCK,app(0)); u.a.onBackPressed(); u.idle();
    u.tap(u.find("Tăng âm lượng")); assertNotNull(u.find("Bài trước"));
    { java.lang.reflect.Field f=MainActivity.class.getDeclaredField("s"); f.setAccessible(true); ((Store)f.get(u.a)).theme=0; java.lang.reflect.Method r=MainActivity.class.getDeclaredMethod("refresh"); r.setAccessible(true); r.invoke(u.a); } u.idle(); u.shot("w-light"); assertNotNull(u.find("Bài tiếp"));
    u.c.pause().stop().destroy(); u.start(); assertEquals(Dash.CLOCK,app(0)); assertNotNull(u.find("Bài tiếp"));
    open(0); card("Tốc độ GPS"); assertEquals(Dash.SPEED,app(0)); u.fix(48); u.idle(); u.shot("w-speed"); assertNotNull(u.find("48 km/h\nGPS"));
    u.a.onBackPressed(); int[] m=u.mid(u.at(0)); u.tapAt(m[0],m[1]); u.tap(u.find("Đóng ô đang chọn")); u.idle(); assertNull(app(0)); assertNotNull(u.in(u.at(0),"Chọn ứng dụng"));
  }
  AppWidgetProviderInfo provider(String pkg,String name) throws Exception { u.install(pkg,name); AppWidgetProviderInfo i=new AppWidgetProviderInfo(); i.provider=new ComponentName(pkg,pkg+".W"); i.widgetCategory=1; i.label=name; i.minWidth=i.minHeight=100; i.initialLayout=android.R.layout.simple_list_item_1;
    java.lang.reflect.Field f=AppWidgetProviderInfo.class.getDeclaredField("providerInfo"); f.setAccessible(true); android.content.pm.ActivityInfo ai=new android.content.pm.ActivityInfo(); ai.packageName=pkg; ai.name=pkg+".W"; ai.nonLocalizedLabel=name; ai.applicationInfo=RuntimeEnvironment.getApplication().getPackageManager().getApplicationInfo(pkg,0); f.set(i,ai);
    Shadows.shadowOf(AppWidgetManager.getInstance(RuntimeEnvironment.getApplication())).addInstalledProvider(i); return i; }
  /** Widget app khác: phải hỏi phép, từ chối thì ô cũ còn nguyên, đồng ý thì vào đúng ô, đóng ô thì trả số. */
  @Test public void android() throws Exception {
    AppWidgetProviderInfo i=provider("com.sample.weather","Thời tiết"); ShadowAppWidgetManager m=Shadows.shadowOf(AppWidgetManager.getInstance(RuntimeEnvironment.getApplication())); u.start(); m.setAllowedToBindAppWidgets(false); ShadowActivity sa=Shadows.shadowOf(u.a);
    open(0); card("Đồng hồ và lịch"); { java.lang.reflect.Field f=MainActivity.class.getDeclaredField("widgets"); f.setAccessible(true); java.lang.reflect.Field h=WidgetShelf.class.getDeclaredField("host"); h.setAccessible(true); Shadows.shadowOf((AppWidgetHost)h.get(f.get(u.a))).setAppWidgetIdToAllocate(7); }
    open(0); u.tap(u.find("Thời tiết (1)")); u.shot("w-android"); card("Thời tiết"); Intent ask=sa.getNextStartedActivity(); assertEquals(AppWidgetManager.ACTION_APPWIDGET_BIND,ask.getAction()); u.a.onActivityResult(3802,0,null); u.idle(); assertEquals("từ chối thì giữ ô cũ",Dash.CLOCK,app(0));
    m.setAllowedToBindAppWidgets(true); m.setValidWidgetProviderComponentName(true); open(0); u.tap(u.find("Thời tiết (1)")); card("Thời tiết"); u.idle(); System.out.println("sau khi gắn: "+app(0)); assertTrue(WidgetShelf.external(app(0))); assertNull(sa.getNextStartedActivity());
    open(1); card("Điều khiển nhạc"); assertTrue(WidgetShelf.external(app(0))); assertEquals(Dash.MUSIC,app(1));
  }
  /** Phím nhạc trong ô đi tới YouTube đang mở. */
  @Test public void music() throws Exception {
    u.start(); u.tap(u.in(u.at(0),"YouTube")); u.idle(); open(1); card("Điều khiển nhạc"); android.webkit.WebView w=u.of(android.webkit.WebView.class).get(0); u.find("Bài tiếp").performClick(); String js=Shadows.shadowOf(w).getLastEvaluatedJavascript(); assertTrue(js,js.contains("key('next')"));
    u.find("Tạm dừng nhạc").performClick(); js=Shadows.shadowOf(w).getLastEvaluatedJavascript(); assertTrue(js,js.contains("key('pause')")); u.shot("w-music");
  }
}
