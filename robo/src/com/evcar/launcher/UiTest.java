package com.evcar.launcher;
import static org.junit.Assert.*;
import android.graphics.*; import android.os.*; import org.robolectric.shadow.api.Shadow; import android.view.*; import android.webkit.*; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*; import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiTest {
  boolean grant=true; ActivityController<MainActivity> c; MainActivity a; View root;
  void full(){ BubblePrefs b=new BubblePrefs(RuntimeEnvironment.getApplication()); b.size(BubblePrefs.SIZE_SPEED,100); b.size(BubblePrefs.SIZE_REST,100); }
  void start(){ if(grant) Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.ACCESS_FINE_LOCATION"); c=Robolectric.buildActivity(MainActivity.class).setup(); a=c.get(); idle(); root=a.getWindow().getDecorView(); }
  void idle(){ Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700)); }
  void all(View v,List<View> o){ if(v.getVisibility()!=View.VISIBLE)return; o.add(v); if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) all(((ViewGroup)v).getChildAt(i),o); }
  View find(String s){ List<View> o=new ArrayList<>(); all(root,o); Collections.reverse(o); for(View v:o){ if(s.contentEquals(String.valueOf(v.getContentDescription()))||(v instanceof android.widget.TextView&&s.contentEquals(((android.widget.TextView)v).getText())))return v;} return null; }
  <T> List<T> of(Class<T> k){ List<View> o=new ArrayList<>(); all(root,o); List<T> r=new ArrayList<>(); for(View v:o) if(k.isInstance(v)) r.add(k.cast(v)); return r; }
  void touch(long d,int act,float x,float y){ MotionEvent e=MotionEvent.obtain(d,SystemClock.uptimeMillis(),act,x,y,0); root.dispatchTouchEvent(e); e.recycle(); }
  int[] mid(View v){ int[] p=new int[2]; v.getLocationInWindow(p); return new int[]{p[0]+v.getWidth()/2,p[1]+v.getHeight()/2}; }
  void tap(View v){ assertNotNull(v); int[] m=mid(v); tapAt(m[0],m[1]); idle(); }
  void tapAt(float x,float y){ long d=SystemClock.uptimeMillis(); touch(d,0,x,y); SystemClock.sleep(40); touch(d,1,x,y); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
  void shot(String n) throws Exception { idle(); Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888); root.draw(new Canvas(b)); try(java.io.FileOutputStream f=new java.io.FileOutputStream("shots/"+n+".png")){ b.compress(Bitmap.CompressFormat.PNG,100,f);} }
  /** Bấm dòng có chữ này: leo lên tới chỗ nhận bấm. */
  void hit(String t){ View v=find(t); assertNotNull("không thấy "+t,v); while(!v.isClickable()||!v.hasOnClickListeners()) v=(View)v.getParent(); assertTrue(v.performClick()); idle(); }
  boolean says(String t){ for(android.widget.TextView x:of(android.widget.TextView.class)) if(x.getText().toString().contains(t)) return true; return false; }
  void bubbles(String tab){ if(find("Cài đặt")!=null) tap(find("Cài đặt")); hit("Bong bóng"); if(tab!=null) hit("Mục "+tab); }
  @Test public void flow() throws Exception {
    start(); shot("1-empty");
    assertEquals(2,of(PaneView.class).size());
    yt(); 
    assertEquals(1,of(WebView.class).size()); WebView w=of(WebView.class).get(0);
    assertEquals("https://m.youtube.com/",Shadows.shadowOf(w).getLastLoadedUrl());
    PaneView p=(PaneView)w.getParent(); int left=p.getLeft();
    // kéo đường chia
    View h=find("Đường chia, kéo để đổi độ rộng"); int[] m=mid(h); long d=SystemClock.uptimeMillis();
    touch(d,0,m[0],m[1]); for(int i=1;i<=10;i++){ SystemClock.sleep(16); touch(d,2,m[0]-30*i,m[1]); } shot("2-dragging"); int before=p.getWidth(); touch(d,1,m[0]-300,m[1]); idle();
    System.out.println("drag "+before+" -> "+p.getWidth()); assertEquals(m[0]-300,mid(h)[0],8);
    // chạm đúp đổi khung, WebView giữ nguyên
    tap(find("Cách xếp ô")); shot("layouts"); tap(find("Đảo vị trí"));
    assertNotEquals(left,p.getLeft()); assertSame(w,of(WebView.class).get(0));
    shot("3-swapped");
    // toàn màn hình video trong khung
    WebChromeClient cc=Shadows.shadowOf(w).getWebChromeClient(); View vid=new View(a); final int[] hid={0};
    cc.onShowCustomView(vid,new WebChromeClient.CustomViewCallback(){public void onCustomViewHidden(){hid[0]++;}}); idle(); assertEquals(p.getWidth(),vid.getWidth());
    shot("back-video"); tap(find("Quay lại")); assertEquals(1,hid[0]); assertNull(find("Quay lại")); assertNull(vid.getParent()); assertEquals(View.VISIBLE,w.getVisibility());
    tap(find("Cách xếp ô")); shot("4-layouts"); tap(find("Trái 1, phải 2")); assertEquals(3,of(PaneView.class).size()); shot("5-stack");
    tap(find("Cách xếp ô")); tap(find("Trái 2, phải 1")); shot("6-stackleft");
    tap(find("Cách xếp ô")); tap(find("Ba ô đều")); shot("7-three");
    tap(find("Cài đặt")); shot("8-settings"); tap(find("Màu Trắng")); shot("9-light"); tap(find("Cột điều khiển bên phải")); shot("10-bottom"); tap(closeBtn()); shot("11-bottom-closed");
    assertSame(w,of(WebView.class).get(0));
    tap(find("Cài đặt")); hit("Bật màn nghỉ ban đêm"); shot("12-night"); tap(find("Màn nghỉ, chạm để quay lại")); assertNull(find("Màn nghỉ, chạm để quay lại"));
    // nhớ trạng thái qua khởi động lại
    Shadows.shadowOf(w).getWebViewClient().doUpdateVisitedHistory(w,"https://m.youtube.com/watch?v=x",false);
    c.pause().stop().destroy(); start();
    assertEquals(3,of(PaneView.class).size()); w=of(WebView.class).get(0); assertEquals("https://m.youtube.com/watch?v=x",Shadows.shadowOf(w).getLastLoadedUrl());
    // web sập không kéo sập app; đóng khung
    int[] q=mid((View)w.getParent()); tapAt(q[0],q[1]); tap(find("Đóng ô đang chọn")); assertEquals(0,of(WebView.class).size());
    c.pause().stop().destroy(); start(); assertEquals(0,of(WebView.class).size());
  }
  void pickOpen(View b) throws Exception { tap(b); for(int i=0;i<50&&of(android.widget.GridView.class).isEmpty();i++){ Thread.sleep(20); idle(); } }
  void choose(String n){ android.widget.GridView g=of(android.widget.GridView.class).get(0); for(int i=0;i<g.getAdapter().getCount();i++) if(((Apps.Item)g.getAdapter().getItem(i)).label.equals(n)){ g.performItemClick(g.getChildAt(i),i,i); idle(); return; } fail("không có "+n); }
  void full(String n){ choose(n); assertNotNull(find("Chạy app ngay trong ô")); tap(find("Mở toàn màn hình")); }
  View closeBtn(){ for(android.widget.ImageView v:of(android.widget.ImageView.class)) if("Đóng".contentEquals(String.valueOf(v.getContentDescription()))) return v; return null; }
  void yt() throws Exception { pickOpen(find("Chọn ứng dụng")); choose("YouTube web"); }
  void install(String pkg,String label) throws Exception { android.content.pm.PackageInfo i=new android.content.pm.PackageInfo(); i.packageName=pkg; i.applicationInfo=new android.content.pm.ApplicationInfo(); i.applicationInfo.packageName=pkg; i.applicationInfo.nonLocalizedLabel=label;
    ShadowPackageManager pm=Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager()); pm.installPackage(i); android.content.ComponentName n=new android.content.ComponentName(pkg,pkg+".Main"); pm.addActivityIfNotPresent(n);
    android.content.IntentFilter f=new android.content.IntentFilter("android.intent.action.MAIN"); f.addCategory("android.intent.category.LAUNCHER"); pm.addIntentFilterForActivity(n,f); }
  PaneView at(int i){ List<PaneView> l=of(PaneView.class); Collections.sort(l,(x,y)->mid(x)[0]+mid(x)[1]/10-mid(y)[0]-mid(y)[1]/10); return l.get(i); }
  View in(PaneView p,String s){ View r=root; root=p; try{ return find(s);} finally{ root=r; } }
  @Test @Config(sdk=34,qualifiers="w1060dp-h782dp-land-198dpi") public void apps() throws Exception {
    install("com.waze","Waze"); install("com.spotify","Spotify"); install("vn.zalo","Zalo"); install("com.google.android.youtube","YouTube"); for(int i=0;i<14;i++) install("x.y"+i,"Ứng dụng số "+i);
    start(); tap(find("Cách xếp ô")); tap(find("Trái 1, phải 2")); shot("apps-empty");
    pickOpen(in(at(0),"Chọn ứng dụng")); shot("apps-list"); full("Waze"); assertEquals("com.waze/.Main",Shadows.shadowOf(a).getNextStartedActivity().getComponent().flattenToShortString()); assertTrue(of(android.widget.GridView.class).isEmpty()); assertNotNull(in(at(0),"Waze"));
    pickOpen(in(at(1),"Chọn ứng dụng")); shot("apps-used"); choose("Waze"); assertEquals("Waze đang ở ô 1, mỗi ứng dụng chỉ đặt được một ô",ShadowToast.getTextOfLatestToast()); assertFalse(of(android.widget.GridView.class).isEmpty());
    full("Spotify"); Shadows.shadowOf(a).getNextStartedActivity(); assertNotNull(in(at(1),"Spotify")); yt(); assertEquals(1,of(WebView.class).size()); shot("apps-three");
    // mở app
    tap(in(at(0),"Mở")); android.content.Intent in=Shadows.shadowOf(a).getNextStartedActivity(); assertEquals("com.waze/.Main",in.getComponent().flattenToShortString());
    // ô ẩn: Spotify sang ô 1 thì ô ẩn phải trống
    tap(find("Cách xếp ô")); tap(find("Một ô")); pickOpen(in(at(0),"Đổi")); full("Spotify"); tap(find("Cách xếp ô")); tap(find("Trái 1, phải 2"));
    int n=0; for(PaneView p:of(PaneView.class)) if(in(p,"Spotify")!=null) n++; assertEquals(1,n); assertNotNull(in(at(1),"Chọn ứng dụng"));
    c.pause().stop().destroy(); start(); assertNotNull(in(at(0),"Spotify")); assertEquals(1,of(WebView.class).size());
    // lối tắt YouTube web, và app YouTube của máy
    tap(in(at(1),"YouTube")); assertEquals("YouTube web đang ở ô 3, mỗi ứng dụng chỉ đặt được một ô",ShadowToast.getTextOfLatestToast()); assertEquals(1,of(WebView.class).size());
    pickOpen(in(at(1),"Chọn ứng dụng")); shot("yt-list"); full("YouTube"); shot("yt-app"); View third=of(WebView.class).get(0); int[] q=mid((View)third.getParent()); tapAt(q[0],q[1]); tap(find("Đóng ô đang chọn")); assertEquals(0,of(WebView.class).size()); shot("yt-empty");
    tap(in(at(1),"YouTube trong ô")); assertEquals(1,of(WebView.class).size()); assertNull(in(at(1),"YouTube"));
    // gỡ app thì ô trống, không lỗi
    c.pause().stop().destroy(); { ShadowPackageManager spm=Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager()); spm.clearIntentFilterForActivity(new android.content.ComponentName("com.spotify","com.spotify.Main")); spm.removePackage("com.spotify"); } start(); assertNotNull(in(at(0),"Chọn ứng dụng"));
    tap(find("Cài đặt")); System.out.println(((android.widget.TextView)of(android.widget.TextView.class).stream().filter(v->v.getText().toString().contains("WebView")).findFirst().get()).getText());
    tap(closeBtn()); PaneMap pm=of(PaneMap.class).get(0); int[] l=new int[2]; pm.getLocationInWindow(l); tapAt(l[0]+pm.getWidth()-3,l[1]+pm.getHeight()-3); idle(); assertEquals("Sơ đồ các ô, đang chọn ô 3",pm.getContentDescription()); shot("select3"); tapAt(l[0]+3,l[1]+3); assertEquals("Sơ đồ các ô, đang chọn ô 1",pm.getContentDescription());
  }
  static class Req extends PermissionRequest { String o; String[] res; String[] got; boolean denied; Req(String o,String... r){this.o=o;res=r;}
    public android.net.Uri getOrigin(){return android.net.Uri.parse(o);} public String[] getResources(){return res;} public void grant(String[] r){got=r;} public void deny(){denied=true;} }
  @Test @Config(sdk=34,qualifiers="w1060dp-h782dp-land-198dpi") public void searchAndMic() throws Exception {
    start(); System.out.println("box dpi "+a.getResources().getDisplayMetrics().densityDpi+" "+root.getWidth()+"x"+root.getHeight());
    tap(find("Tìm video YouTube")); shot("search"); android.widget.EditText e=of(android.widget.EditText.class).get(0); e.setText("đôi mắt & remix"); { android.widget.TextView go=null; for(android.widget.TextView v:of(android.widget.TextView.class)) if("Tìm".contentEquals(v.getText())&&v.isClickable()) go=v; tap(go); }
    assertEquals(0,of(android.widget.EditText.class).size()); WebView w=of(WebView.class).get(0);
    assertEquals("https://m.youtube.com/results?search_query=%C4%91%C3%B4i+m%E1%BA%AFt+%26+remix",Shadows.shadowOf(w).getLastLoadedUrl());
    WebChromeClient cc=Shadows.shadowOf(w).getWebChromeClient(); String A=PermissionRequest.RESOURCE_AUDIO_CAPTURE,V=PermissionRequest.RESOURCE_VIDEO_CAPTURE;
    Req r=new Req("https://evil.example/",A); cc.onPermissionRequest(r); assertTrue(r.denied);
    r=new Req("https://m.youtube.com/",V); cc.onPermissionRequest(r); assertTrue(r.denied);
    r=new Req("https://m.youtube.com/",A); cc.onPermissionRequest(r); assertNull(r.got); assertFalse(r.denied);
    a.onRequestPermissionsResult(1,new String[]{android.Manifest.permission.RECORD_AUDIO},new int[]{-1}); assertTrue(r.denied);
    Shadows.shadowOf(a.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
    r=new Req("https://m.youtube.com/",A,V); cc.onPermissionRequest(r); assertArrayEquals(new String[]{A},r.got);
    tap(find("Cài đặt")); shot("boxset");
  }
  /** Đóng mục con thì về đúng mục trước, giữ chỗ cuộn; chạm ra ngoài và nút Quay lại của máy cũng vậy. */
  @Test @Config(sdk=34,qualifiers="w1060dp-h560dp-land-198dpi") public void trail() throws Exception {
    start(); tap(find("Cài đặt")); android.widget.ScrollView q=box(); q.scrollTo(0,150); assertTrue(q.getScrollY()>100); int y=q.getScrollY(); hit("Bong bóng"); assertEquals(0,box().getScrollY()); hit("Cỡ bong bóng"); assertNotNull(find("Về cỡ gốc")); tap(closeBtn()); assertNotNull(find("Xếp lại chỗ")); a.onBackPressed(); idle(); assertNotNull(find("Tính năng")); assertEquals("giữ chỗ cuộn",y,box().getScrollY());
    hit("Bong bóng"); hit("Mục LANE"); hit("Nhập mã ghép LANE"); assertNotNull(find("9")); tapAt(root.getWidth()-4,6); idle(); assertNotNull(find("Dùng LANE")); hit("Nhập mã ghép LANE"); for(char k:"123456".toCharArray()) hit(""+k); assertNotNull("nhập xong thì về mục LANE",find("Dùng LANE")); assertNotNull(find("Đổi mã ghép LANE")); hit("Mục Chung"); hit("Xếp lại chỗ"); assertNotNull(find("Xếp lại chỗ"));
    a.onBackPressed(); idle(); hit("Chạy app ngay trong ô"); tap(closeBtn()); assertNotNull(find("Tính năng")); a.onBackPressed(); idle(); assertNull(find("Tính năng")); tap(find("Cài đặt")); assertEquals("mở mới thì ở đầu trang",0,box().getScrollY()); a.onBackPressed(); idle();
    tap(find("Cách xếp ô")); hit("Quản lý bong bóng"); a.onBackPressed(); idle(); assertNotNull(find("Đảo vị trí")); a.onBackPressed(); idle(); assertNull(find("Đảo vị trí")); Drive.get(a).lane.setCode("");
  }
  android.widget.ScrollView box(){ List<android.widget.ScrollView> l=of(android.widget.ScrollView.class); return l.get(l.size()-1); }
  /** Mỗi loại một nguồn: bật cái này thì cái kia tắt; dữ liệu của nguồn tắt không được hiện. */
  @Test @Config(sdk=34,qualifiers=P) public void sources() throws Exception {
    start(); data(); Drive d=Drive.get(a); BubblePrefs p=new BubblePrefs(a); d.waze.state=WazeLink.LIVE; d.waze.read(route(3,420)); d.onWaze(); idle(); assertEquals(60,lim()); assertNotNull(bub("nav"));
    bubbles("WZ"); shot("tab-wz"); hit("Mục GF"); shot("tab-gf0"); assertNotNull(find("Bật lên thì WZ tự tắt")); assertNull("đang tắt thì không bày thêm",find("Biển báo và giới hạn tốc độ")); hit("Dùng GOFA"); assertTrue(p.using("gf")); assertFalse(p.using("wz")); assertNotNull(find("WZ đang tắt")); shot("tab-gf1"); d.waze.read(route(3,420)); d.onWaze(); idle(); assertEquals("nguồn tắt không được hiện",0,lim()); assertNull(bub("nav")); assertNull(bub("eta"));
    { Bundle b=new Bundle(); b.putInt("limit",50); b.putStringArrayList("lines",new ArrayList<>(Arrays.asList("Thông báo: Giới hạn 50 km/h","Màn tv_speed: 47"))); d.gofa.take(GofaLink.LIVE,b); idle(); } assertEquals(50,lim()); hit("Mục GF"); assertNotNull(find("Màn tv_speed: 47")); shot("tab-gf2"); { Bundle b=new Bundle(); b.putInt("limit",250); d.gofa.take(GofaLink.LIVE,b); idle(); } assertEquals("số vô lý thì bỏ",0,lim());
    hit("Mục WZ"); hit("Dùng Waze Mod"); assertTrue(p.using("wz")); assertFalse(p.using("gf")); hit("Dùng Waze Mod"); assertNotNull(find("Đang tắt cả hai")); assertFalse(WazeWake.needed(a)); hit("Dùng Waze Mod");
    hit("Mục LANE"); assertNotNull(find("xADAS đang tắt")); shot("tab-lane"); LaneLink.State l=new LaneLink.State(); l.run=l.scan=true; l.dist=30; l.say="Xe trước"; d.lane.state=LaneLink.LIVE; d.lane.now=l; d.onLane(); idle(); assertNotNull(bub("lane")); assertNotNull(find("30 m")); hit("Mục xADAS"); hit("Dùng xADAS"); shot("tab-xadas"); assertFalse(p.using("lane")); assertNull(bub("lane"));
    Parcel q=Parcel.obtain(); for(int v:new int[]{28,1,12,0,2,0,25}) q.writeInt(v); q.setDataPosition(0); LaneLink.State x=XadasLink.read(q); assertEquals(2,x.level); assertEquals(25,x.gap); d.xadas.now=x; d.onXadas(); idle(); assertNotNull(find("12 m")); while(closeBtn()!=null) tap(closeBtn()); tap(bub("lane")); shot("xadas-bub"); assertTrue(says("Nên giữ ít nhất 25 m")); noOverlap(); q=Parcel.obtain(); for(int v:new int[]{28,2,12,0,2,0,25}) q.writeInt(v); q.setDataPosition(0); assertNull("tạm dừng thì không hiện số cũ",XadasLink.read(q));
    c.pause().stop().destroy(); start(); assertTrue(new BubblePrefs(a).using("xadas"));
  }
  /** xADAS giả: hỏi phiên bản, xin nhận tin, bị từ chối rồi được cho phép. */
  @Test @Config(sdk=34,qualifiers=P) public void xadasLink() throws Exception {
    ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication()); ShadowPackageManager pm=Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager()); android.content.ComponentName n=new android.content.ComponentName("com.kaibatech.drivedeck.xadas","x.Link"); pm.addServiceIfNotPresent(n); pm.addIntentFilterForService(n,new android.content.IntentFilter("com.kaibatech.drivedeck.xadas.action.BIND_LINK"));
    final IBinder[] cb={null}; final int[] ok={2}; Binder fake=new Binder(){ protected boolean onTransact(int code,Parcel in,Parcel out,int fl){ in.enforceInterface("com.kaibatech.drivedeck.xadas.link.IXadasLink"); out.writeNoException(); if(code==1) out.writeInt(1); if(code==2){ cb[0]=in.readStrongBinder(); out.writeInt(ok[0]); } if(code==4){ out.writeInt(1); for(int v:new int[]{28,1,33,0,1,0,20}) out.writeInt(v); } return true; } }; sa.setComponentNameAndServiceForBindService(n,fake);
    start(); BubblePrefs p=new BubblePrefs(a); XadasLink x=Drive.get(a).xadas; assertNull("chưa chọn thì không nối",cb[0]); p.use("xadas",true); Drive.get(a).sources(); idle(); assertEquals(XadasLink.NEED_ACCESS,x.state); assertNull(bub("lane"));
    Parcel q=Parcel.obtain(); q.writeInterfaceToken("com.kaibatech.drivedeck.xadas.link.IXadasLinkListener"); q.writeInt(1); cb[0].transact(3,q,null,1); idle(); assertEquals(XadasLink.LIVE,x.state); assertNotNull(find("33 m"));
    q=Parcel.obtain(); q.writeInterfaceToken("com.kaibatech.drivedeck.xadas.link.IXadasLinkListener"); q.writeInt(1); for(int v:new int[]{28,3,0,0,0,0,0}) q.writeInt(v); cb[0].transact(1,q,null,1); idle(); assertNull("mất camera",bub("lane")); p.use("lane",true); Drive.get(a).sources(); idle(); assertNull(x.now);
  }
  /** Bàn phím riêng: Telex, gợi ý, từ, xoá, đổi bảng, nhớ câu đã tìm. */
  @Test @Config(sdk=34,qualifiers=P) public void board() throws Exception {
    start(); tap(find("Tìm video YouTube")); shot("kb-0"); android.widget.EditText e=of(android.widget.EditText.class).get(0); assertFalse(e.getShowSoftInputOnFocus()); View q=find("q"); assertTrue("phím đủ to "+q.getHeight()+"/"+q.getWidth(),q.getHeight()>=55*q.getResources().getDisplayMetrics().density&&q.getWidth()>=70*q.getResources().getDisplayMetrics().density);
    for(char k:"nhacj tre".toCharArray()) if(k==' ') tap(find("Dấu cách")); else tap(find(""+k)); assertEquals("nhạc tre",e.getText().toString()); assertNotNull(find("nhạc trẻ mới nhất")); shot("kb-1"); tap(find("r")); assertEquals("nhạc trẻ",e.getText().toString()); tap(find("Xoá")); assertEquals("nhạc tr",e.getText().toString()); tap(find("trẻ")); assertEquals("nhạc trẻ ",e.getText().toString());
    tap(find("123")); shot("kb-2"); tap(find("9")); assertEquals("nhạc trẻ 9",e.getText().toString()); tap(find("ABC")); e.setSelection(4); tap(find("Đang gõ Telex, bấm để gõ không dấu")); tap(find("s")); assertEquals("nhạcs trẻ 9",e.getText().toString()); assertEquals(5,e.getSelectionEnd()); hit("Đang gõ không dấu, bấm để gõ Telex");
    e.setText(""); idle(); assertNotNull(find("nhạc trẻ remix")); tap(find("nhạc trẻ remix")); assertTrue(of(SearchBoard.class).isEmpty()); assertTrue(Shadows.shadowOf(of(WebView.class).get(0)).getLastLoadedUrl().contains("remix"));
    tap(find("Tìm video YouTube")); { SearchBoard b=of(SearchBoard.class).get(0); for(android.widget.TextView v:of(android.widget.TextView.class)) if(v.getText().toString().equals("nhạc trẻ remix")){ int[] m=mid(v); assertTrue("câu vừa tìm đứng đầu",m[0]<root.getWidth()/3); break; } } a.onBackPressed(); idle(); assertTrue(of(SearchBoard.class).isEmpty());
    assertEquals(Arrays.asList("nhạc trẻ","nhạc trẻ 2026"),SearchBoard.parse("[\"nhạc tr\",[\"nhạc trẻ\",\"nhạc trẻ 2026\"],[],{}]"));
    for(String z:new String[]{"w800dp-h480dp-land-mdpi","w640dp-h360dp-land-xhdpi","w1280dp-h720dp-land-mdpi"}){ c.pause().stop().destroy(); RuntimeEnvironment.setQualifiers(z); start(); tap(find("Tìm video YouTube")); View b=of(SearchBoard.class).get(0); int[] m=new int[2]; b.getLocationInWindow(m); assertTrue(z+" tràn "+m[1],m[1]>=0&&m[1]+b.getHeight()<=root.getHeight()); View g=find("Tìm"); int[] w=mid(g); assertTrue(w[1]+g.getHeight()/2<=root.getHeight()); assertEquals(z+" hàng cuối bị cắt",find("q").getHeight(),g.getHeight(),1); shot("kb-"+z.substring(0,4)); }
  }
  /** Kéo gần bong bóng khác thì thẳng mép với nó và có vạch vàng; sáu màu đều đọc được chữ. */
  @Test @Config(sdk=34,qualifiers=P) public void align() throws Exception {
    start(); pickOpen(in(at(0),"Chọn ứng dụng")); choose("YouTube web"); data(); BubbleView s=bub("speed"),r=bub("air"); PaneView p0=at(0); int[] l=new int[2]; p0.getLocationInWindow(l); int[] m=cen(r); press(r); int x=l[0]+p0.getWidth()/4,y=l[1]+p0.getHeight()/4; moveTo(m,x,y); touch(down,1,x,y); idle(); int left=cen(r)[0]-r.getWidth()/2; m=cen(s); int to=left+s.getWidth()/2+12,ty=cen(r)[1]+r.getHeight()/2+s.getHeight()/2+25; press(s); moveTo(m,to,ty); Bubbles.Slots g=of(Bubbles.Slots.class).get(0); assertNotNull("có vạch vàng",g.guide); { Bitmap q=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888); root.draw(new Canvas(q)); try(java.io.FileOutputStream f=new java.io.FileOutputStream("shots/align-drag.png")){ q.compress(Bitmap.CompressFormat.PNG,100,f);} } touch(down,1,to,ty); idle(); assertEquals("thẳng mép trái",left,cen(s)[0]-s.getWidth()/2,1); noOverlap(); shot("align"); c.pause().stop().destroy(); start(); data(); idle(); assertEquals(left,cen(bub("speed"))[0]-bub("speed").getWidth()/2,2);
    for(int i=0;i<6;i++){ Theme t=Theme.ALL[i]; for(int[] q:new int[][]{{t.ink,t.bg},{t.ink,t.pane},{t.accent,t.pane},{t.accent,t.bg},{t.onAccent,t.accent},{t.quiet,t.pane},{t.quiet,t.bg}}) assertTrue(i+" tương phản "+Integer.toHexString(q[0])+"/"+Integer.toHexString(q[1])+" "+con(q[0],q[1]),con(q[0],q[1])>=(q[0]==t.accent?3:4.5)); }
    String[] n={"Trắng","Đen","Vàng nhạt","Đỏ mận","Xanh dương nhạt","Xanh lá"}; for(int i=0;i<6;i++){ if(find("Tính năng")==null) tap(find("Cài đặt")); tap(find("Màu "+n[i])); assertNotNull(find(n[i])); shot("theme"+i); } c.pause().stop().destroy(); start(); assertEquals(5,new Store(a).theme);
    android.content.SharedPreferences o=a.getSharedPreferences("evlauncher",0); for(int[] k:new int[][]{{0,1},{1,5},{2,0}}){ o.edit().remove("paint").putInt("theme",k[0]).commit(); assertEquals("đổi từ bản cũ",k[1],new Store(a).theme); }
  }
  static double lum(int c){ double[] v={Color.red(c)/255.,Color.green(c)/255.,Color.blue(c)/255.}; for(int i=0;i<3;i++) v[i]=v[i]<=.03928?v[i]/12.92:Math.pow((v[i]+.055)/1.055,2.4); return .2126*v[0]+.7152*v[1]+.0722*v[2]; }
  static double con(int a,int b){ double x=lum(a),y=lum(b); return (Math.max(x,y)+.05)/(Math.min(x,y)+.05); }
  /** Nói hoặc gõ nơi đến: vẽ đường trên Google Maps, rồi giao cho Waze dẫn và tự quay về. */
  @Test @Config(sdk=34,qualifiers=P) public void guideTo() throws Exception {
    WazeWake.reset(); ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication()); start(); BubblePrefs bp=new BubblePrefs(a); bp.set(BubblePrefs.WAKE,false);
    android.content.Intent heard=new android.content.Intent().putStringArrayListExtra("android.speech.extra.RESULTS",new ArrayList<>(Arrays.asList("dẫn đường đến chợ Bến Thành")));
    a.onActivityResult(2,-1,heard); idle(); assertEquals("mở Maps vào ô trống",1,of(MapsView.class).size()); MapsView mv=of(MapsView.class).get(0); WebView w=(WebView)mv.getChildAt(0); assertTrue(Shadows.shadowOf(w).getLastLoadedUrl().contains("/maps/dir/?api=1")); assertNotNull(find("chợ Bến Thành")); shot("maps-go"); View go=find("Dẫn bằng Waze"); { int[] bl=new int[2]; ((View)go.getParent()).getLocationInWindow(bl); for(BubbleView b:of(BubbleView.class)) assertTrue(b.id+" che dòng nơi đến",cen(b)[1]+b.getHeight()/2<=bl[1]||cen(b)[0]-b.getWidth()/2>=bl[0]+mv.getWidth()); } assertEquals("dòng không đè lên bản đồ",((View)go.getParent()).getHeight(),((android.widget.FrameLayout.LayoutParams)w.getLayoutParams()).bottomMargin);
    // ô bản đồ đang chọn thì Tìm là tìm nơi, và đổi qua lại được
    int[] q=mid(mv); tapAt(q[0],q[1]); tap(find("Tìm video YouTube")); assertNotNull(find("Đang tìm trên Google Maps, bấm để tìm YouTube")); assertNotNull(find("trạm sạc VinFast")); assertNotNull(find("chợ Bến Thành")); shot("kb-place"); hit("trạm sạc VinFast"); assertTrue(Shadows.shadowOf(w).getLastLoadedUrl().contains("/maps/search/?api=1")); assertEquals(1,of(MapsView.class).size());
    tap(find("Tìm video YouTube")); hit("Đang tìm trên Google Maps, bấm để tìm YouTube"); assertNotNull(find("nhạc vàng")); shot("kb-switch"); hit("nhạc vàng"); assertEquals("bài hát thì sang ô YouTube",2,of(WebView.class).size());
    install("com.waze","Waze"); ShadowSettings.setCanDrawOverlays(true); while(sa.getNextStartedActivity()!=null){} hit("Dẫn bằng Waze"); android.content.Intent i=sa.getNextStartedActivity(); assertEquals("com.waze",i.getPackage()); assertTrue(i.getDataString(),i.getDataString().startsWith("https://waze.com/ul?q=tr%E1%BA%A1m")); assertTrue(WazeWake.active()); c.pause().stop(); secs(20); assertNull("chưa bấm đi thì ở lại Waze",sa.getNextStartedActivity());
    Drive.get(a).waze.state=WazeLink.LIVE; Drive.get(a).waze.read(route(3,420)); assertNotNull(Drive.get(a).waze.route); secs(4); i=sa.getNextStartedActivity(); assertNotNull("Waze dẫn rồi thì tự về",i); assertEquals(MainActivity.class.getName(),i.getComponent().getClassName()); secs(5); assertFalse(WazeWake.active()); assertNull(sa.getNextStartedActivity());
    c.restart().start().resume(); idle(); assertNull("Waze dẫn thì bản đồ trơn",find("Dẫn bằng Waze")); assertFalse(Shadows.shadowOf(w).getLastLoadedUrl().contains("/dir/")); assertNotNull(find("Chưa chọn nơi đến"));
    c.pause().stop().destroy(); start(); idle(); assertEquals(1,of(MapsView.class).size());
  }
  /** Nói bằng app nào thì app đó dẫn; bóng theo app đang dẫn. */
  @Test @Config(sdk=34,qualifiers=P) public void lead() throws Exception {
    WazeWake.reset(); install("com.waze","Waze"); install("com.google.android.apps.maps","Maps"); ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication()); start(); BubblePrefs bp=new BubblePrefs(a); bp.set(BubblePrefs.WAKE,false); data(); Drive d=Drive.get(a); d.waze.state=WazeLink.LIVE; d.waze.read(route(3,420)); d.onWaze(); idle(); assertNotNull(bub("nav")); assertNotNull(bub("eta"));
    while(sa.getNextStartedActivity()!=null){} a.onActivityResult(2,-1,new android.content.Intent().putStringArrayListExtra("android.speech.extra.RESULTS",new ArrayList<>(Arrays.asList("dẫn đường đến chợ Bến Thành bằng ggmap")))); idle();
    android.content.Intent i=sa.getNextStartedActivity(); assertNotNull(i); assertEquals("com.google.android.apps.maps",i.getPackage()); assertTrue(i.getDataString(),i.getDataString().startsWith("google.navigation:q=ch")); assertTrue(bp.mapsLead()); assertNull("bóng rẽ của Waze nghỉ",bub("nav")); assertNull(bub("eta")); assertNotNull(bub("speed"));
    c.resume(); idle(); tap(find("Cài đặt")); shot("lead-1"); assertNotNull(find("Dẫn đường bằng")); hit("Waze"); assertFalse(bp.mapsLead()); idle(); assertNotNull(bub("nav")); shot("lead-0"); hit("YouTube hết bài thì tự sang bài tiếp"); assertFalse(Store.flag(a,Store.NEXT,true)); hit("YouTube hết bài thì tự sang bài tiếp"); assertTrue(Store.flag(a,Store.NEXT,true)); while(closeBtn()!=null) tap(closeBtn());
    // nút Bắt đầu của trang Maps
    onMaps(); MapsView mv=of(MapsView.class).get(0); mv.go("Nhà thờ Đức Bà",true); idle(); mv.onStart(); idle(); do i=sa.getNextStartedActivity(); while(i!=null&&i.getPackage()==null); assertNotNull(i); assertEquals("com.google.android.apps.maps",i.getPackage()); assertTrue(i.getDataString(),i.getDataString().startsWith("google.navigation:q=Nh"));
    // trang địa điểm: trang gọi app trễ nên không còn dấu bấm tay, vẫn phải mở được
    secs(3); SystemClock.sleep(3000); c.resume(); idle(); WebView w=(WebView)mv.getChildAt(0); w.loadUrl("https://www.google.com/maps/place/66+Tr%E1%BA%A7n+Minh+Quy%E1%BB%81n/@10.7,106.6,17z"); android.webkit.WebViewClient wc=Shadows.shadowOf(w).getWebViewClient(); while(sa.getNextStartedActivity()!=null){}
    android.webkit.WebResourceRequest rq=(android.webkit.WebResourceRequest)java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{android.webkit.WebResourceRequest.class},(o,me,ar)->me.getName().equals("getUrl")?android.net.Uri.parse("intent://maps.google.com/maps?x=1#Intent;scheme=https;package=com.google.android.apps.maps;end"):me.getName().equals("isForMainFrame"));
    SystemClock.sleep(6000); assertTrue(wc.shouldOverrideUrlLoading(w,rq)); assertNull("không ai bấm thì thôi",sa.getNextStartedActivity()); int[] mm=mid(w); long tt=SystemClock.uptimeMillis(); w.dispatchTouchEvent(MotionEvent.obtain(tt,tt,0,20,20,0)); w.dispatchTouchEvent(MotionEvent.obtain(tt,tt,1,20,20,0)); assertTrue(wc.shouldOverrideUrlLoading(w,rq)); idle(); do i=sa.getNextStartedActivity(); while(i!=null&&i.getPackage()==null); assertNotNull(i); assertTrue(i.getDataString(),i.getDataString().startsWith("google.navigation:q=66%20Tr"));
  }
  /** Chọn ô Google Maps thì ‹ › điều khiển bản đồ, nói nơi đến rồi 5 giây sau tự đi. */
  void tick(int n){ for(int i=0;i<n;i++){ SystemClock.sleep(1); Shadows.shadowOf(Looper.getMainLooper()).idleFor(100,java.util.concurrent.TimeUnit.MILLISECONDS); } }
  void tapKey(int code){ long t=SystemClock.uptimeMillis(); a.dispatchKeyEvent(new android.view.KeyEvent(t,t,0,code,0)); a.dispatchKeyEvent(new android.view.KeyEvent(t,t+60,1,code,0)); }
  boolean holdKey(int code,long ms){ long t=SystemClock.uptimeMillis(); a.dispatchKeyEvent(new android.view.KeyEvent(t,t,0,code,0)); int r=1; for(long k=500;k<=ms;k+=50) a.dispatchKeyEvent(new android.view.KeyEvent(t,t+k,0,code,r++)); a.dispatchKeyEvent(new android.view.KeyEvent(t,t+ms+10,1,code,0)); return true; }
  void hear(String w){ a.onActivityResult(2,-1,new android.content.Intent().putStringArrayListExtra("android.speech.extra.RESULTS",new ArrayList<>(Arrays.asList(w)))); idle(); }
  void mapPane(MapsView mv){ int[] q=new int[2]; mv.getLocationInWindow(q); tapAt(q[0]+mv.getWidth()/2,q[1]+mv.getHeight()/2); }
  android.content.Intent to(ShadowApplication sa,String pkg){ android.content.Intent i; do i=sa.getNextStartedActivity(); while(i!=null&&!pkg.equals(i.getPackage())); return i; }
  @Test @Config(sdk=34,qualifiers=P) public void steer() throws Exception {
    WazeWake.reset(); install("com.waze","Waze"); ShadowSettings.setCanDrawOverlays(true); ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication()); start(); new BubblePrefs(a).set(BubblePrefs.WAKE,false); yt(); WebView y=of(WebView.class).get(0); ShadowWebView sy=Shadows.shadowOf(y); tap(find("Google Maps")); idle(); MapsView mv=of(MapsView.class).get(0); WebView w=(WebView)mv.getChildAt(0); ShadowWebView sw=Shadows.shadowOf(w); shot("steer-0");
    ShadowPackageManager pm=Shadows.shadowOf(a.getPackageManager()); android.content.ComponentName sp=new android.content.ComponentName("x.say","x.say.Say"); pm.addActivityIfNotPresent(sp); pm.addIntentFilterForActivity(sp,new android.content.IntentFilter("android.speech.action.RECOGNIZE_SPEECH"){{ addCategory("android.intent.category.DEFAULT"); }});
    MediaKeys k=media(); k.state(2); mapPane(mv); String was=String.valueOf(sy.getLastEvaluatedJavascript()); int bar=((android.widget.FrameLayout.LayoutParams)w.getLayoutParams()).bottomMargin; assertTrue(bar>0);
    tapKey(88); assertFalse(mv.open()); assertEquals("‹  Ẩn bảng",ShadowToast.getTextOfLatestToast()); assertNotNull(find("Hiện bảng")); sw.getLastEvaluatedJavascriptCallback().onReceiveValue("0.25"); idle(); int m=((android.widget.FrameLayout.LayoutParams)w.getLayoutParams()).bottomMargin; assertTrue("trang cao hơn ô "+m,m<bar-50); shot("steer-1"); SystemClock.sleep(2500);
    tapKey(87); assertTrue(mv.open()); assertEquals(bar,((android.widget.FrameLayout.LayoutParams)w.getLayoutParams()).bottomMargin); assertEquals("không đổi bài",was,String.valueOf(sy.getLastEvaluatedJavascript())); SystemClock.sleep(2500);
    holdKey(87,3200); assertEquals("Chưa có nơi đến. Bấm › › rồi nói nơi muốn đến",ShadowToast.getTextOfLatestToast()); SystemClock.sleep(2500); while(sa.getNextStartedActivity()!=null){}
    // hai lần › là nói; nói xong thì đếm, ‹ là huỷ
    tapKey(87); SystemClock.sleep(1500); tapKey(87); idle(); android.content.Intent i; do i=sa.getNextStartedActivity(); while(i!=null&&!"android.speech.action.RECOGNIZE_SPEECH".equals(i.getAction())); assertNotNull("mở nghe",i); hear("chợ Bến Thành"); assertTrue(sw.getLastLoadedUrl(),sw.getLastLoadedUrl().contains("/maps/dir/?api=1")); assertTrue(mv.counting()); assertTrue(says("Tự đi sau")); assertNotNull(find("Đi ngay")); shot("steer-2");
    tapKey(88); assertFalse(mv.counting()); assertTrue(String.valueOf(ShadowToast.getTextOfLatestToast()).startsWith("‹  Chưa đi")); assertEquals(was,String.valueOf(sy.getLastEvaluatedJavascript())); secs(7); assertNull(to(sa,"com.waze"));
    // không đụng gì thì tự đi, nút về lại cho nhạc
    tapKey(87); tapKey(87); assertEquals("cùng lúc chỉ tính một",true,mv.open()); SystemClock.sleep(300); tapKey(87); idle(); hear("chợ Bến Thành"); assertTrue(mv.counting()); secs(6); i=to(sa,"com.waze"); assertNotNull("tự đi",i); assertTrue(i.getDataString().startsWith("https://waze.com/ul?q=ch")); k.state(2); tapKey(87); assertTrue("về lại đổi bài",String.valueOf(sy.getLastEvaluatedJavascript()).endsWith("key('next')")); WazeWake.reset();
    // giữ › ba giây là đi, thả sớm thì chưa; chạm bản đồ thì thôi đếm
    mapPane(mv); mv.go("Nhà thờ Đức Bà",true); idle(); SystemClock.sleep(2500); holdKey(87,1500); assertNull(to(sa,"com.waze")); assertTrue(String.valueOf(ShadowToast.getTextOfLatestToast()).startsWith("Giữ tiếp")); SystemClock.sleep(2500); holdKey(87,3200); assertNotNull("giữ đủ thì đi",to(sa,"com.waze")); WazeWake.reset();
    mapPane(mv); mv.go("Nhà thờ Đức Bà",true); mv.count(); long t=SystemClock.uptimeMillis(); w.dispatchTouchEvent(MotionEvent.obtain(t,t,0,20,20,0)); w.dispatchTouchEvent(MotionEvent.obtain(t,t,1,20,20,0)); assertFalse(mv.counting()); mv.count(); tap(find("Cài đặt")); assertFalse("mở Cài đặt thì thôi đếm",mv.counting()); while(closeBtn()!=null) tap(closeBtn()); mapPane(mv); mv.count(); hit("Đi ngay"); assertNotNull(to(sa,"com.waze")); WazeWake.reset();
    // ‹ ‹ vẫn dừng nhạc; tắt trong trang nút vô lăng thì đổi bài như cũ
    mapPane(mv); k.state(2); SystemClock.sleep(2500); tapKey(88); SystemClock.sleep(900); tapKey(88); assertTrue(String.valueOf(sy.getLastEvaluatedJavascript()).endsWith("key('pause')")); secs(3);
    tap(find("Cài đặt")); hit("Nút vô lăng"); shot("steer-set"); hit("Đang bật: ‹ › điều khiển ô Google Maps"); assertNotNull(find("Ô Google Maps dùng ‹ ›: đang tắt")); while(closeBtn()!=null) tap(closeBtn()); k.state(1); k.state(2); SystemClock.sleep(2500); tapKey(87); assertTrue(String.valueOf(sy.getLastEvaluatedJavascript()).endsWith("key('next')"));
  }
  /** Vẽ đường xong thì bảng tự ẩn một lần; kéo bản đồ không làm bảng hiện lại. */
  @Test @Config(sdk=34,qualifiers=P) public void sheet() throws Exception {
    start(); tap(find("Google Maps")); idle(); MapsView mv=of(MapsView.class).get(0); WebView w=(WebView)mv.getChildAt(0); ShadowWebView sw=Shadows.shadowOf(w); android.webkit.WebViewClient wc=sw.getWebViewClient(); assertNull(find("Dẫn bằng Waze"));
    String p="https://www.google.com/maps/place/Ch%E1%BB%A3+B%E1%BA%BFn+Th%C3%A0nh/@10.77,106.69,17z"; w.loadUrl(p); wc.doUpdateVisitedHistory(w,p,false); idle(); assertNotNull(find("Chợ Bến Thành")); assertNotNull(find("Dẫn bằng Waze")); assertTrue(mv.open()); mv.hide(); w.loadUrl(p.replace("17z","15z")); wc.doUpdateVisitedHistory(w,w.getUrl(),false); idle(); assertFalse("kéo bản đồ thì vẫn ẩn",mv.open()); mv.show();
    String d="https://www.google.com/maps/dir/10.72,106.70/Ch%E1%BB%A3+B%E1%BA%BFn+Th%C3%A0nh/@10.75,106.69,14z"; w.loadUrl(d); wc.doUpdateVisitedHistory(w,d,false); secs(2); assertTrue(sw.getLastEvaluatedJavascript().contains("elementFromPoint")); sw.getLastEvaluatedJavascriptCallback().onReceiveValue("0"); assertTrue("chưa thấy bảng thì chờ",mv.open()); secs(1); sw.getLastEvaluatedJavascriptCallback().onReceiveValue("0.28"); assertFalse(mv.open()); mv.show(); wc.doUpdateVisitedHistory(w,d,false); secs(3); assertTrue("mở lại thì để yên",mv.open()); shot("sheet-route"); mv.hide(); sw.getLastEvaluatedJavascriptCallback().onReceiveValue("0.28"); idle(); int m0=((android.widget.FrameLayout.LayoutParams)w.getLayoutParams()).bottomMargin; tap(find("Cách xếp ô")); tap(find("Trên dưới")!=null?find("Trên dưới"):find("Trái 2, phải 1")); while(closeBtn()!=null) tap(closeBtn()); if(find("Đảo vị trí")!=null) a.onBackPressed(); idle(); assertFalse(mv.open()); sw.getLastEvaluatedJavascriptCallback().onReceiveValue("0.28"); idle(); int m1=((android.widget.FrameLayout.LayoutParams)w.getLayoutParams()).bottomMargin; System.out.println("đo lại "+m0+" -> "+m1+" cao "+mv.getHeight()); assertTrue("ô thấp hơn thì đẩy ít hơn",mv.getHeight()>800||m1>m0);
  }
  /** Google Maps dẫn ở phía sau: mặc định ở lại app, bật thì 10 giây sau tự về. */
  @Test @Config(sdk=34,qualifiers=P) public void mapsBack() throws Exception {
    WazeWake.reset(); install("com.google.android.apps.maps","Maps"); ShadowSettings.setCanDrawOverlays(true); ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication()); start(); data(); BubblePrefs bp=new BubblePrefs(a); bp.set(BubblePrefs.WAKE,false); bp.mapsLead(true); tap(find("Google Maps")); idle(); MapsView mv=of(MapsView.class).get(0); WebView w=(WebView)mv.getChildAt(0);
    mv.go("Chợ Bến Thành",true); idle(); hit("Dẫn bằng Google Maps"); assertNotNull(to(sa,"com.google.android.apps.maps")); assertFalse(WazeWake.active()); assertFalse(Shadows.shadowOf(w).getLastLoadedUrl().contains("/dir/"));
    c.resume(); idle(); tap(find("Cài đặt")); hit("Google Maps dẫn ở phía sau, tự về EVLauncher"); assertTrue(bp.mapsBack()); shot("back-set"); while(closeBtn()!=null) tap(closeBtn());
    mv.go("Chợ Bến Thành",true); idle(); hit("Dẫn bằng Google Maps"); assertNotNull(to(sa,"com.google.android.apps.maps")); assertTrue(WazeWake.active()); assertTrue("giữ đường trên ô web",Shadows.shadowOf(w).getLastLoadedUrl().contains("/dir/")); c.pause().stop(); secs(7); assertNull(sa.getNextStartedActivity()); secs(4); android.content.Intent i=sa.getNextStartedActivity(); assertNotNull("tự về",i); assertEquals(MainActivity.class.getName(),i.getComponent().getClassName());
    c.restart().start().resume(); idle(); assertFalse(WazeWake.active()); assertNotNull(find("Đã giao cho Google Maps dẫn")); shot("back-nav"); hit("Mở Google Maps"); assertNotNull(sa.getNextStartedActivity()); mv.go("Nhà thờ Đức Bà",true); idle(); assertNotNull(find("Dẫn bằng Google Maps")); WazeWake.reset();
  }
  /** Ô Maps hẹp hay rộng, chạm vẫn phải tới trang; chỉ bong bóng, nút lui và đường chia được giữ chạm. */
  @Test @Config(sdk=34,qualifiers=P) public void reach() throws Exception {
    start(); data(); Drive d=Drive.get(a); d.waze.state=WazeLink.LIVE; d.waze.read(route(3,420)); d.onWaze(); idle(); tap(find("Google Maps")); idle(); shot("reach"); MapsView mv=of(MapsView.class).get(0); View w=new View(a); mv.addView(w,1,new android.widget.FrameLayout.LayoutParams(-1,-1)); idle(); final int[] got={0};
    java.lang.reflect.Field li=View.class.getDeclaredField("mListenerInfo"); li.setAccessible(true);
    for(int k=0;k<3;k++){
      if(k>0){ View h=find("Đường chia, kéo để đổi độ rộng"); int[] m=cen(h); int by=k==1?-300:600; press(h); moveTo(m,m[0]+by,m[1]); touch(down,1,m[0]+by,m[1]); idle(); }
      w.setOnTouchListener((v,e)->{ if(e.getActionMasked()==0) got[0]++; return true; });
      int[] l=new int[2]; w.getLocationInWindow(l); got[0]=0; int n=0; StringBuilder s=new StringBuilder();
      for(int y=10;y<w.getHeight();y+=24){ for(int x=6;x<w.getWidth();x+=24){ n++; int was=got[0]; long q=SystemClock.uptimeMillis(); MotionEvent e=MotionEvent.obtain(q,q,0,l[0]+x,l[1]+y,0); a.dispatchTouchEvent(e); a.dispatchTouchEvent(MotionEvent.obtain(q,q,3,l[0]+x,l[1]+y,0)); s.append(got[0]>was?'.':'#'); } s.append('\n'); }
      System.out.println("Ô rộng "+w.getWidth()+": tới trang "+got[0]+"/"+n+"\n"+s); shot("reach"+k); assertTrue(got[0]>n*.5);
    }
  }
  void onMaps(){ a.onActivityResult(2,-1,new android.content.Intent().putStringArrayListExtra("android.speech.extra.RESULTS",new ArrayList<>(Arrays.asList("dẫn đường đến chợ Bến Thành")))); idle(); if(of(MapsView.class).isEmpty()){ a.onMaps(at(0)); idle(); } }
  /** Kéo đường chia thì bong bóng vẫn ở ô cũ, ô hẹp thì thu nhỏ. */
  @Test @Config(sdk=34,qualifiers=P) public void stay() throws Exception {
    start(); data(); BubblePrefs p=new BubblePrefs(a); Bubbles bs=of(BubbleLayer.class).get(0).bubbles; p.move("in","speed",.1f,.5f,0,0,0); p.move("in","air",.1f,.1f,1,0,0); bs.seat(false); idle(); int[] was=cen(bub("speed")),wa=cen(bub("air")); PaneView p0=at(0); int w0=p0.getWidth(); shot("stay-0");
    View h=find("Đường chia, kéo để đổi độ rộng"); int[] m=cen(h); press(h); moveTo(m,m[0]-w0,m[1]); touch(down,1,m[0]-w0,m[1]); idle(); assertTrue(p0.getWidth()<w0); int[] l=new int[2]; p0.getLocationInWindow(l); for(String id:new String[]{"speed","air"}){ BubbleView b=bub(id); assertTrue(id+" ra khỏi ô",cen(b)[0]-ww(b)/2>=l[0]-1&&cen(b)[0]+ww(b)/2<=l[0]+p0.getWidth()+1); } noOverlap(); shot("stay-1");
    h=find("Đường chia, kéo để đổi độ rộng"); int[] k=cen(h); press(h); moveTo(k,m[0],m[1]); touch(down,1,m[0],m[1]); idle(); assertEquals(1f,bub("speed").getScaleX(),.01); assertEquals(was[0],cen(bub("speed"))[0],6); assertEquals(wa[0],cen(bub("air"))[0],6); noOverlap();
  }
  /** Nhật ký nút: thấy tín hiệu thô, việc đã làm, và cập nhật ngay khi đang mở trang. */
  @Test @Config(sdk=34,qualifiers=P) public void keyLog() throws Exception {
    start(); tap(find("Cài đặt")); hit("Nhật ký nút vô lăng"); assertNotNull(find("Chưa nhận nút nào")); while(closeBtn()!=null) tap(closeBtn());
    a.dispatchKeyEvent(key(0,87)); assertTrue(media().log(),media().log().contains("không nhận, chưa thấy video")); a.dispatchKeyEvent(key(0,29)); assertFalse("không ghi phím chữ",media().log().contains("Mã 29"));
    yt(); MediaKeys k=media(); k.state(2); a.dispatchKeyEvent(key(0,88)); a.dispatchKeyEvent(key(1,88)); SystemClock.sleep(500); a.dispatchKeyEvent(key(0,88)); a.dispatchKeyEvent(key(1,88)); String l=k.log(); assertTrue(l,l.contains("Mã 88 nhấn (màn)")&&l.contains("Mã 88 nhả")&&l.contains("chờ lần bấm thứ hai")&&l.contains("→ ‹ ‹: Dừng. Lúc bấm: YouTube đang phát"));
    tap(find("Cài đặt")); hit("Nhật ký nút vô lăng"); assertTrue(says("→ ‹ ‹: Dừng")); k.onSkipToNext(); idle(); assertTrue("trang tự cập nhật",says("Lệnh thẳng 87")); shot("keylog"); hit("Xoá nhật ký"); assertNotNull(find("Chưa nhận nút nào")); tap(closeBtn()); assertNotNull("đóng về Cài đặt",find("Nhật ký nút vô lăng"));
  }
  /** App khác che màn thì YouTube vẫn phát và vẫn nhận nút; tắt trong Cài đặt thì dừng như cũ. */
  @Test @Config(sdk=34,qualifiers=P) public void behind() throws Exception {
    start(); yt(); WebView w=of(WebView.class).get(0); ShadowWebView sw=Shadows.shadowOf(w); MediaKeys k=media(); k.state(2); c.pause(); assertTrue(k.playing()); assertTrue(k.key(key(0,87))); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('next')")); c.stop(); assertFalse(sw.wasOnPauseCalled()); c.restart().start().resume(); idle();
    tap(find("Cài đặt")); hit("YouTube phát tiếp khi mở app khác"); while(closeBtn()!=null) tap(closeBtn()); k.state(2); c.pause(); assertTrue(sw.wasOnPauseCalled()); assertFalse(k.playing()); c.resume();
  }
  /** Xe giữ nút OK: bấm nhanh hai lần › là phát, ‹ là dừng. */
  @Test @Config(sdk=34,qualifiers=P) public void twice() throws Exception {
    start(); yt(); ShadowWebView sw=Shadows.shadowOf(of(WebView.class).get(0)); MediaKeys k=media(); k.state(2); a.dispatchKeyEvent(key(0,87)); a.dispatchKeyEvent(key(1,87)); assertTrue("đang phát thì › qua bài liền",String.valueOf(sw.getLastEvaluatedJavascript()).endsWith("key('next')")); secs(2);
    k.state(2); a.dispatchKeyEvent(key(0,88)); a.dispatchKeyEvent(key(1,88)); SystemClock.sleep(700); a.dispatchKeyEvent(key(0,88)); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('pause')")); assertEquals("‹ ‹  Dừng",ShadowToast.getTextOfLatestToast()); k.state(1); assertTrue("dừng rồi vẫn nhận nút",k.resting()); a.dispatchKeyEvent(key(0,87)); a.dispatchKeyEvent(key(1,87)); SystemClock.sleep(700); a.dispatchKeyEvent(key(0,87)); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('play')")); k.state(0);
    tap(find("Cài đặt")); hit("Nút vô lăng"); assertNotNull(find("Đang bật: nhanh 2 lần › phát, ‹ dừng")); assertNotNull(find("Đang dừng thì là Phát")); shot("wheel-twice"); media().key(key(0,87)); SystemClock.sleep(1200); media().key(key(0,87)); idle(); assertTrue("đo nhịp",says("cách nhau 1")); assertEquals(1200,media().wait2()); shot("wheel-pace"); hit("Đang bật: nhanh 2 lần › phát, ‹ dừng"); assertNotNull(find("Bấm nhanh 2 lần: › phát, ‹ dừng")); hit("Bấm nhanh 2 lần: › phát, ‹ dừng"); while(closeBtn()!=null) tap(closeBtn());
    final List<String> did=new ArrayList<>(); MediaKeys m=new MediaKeys(a,x->{ did.add(x); return true; }); m.state(2); m.onSkipToNext(); m.onSkipToNext(); assertEquals("cùng một lần bấm tới hai đường","[next]",did.toString()); did.clear();
    m.onSkipToPrevious(); assertTrue(did.isEmpty()); SystemClock.sleep(200); m.onSkipToPrevious(); assertEquals("[pause]",did.toString()); secs(3); assertEquals(1,did.size()); did.clear();
    m.onSkipToNext(); SystemClock.sleep(300); m.onSkipToNext(); assertEquals("›› chỉ phát, không qua bài","[play]",did.toString()); m.state(2); SystemClock.sleep(3000); m.onSkipToNext(); assertEquals("[play, next]",did.toString()); did.clear();
    m.onSkipToPrevious(); SystemClock.sleep(1300); Shadows.shadowOf(Looper.getMainLooper()).idle(); SystemClock.sleep(100); Shadows.shadowOf(Looper.getMainLooper()).idle(); assertEquals("[prev]",did.toString()); m.onSkipToPrevious(); assertEquals("lần hai tới trễ vẫn dừng","[prev, pause]",did.toString()); m.state(1); SystemClock.sleep(3000); m.onSkipToNext(); assertEquals("[prev, pause, play]",did.toString()); m.state(2); did.clear();
    SystemClock.sleep(3000); m.onSkipToPrevious(); m.onSkipToNext(); assertEquals("bấm qua lại không phải bấm đôi","[prev, next]",did.toString()); m.release();
  }
  void size(String n) throws Exception { start(); shot(n+"-home"); tap(find("Cài đặt")); shot(n+"-set"); 
    List<View> o=new ArrayList<>(); all(root,o); for(View v:o) if(v.isClickable()&&v.getWidth()>0){ int[] l=new int[2]; v.getLocationInWindow(l); assertTrue(n+" ngoài màn "+v,l[0]>=0&&l[0]+v.getWidth()<=root.getWidth()); }
    System.out.println(n+" dpi "+a.getResources().getDisplayMetrics().densityDpi+" "+root.getWidth()+"x"+root.getHeight()); }
  @Test @Config(sdk=34,qualifiers="w1280dp-h838dp-land-mdpi") public void s1() throws Exception { size("s1280x838"); }
  @Test @Config(sdk=34,qualifiers="w1024dp-h768dp-land-mdpi") public void vf7() throws Exception { size("vf7"); tap(closeBtn()); yt(); tap(find("Cách xếp ô")); tap(find("Trái 1, phải 2")); shot("vf7-3"); }
  @Test @Config(sdk=34,qualifiers="w1920dp-h1080dp-land-mdpi") public void s2() throws Exception { size("s1920x1080"); }
  @Test @Config(sdk=34,qualifiers="w800dp-h480dp-land-mdpi") public void s3() throws Exception { size("s800x480"); }
  @Test @Config(sdk=34,qualifiers="w640dp-h360dp-land-xhdpi") public void s4() throws Exception { size("s640x360x2"); }
  @Test @Config(sdk=34,qualifiers="w1280dp-h720dp-land-mdpi") public void rescan() throws Exception {
    start(); yt(); WebView w=of(WebView.class).get(0); int dpi=a.getResources().getDisplayMetrics().densityDpi;
    tap(find("Cài đặt")); tap(find("Nhiều")); tap(closeBtn()); shot("margin"); assertSame(w,of(WebView.class).get(0));
    // box đổi màn khi đang chạy
    RuntimeEnvironment.setQualifiers("w800dp-h480dp-land-mdpi"); c.configurationChange(); idle();
    a=c.get(); root=a.getWindow().getDecorView(); idle(); shot("rescan");
    System.out.println("rescan "+dpi+" -> "+a.getResources().getDisplayMetrics().densityDpi+" "+root.getWidth()+"x"+root.getHeight());
    assertEquals(160,a.getResources().getDisplayMetrics().densityDpi); assertEquals(1,of(WebView.class).size());
    tap(find("Cài đặt")); tap(find("Lớn")); a=c.get(); root=a.getWindow().getDecorView(); idle(); System.out.println("lớn "+a.getResources().getDisplayMetrics().densityDpi);
  }

  static final String P="w1060dp-h782dp-land-198dpi";
  BubbleView bub(String id){ for(BubbleView b:of(BubbleView.class)) if(b.id.equals(id)) return b; return null; }
  int[] cen(View v){ int[] p=new int[2]; v.getLocationInWindow(p); return new int[]{p[0]+Math.round(v.getWidth()*v.getScaleX()/2),p[1]+Math.round(v.getHeight()*v.getScaleY()/2)}; }
  float ww(View v){ return v.getWidth()*v.getScaleX(); } float hh(View v){ return v.getHeight()*v.getScaleY(); }
  void whole(){ for(BubbleView b:of(BubbleView.class)) for(android.widget.TextView x:of(android.widget.TextView.class)){ View p=x; while(p!=null&&p!=b) p=p.getParent() instanceof View?(View)p.getParent():null; if(p==null||!x.isShown()||x.length()==0) continue; int lines=x.getText().toString().split("\n",-1).length; assertTrue("chữ bị cắt: "+x.getText(),x.getLayout()!=null&&x.getLayout().getLineCount()<=lines&&x.getPaint().measureText(x.getText().toString().split("\n")[0])<=x.getWidth()+1); } }
  void noOverlap(){ whole(); List<BubbleView> l=of(BubbleView.class); for(int i=0;i<l.size();i++) for(int j=0;j<i;j++){ int[] a=cen(l.get(i)),b=cen(l.get(j)); assertTrue(l.get(i).id+" đè "+l.get(j).id,Math.abs(a[0]-b[0])>=(ww(l.get(i))+ww(l.get(j)))/2-2||Math.abs(a[1]-b[1])>=(hh(l.get(i))+hh(l.get(j)))/2-2); } }
  int lim(){ return of(SpeedDial.class).get(0).limit; }
  /** Không khí: biểu tượng đứng yên, nửa dưới bung lên, nửa trên bung xuống. */
  @Test @Config(sdk=34,qualifiers=P) public void airSide() throws Exception {
    start(); data(); BubblePrefs p=new BubblePrefs(a); for(float[] at:new float[][]{{.05f,.1f},{.05f,.95f},{.95f,.1f},{.95f,.95f}}){ p.move("in","air",at[0],at[1]); of(BubbleLayer.class).get(0).bubbles.seat(false); idle(); View v=bub("air"); int[] m=cen(v); int h=v.getHeight(); tap(v); v=bub("air"); View leaf=null; for(android.widget.ImageView i:of(android.widget.ImageView.class)) if(i.getParent()!=null&&i.getParent().getParent()!=null&&i.getParent().getParent().getParent()==v) leaf=i; assertNotNull(leaf); assertEquals(m[0],cen(leaf)[0],2); assertEquals(m[1],cen(leaf)[1],2); int c0=cen(v)[1]; assertTrue(at[1]>.5?c0<m[1]-20:c0>m[1]+20); assertTrue(v.getHeight()>h+30); noOverlap(); shot("air-"+(at[0]>.5?"r":"l")+(at[1]>.5?"b":"t")); tap(leaf); assertEquals(m[1],cen(bub("air"))[1],2); }
  }
  @Test @Config(sdk=34,qualifiers=P) public void sizes() throws Exception {
    full(); // Số đo trong bài này tính theo cỡ 100%, mặc định từ 0.6.41 là 50%.
    start(); data(); Drive d=Drive.get(a); d.waze.state=WazeLink.LIVE; Bundle b=new Bundle(); b.putInt("speed_limit",50); b.putInt("speed",45); d.waze.read(b); d.onWaze(); idle(); assertEquals(50,lim()); int w=bub("speed").getWidth(),aw=bub("air").getWidth(); shot("sz-dash"); { Bundle o=new Bundle(); o.putInt("speed_limit",50); o.putInt("speed",61); d.waze.read(o); d.onWaze(); idle(); shot("sz-hot"); d.waze.read(b); d.onWaze(); }
    bubbles(null); hit("Cỡ bong bóng"); shot("sz-100"); List<android.widget.SeekBar> l=of(android.widget.SeekBar.class); assertEquals(2,l.size());
    for(int z:new int[]{140,50}){ for(android.widget.SeekBar k:l) k.setProgress((z-50)/5); idle(); assertNotNull(find(z+"%")); BubbleView real=null; for(BubbleView q:of(BubbleView.class)) if(q.id.equals("speed")&&q.getParent() instanceof BubbleLayer) real=q; assertEquals(w*z/100f,real.getWidth(),3); int k=0; for(BubbleView q:of(BubbleView.class)) if(!(q.getParent() instanceof BubbleLayer)){ k++; View o=(View)q.getParent(); assertTrue(q.id+" bị cắt",q.getTop()>=0&&q.getBottom()<=o.getHeight()&&q.getLeft()>=0&&q.getRight()<=o.getWidth()); if(q.id.equals("speed")) assertEquals(real.getWidth(),q.getWidth()); } assertEquals(4,k); shot("sz-"+z); }
    for(android.widget.SeekBar k:l) k.setProgress(18); while(closeBtn()!=null) tap(closeBtn()); d.waze.read(route(3,420)); d.onWaze(); idle(); noOverlap(); shot("sz-dash140"); c.pause().stop().destroy(); start(); assertEquals(w*1.4f,bub("speed").getWidth(),3); bubbles(null); hit("Cỡ bong bóng"); hit("Về cỡ gốc"); assertEquals(BubblePrefs.NORMAL,new BubblePrefs(a).size(BubblePrefs.SIZE_SPEED));
  }
  /** Nút vô lăng: OK dừng/phát, nút giọng nói mở tìm kiếm, nút lạ thì gán được. */
  @Test @Config(sdk=34,qualifiers=P) public void wheelKeys() throws Exception {
    start(); yt(); WebView w=of(WebView.class).get(0); ShadowWebView sw=Shadows.shadowOf(w); secs(3); a.dispatchKeyEvent(key(0,23)); assertFalse("chưa có video",String.valueOf(sw.getLastEvaluatedJavascript()).contains("key('toggle')"));
    secs(2); sw.getLastEvaluatedJavascriptCallback().onReceiveValue("1"); assertTrue(a.dispatchKeyEvent(key(0,23))); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('toggle')")); assertTrue(a.dispatchKeyEvent(key(1,23)));
    assertTrue(a.dispatchKeyEvent(key(0,231))); idle(); assertNotNull("không có bộ giọng nói thì mở ô gõ",of(android.widget.EditText.class).isEmpty()?null:"x"); a.onBackPressed(); idle();
    tap(find("Cài đặt")); hit("Nút vô lăng"); shot("wheel-0"); assertNotNull(find("Nút ‹, Bài trước")); assertNotNull(find("Nút OK, Dừng, phát")); assertNotNull(find("Nút +, Để xe dùng")); assertNotNull(find("Nút SRC, Không dùng")); assertNull(find("Về như ban đầu"));
    find("Thử: Bài trước").performClick(); assertTrue("bấm thử trên màn",sw.getLastEvaluatedJavascript().endsWith("key('prev')")); media().onSkipToNext(); idle(); assertTrue("lệnh chuyển bài cũng hiện",says("mã 87")); assertFalse("âm lượng để hệ thống dùng",media().key(key(0,24)));
    hit("Nút SRC, Không dùng"); assertNotNull(find("Bấm nút này trên vô lăng")); shot("wheel-1"); assertTrue(a.dispatchKeyEvent(key(0,131))); idle(); assertTrue(says("Đã nhận, mã 131")); secs(1); assertTrue(a.dispatchKeyEvent(key(0,133))); secs(2); assertTrue("đếm lại từ nút mới",says("Đã nhận, mã 133")); shot("wheel-2"); secs(2); assertNotNull(find("Đã lưu, mã 133")); for(android.widget.TextView u:of(android.widget.TextView.class)) if(u.getText().toString().equals("Bài sau")&&u.getContentDescription()==null){ u.performClick(); break; } idle(); shot("wheel-3"); assertNotNull(find("Nút SRC, Bài sau")); assertNotNull(find("Về như ban đầu"));
    hit("Nút điện thoại, Để xe dùng"); secs(11); assertTrue(says("Chưa thấy nút gửi tới")); shot("wheel-4"); assertTrue(a.dispatchKeyEvent(key(0,134))); secs(4); hit("Mở bàn phím"); hit("Nút +, Để xe dùng"); assertTrue(a.dispatchKeyEvent(key(0,135))); secs(4); hit("Sang ô kế");
    tap(closeBtn()); assertNotNull("đóng thì về Cài đặt",find("Tính năng")); tap(closeBtn()); assertNull(find("Tính năng"));
    media().twice(false); assertTrue(a.dispatchKeyEvent(key(0,133))); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('next')")); media().onSkipToPrevious(); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('prev')")); assertEquals("có thông báo trình phát",1,Shadows.shadowOf((android.app.NotificationManager)a.getSystemService("notification")).size()); assertFalse("nút lạ chưa gán thì để nguyên",a.dispatchKeyEvent(key(0,132)));
    assertTrue(a.dispatchKeyEvent(key(0,134))); idle(); assertEquals(1,of(SearchBoard.class).size()); a.onBackPressed(); idle(); assertTrue(of(SearchBoard.class).isEmpty()); { String was=String.valueOf(of(PaneMap.class).get(0).getContentDescription()); assertTrue(a.dispatchKeyEvent(key(0,135))); idle(); assertNotEquals(was,String.valueOf(of(PaneMap.class).get(0).getContentDescription())); }
    // mã đang của nút này thì chuyển hẳn sang nút kia, và về như ban đầu
    { MediaKeys k=media(); k.bind("ok",133); assertEquals("ok",k.button(133)); assertEquals(0,k.code("src")); assertNull("mã cũ của OK thôi tác dụng",k.action(23)); k.forget(); assertEquals("toggle",k.action(23)); assertNull(k.action(133)); assertEquals("voice",k.action(231)); android.view.KeyEvent odd=new android.view.KeyEvent(0,0,0,0,0,0,0,412); assertEquals(10412,MediaKeys.id(odd)); }
    c.pause().stop().destroy(); start(); c.newIntent(new android.content.Intent(android.content.Intent.ACTION_VOICE_COMMAND)); idle(); assertFalse(of(android.widget.EditText.class).isEmpty());
  }
  MediaKeys media() throws Exception { java.lang.reflect.Field f=MainActivity.class.getDeclaredField("mediaKeys"); f.setAccessible(true); return (MediaKeys)f.get(a); }
  /** Google Maps web: mở được từ ô trống, nằm cùng YouTube, nhớ lại sau khi mở lại, chỉ đi trong trang Google. */
  @Test @Config(sdk=34,qualifiers=P) public void mapsWeb() throws Exception {
    start(); shot("maps-empty"); tap(find("Google Maps")); idle(); assertEquals(1,of(MapsView.class).size()); WebView w=of(WebView.class).get(0); assertEquals(MapsView.HOME,Shadows.shadowOf(w).getLastLoadedUrl()); shot("maps-pane");
    assertTrue(MapsView.allowed("https://www.google.com/maps/dir/Phú Mỹ Hưng/@10.7,106.7,15z?x=1|2")); assertTrue(MapsView.map("https://www.google.com/maps/place/Chợ Bến Thành")); for(String x:new String[]{"intent://maps.google.com/","http://www.google.com/maps","https://google.com.evil.vn/maps","https://evilgoogle.com/maps",null}) assertFalse(""+x,MapsView.allowed(x)); assertFalse(MapsView.map("https://accounts.google.com/x"));
    tap(find("YouTube")); idle(); assertEquals(2,of(WebView.class).size()); assertEquals(1,of(MapsView.class).size()); shot("maps-yt");
    c.pause().stop().destroy(); start(); idle(); assertEquals(1,of(MapsView.class).size()); assertEquals(2,of(WebView.class).size());
  }
  void secs(int n){ for(int i=0;i<n;i++) Shadows.shadowOf(Looper.getMainLooper()).idleFor(1,java.util.concurrent.TimeUnit.SECONDS); }
  /** Waze Mod nối được nhưng im: mở nó lên, có số liệu thì tự quay về, chỉ một lần. */
  @Test @Config(sdk=34,qualifiers=P) public void wakeWaze() throws Exception {
    WazeWake.reset(); install("com.waze","Waze"); ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication()); ShadowPackageManager pm=Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager()); android.content.ComponentName n=new android.content.ComponentName("com.waze","com.waze.Api"); pm.addServiceIfNotPresent(n); pm.addIntentFilterForService(n,new android.content.IntentFilter("com.wazemod.api.action.BIND"));
    final IBinder[] cb={null}; Binder fake=new Binder(){ protected boolean onTransact(int code,Parcel in,Parcel out,int fl){ in.enforceInterface("com.wazemod.api.IWazeModData"); out.writeNoException(); if(code==3) out.writeInt(0); if(code==4) cb[0]=in.readStrongBinder(); return true; } }; sa.setComponentNameAndServiceForBindService(n,fake);
    start(); c.windowFocusChanged(true); System.out.println("focus "+a.hasWindowFocus()+" need "+WazeWake.needed(a)); secs(7); assertNull("chưa có quyền thì không mở",sa.getNextStartedActivity()); shot("wake-ask"); assertNotNull("hỏi quyền",find("Mở Waze luôn, tôi tự quay lại")); hit("Đóng"); secs(12); assertNull("chỉ hỏi một lần",find("Mở Waze luôn, tôi tự quay lại")); { Bundle z=new Bundle(); z.putInt("speed",0); Drive.get(a).waze.heard++; Drive.get(a).waze.read(z); assertTrue("tốc độ 0 không biển vẫn phải mở",WazeWake.needed(a)); z.putInt("speed_limit",60); Drive.get(a).waze.read(z); assertFalse(WazeWake.needed(a)); Drive.get(a).waze.read(null); }
    ShadowSettings.setCanDrawOverlays(true); c.pause().stop().restart().start().resume(); c.windowFocusChanged(true); secs(7); android.content.Intent i=sa.getNextStartedActivity(); assertNotNull("mở Waze",i); assertEquals("com.waze",i.getComponent()!=null?i.getComponent().getPackageName():i.getPackage()); assertTrue(WazeWake.active());
    c.pause().stop(); secs(5); assertNull("chưa có số liệu thì chờ",sa.getNextStartedActivity()); assertEquals("vẫn giữ đường nối",WazeLink.LIVE,Drive.get(a).waze.state);
    Parcel p=Parcel.obtain(); p.writeInterfaceToken("com.wazemod.api.IWazeModListener"); Bundle b=new Bundle(); b.putInt("speed",0); b.putInt("speed_limit",60); p.writeInt(1); b.writeToParcel(p,0); cb[0].transact(2,p,null,1); secs(1); i=sa.getNextStartedActivity(); assertNotNull("quay về",i); assertEquals(MainActivity.class.getName(),i.getComponent().getClassName());
    c.restart().start().resume(); secs(12); assertFalse(WazeWake.active()); assertNull("không mở lần hai",sa.getNextStartedActivity());
    // Waze không trả lời: vẫn quay về sau 15 giây
    WazeWake.reset(); Drive.get(a).retryWaze(); c.pause().stop().restart().start().resume(); secs(7); assertNotNull(sa.getNextStartedActivity()); c.pause().stop(); secs(11); assertNull(sa.getNextStartedActivity()); secs(5); i=sa.getNextStartedActivity(); assertNotNull(i); assertEquals(MainActivity.class.getName(),i.getComponent().getClassName()); WazeWake.reset();
    new BubblePrefs(a).set("wake",false); c.restart().start().resume(); secs(8); assertNull("tắt thì thôi",sa.getNextStartedActivity());
  }
  long down; void press(View v){ int[] m=cen(v); down=SystemClock.uptimeMillis(); touch(down,0,m[0],m[1]); }
  void moveTo(int[] from,int x,int y){ for(int i=1;i<=6;i++){ SystemClock.sleep(16); touch(down,2,from[0]+(x-from[0])*i/6f,from[1]+(y-from[1])*i/6f);} }
  View layer(){ return of(BubbleLayer.class).get(0); }
  void fix(float kmh){ android.location.Location l=new android.location.Location("gps"); l.setLatitude(10.77); l.setLongitude(106.7); l.setSpeed(kmh/3.6f); l.setTime(System.currentTimeMillis()); l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos()); Drive.get(a).onLocationChanged(l); }
  void data() throws Exception { Drive d=Drive.get(a); d.air=Drive.weather("{\"current\":{\"temperature_2m\":31.2,\"relative_humidity_2m\":62,\"weather_code\":2,\"wind_speed_10m\":9.4}}"); Drive.quality(d.air,"{\"current\":{\"us_aqi\":128,\"pm2_5\":46.1}}"); fix(48); }
  @Before public void clean() throws Exception { java.lang.reflect.Field f=Drive.class.getDeclaredField("one"); f.setAccessible(true); f.set(null,null); f=PaneHost.class.getDeclaredField("one"); f.setAccessible(true); f.set(null,null); }
  @Test @Config(sdk=34,qualifiers=P) public void bubbles() throws Exception {
    full(); // Số đo trong bài này tính theo cỡ 100%, mặc định từ 0.6.41 là 50%.
    install("com.waze","Waze"); start(); assertNull(bub("sign")); assertTrue(find("--")!=null); shot("b0-wait"); data(); shot("b1");
    assertNotNull(find("48")); { BubbleView q=bub("air"); assertEquals(q.getWidth(),q.getHeight()); assertTrue(q.getWidth()<=57*q.getResources().getDisplayMetrics().density); assertTrue(String.valueOf(q.getContentDescription()).contains("AQI 128")); tap(q); assertNotNull(find("31°")); assertNotNull(find("AQI 128")); assertTrue(q.getWidth()>q.getHeight()); noOverlap(); shot("b1-air"); tap(q); assertEquals(q.getWidth(),q.getHeight()); } noOverlap(); assertNull(bub("home"));
    Drive d=Drive.get(a); android.os.Bundle b=new android.os.Bundle(),x=new android.os.Bundle(),y=new android.os.Bundle(); b.putInt("speed_limit",50); x.putInt("type",59); x.putInt("distance_m",120); y.putInt("type",9); y.putInt("distance_m",400); b.putParcelableArray("alerts",new android.os.Parcelable[]{y,x}); d.waze.read(b); fix(48); idle(); assertNotNull(find("Cua nguy hiểm")); assertNotNull(find("Còn 120 m")); noOverlap(); shot("b2");
    // kéo vào lưới
    BubbleView s=bub("sign"); int[] m=cen(s); PaneView p0=at(0); int[] l=new int[2]; p0.getLocationInWindow(l);
    press(s); assertTrue(of(Bubbles.Slots.class).isEmpty()); moveTo(m,l[0]+p0.getWidth()*3/4,l[1]+p0.getHeight()*7/10); assertEquals(1,of(Bubbles.Slots.class).size()); Bubbles.Slots sl=of(Bubbles.Slots.class).get(0); assertEquals(s.getWidth()+8*s.getResources().getDisplayMetrics().density,sl.hug.width(),3); assertFalse(sl.swap); float hx=sl.hug.centerX(),hy=sl.hug.centerY(); { Bitmap q=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888); root.draw(new Canvas(q)); try(java.io.FileOutputStream f=new java.io.FileOutputStream("shots/b3-grid.png")){ q.compress(Bitmap.CompressFormat.PNG,100,f);} }
    touch(down,1,l[0]+p0.getWidth()*3/4,l[1]+p0.getHeight()*7/10); idle(); assertTrue(of(Bubbles.Slots.class).isEmpty()); int[] n=cen(s); { int[] o=new int[2]; layer().getLocationInWindow(o); assertEquals("đúng viền",hx+o[0],n[0],2); assertEquals(hy+o[1],n[1],2); } assertFalse(s.big); shot("b4-dropped");
    // đổi chỗ
    BubbleView v=bub("speed"); int[] vm=cen(v); press(v); moveTo(vm,n[0],n[1]); assertTrue(of(Bubbles.Slots.class).get(0).swap); touch(down,1,n[0],n[1]); idle(); assertEquals("giữ mép phải",n[0]+s.getWidth()/2,cen(v)[0]+v.getWidth()/2,20); assertEquals(n[1],cen(v)[1],100); assertEquals("giữ mép dưới",vm[1]+v.getHeight()/2,cen(s)[1]+s.getHeight()/2,20); noOverlap(); shot("b5-swap");
    // chạm mở rộng, khởi động lại vẫn nhớ chỗ
    tap(bub("air")); assertTrue(bub("air").big); noOverlap(); shot("b6-big"); tap(bub("air"));
    n=cen(v); c.pause().stop().destroy(); start(); data(); idle(); assertEquals(n[0],cen(bub("speed"))[0],6); assertEquals("chưa có giới hạn thì thấp hơn",n[1],cen(bub("speed"))[1],60); 
    // bảng quản lý
    tap(find("Cài đặt")); shot("b7-set"); hit("Bong bóng"); shot("b8-manage"); hit("Tốc độ xe"); assertNull(bub("speed")); hit("Hiện bong bóng khi chia ô"); assertTrue(of(BubbleView.class).isEmpty()); hit("Hiện bong bóng khi chia ô"); assertNotNull(bub("air"));
    d=Drive.get(a); assertEquals(R.string.waze_missing,R.string.waze_missing);
  }
  static android.view.KeyEvent key(int act,int code){ return new android.view.KeyEvent(act,code); }
  /** Nút vô lăng: phím tới cửa sổ hoặc tới MediaSession đều vào trang YouTube. */
  @Test @Config(sdk=34,qualifiers=P) public void wheel() throws Exception {
    start(); media().twice(false); yt(); WebView w=of(WebView.class).get(0); ShadowWebView sw=Shadows.shadowOf(w); Shadows.shadowOf(Looper.getMainLooper()).idleFor(3,java.util.concurrent.TimeUnit.SECONDS); assertEquals("window.__evl?__evl.state():-1",sw.getLastEvaluatedJavascript());
    a.dispatchKeyEvent(key(0,87)); assertFalse("chưa phát thì không giành phím",sw.getLastEvaluatedJavascript().contains("key('next')"));
    sw.getLastEvaluatedJavascriptCallback().onReceiveValue("2"); assertTrue(a.dispatchKeyEvent(key(0,87))); assertTrue(sw.getLastEvaluatedJavascript().endsWith("__evl.key('next')")); assertTrue(sw.getLastEvaluatedJavascript().contains("nexttrack")); assertTrue(a.dispatchKeyEvent(key(1,87)));
    java.lang.reflect.Field f=MainActivity.class.getDeclaredField("mediaKeys"); f.setAccessible(true); MediaKeys k=(MediaKeys)f.get(a); assertTrue(k.onMediaButtonEvent(new android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).putExtra(android.content.Intent.EXTRA_KEY_EVENT,key(0,88)))); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('prev')")); k.onPause(); assertTrue(sw.getLastEvaluatedJavascript().endsWith("key('pause')"));
    java.lang.reflect.Field g=MediaKeys.class.getDeclaredField("session"); g.setAccessible(true); assertTrue(((android.media.session.MediaSession)g.get(k)).isActive()); c.pause(); assertTrue("nhạc phía sau vẫn nhận nút",((android.media.session.MediaSession)g.get(k)).isActive()); c.resume(); c.pause().stop().destroy(); start();
  }
  @Test @Config(sdk=34,qualifiers=P) public void wazeOld() throws Exception {
    install("com.waze.x","Waze β"); start(); assertEquals(WazeLink.MISSING,Drive.get(a).waze.state); tap(bub("speed")); boolean q=false; for(android.widget.TextView x:of(android.widget.TextView.class)) q|=x.getText().toString().contains("Waze β"); assertTrue(q); noOverlap(); shot("wz-old");
  }
  @Test @Config(sdk=34,qualifiers=P) public void grips() throws Exception {
    start(); String[] g={"Vạch đôi","Tia sáng","Tỉ lệ","Dây đàn"};
    for(int i=0;i<4;i++){ tap(find("Cài đặt")); tap(find(g[i])); tap(closeBtn()); shot("grip"+i); View h=find("Đường chia, kéo để đổi độ rộng"); int[] m=cen(h); press(h); moveTo(m,m[0]-90,m[1]+60); for(int k=0;k<4;k++) Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); Bitmap q=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888); Canvas cv=new Canvas(q); for(int k=0;k<8;k++) root.draw(cv); try(java.io.FileOutputStream f=new java.io.FileOutputStream("shots/drag"+i+".png")){ q.compress(Bitmap.CompressFormat.PNG,100,f);} touch(down,1,m[0]-90,m[1]+60); idle(); assertEquals(m[0]-90,cen(find("Đường chia, kéo để đổi độ rộng"))[0],8); }
  }
  @Test @Config(sdk=34,qualifiers=P) public void over() throws Exception {
    install("com.waze","Waze"); install("com.google.maps","Bản đồ"); start(); ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication());
    pickOpen(in(at(0),"Chọn ứng dụng")); full("Bản đồ"); assertNull(sa.getNextStartedService()); c.pause().stop(); assertTrue(String.valueOf(ShadowToast.getTextOfLatestToast()).contains("cấp quyền"));
    ShadowSettings.setCanDrawOverlays(true); c.restart().start().resume(); idle(); tap(in(at(0),"Mở")); android.content.Intent i=sa.getNextStartedService(); assertEquals(BubbleService.class.getName(),i.getComponent().getClassName());
    org.robolectric.android.controller.ServiceController<BubbleService> k=Robolectric.buildService(BubbleService.class,i).create().startCommand(0,1); c.pause().stop(); idle(); data(); idle();
    ShadowWindowManagerImpl w=Shadow.extract(k.get().getSystemService("window")); List<View> v=new ArrayList<>(w.getViews()); v.removeIf(x->!(x instanceof BubbleView)); assertEquals(3,v.size());
    for(View x:v){ WindowManager.LayoutParams lp=(WindowManager.LayoutParams)x.getLayoutParams(); System.out.println(((BubbleView)x).id+" "+lp.x+","+lp.y+" "+x.getMeasuredWidth()+"x"+x.getMeasuredHeight()); assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,lp.type); assertTrue(lp.x>=0&&lp.y>=0); }
    // kéo cửa sổ nổi
    System.out.println("vùng "+k.get().width()+"x"+k.get().height()); View sp=null,home=null; for(View x:v){ if(((BubbleView)x).id.equals("speed")) sp=x; if(((BubbleView)x).id.equals("home")) home=x; } WindowManager.LayoutParams lp=(WindowManager.LayoutParams)sp.getLayoutParams(); int ox=lp.x,oy=lp.y; long d=SystemClock.uptimeMillis();
    sp.dispatchTouchEvent(MotionEvent.obtain(d,d,0,ox+50,oy+50,0)); sp.dispatchTouchEvent(MotionEvent.obtain(d,d+20,2,ox+450,oy-250,0)); boolean grid=false; for(View x:w.getViews()) grid|=x instanceof Bubbles.Slots; assertTrue(grid); sp.dispatchTouchEvent(MotionEvent.obtain(d,d+40,1,ox+450,oy-250,0)); idle(); for(View x:w.getViews()) assertFalse(x instanceof Bubbles.Slots); assertTrue(lp.x>ox+200&&lp.y<oy-150);
    // Waze thì tự ẩn tốc độ
    k.withIntent(new android.content.Intent().putExtra("app","com.waze/.Main")).startCommand(0,2); idle(); int n=0; for(View x:w.getViews()) if(x instanceof BubbleView) n++; assertEquals(2,n);
    home.dispatchTouchEvent(MotionEvent.obtain(d,d,0,5,5,0)); home.dispatchTouchEvent(MotionEvent.obtain(d,d+20,1,5,5,0)); idle(); assertEquals(MainActivity.class.getName(),sa.getNextStartedActivity().getComponent().getClassName());
    k.destroy(); for(View x:w.getViews()) assertFalse(x instanceof BubbleView);
  }
  @Test @Config(sdk=34,qualifiers=P) public void waze() throws Exception {
    ShadowApplication sa=Shadows.shadowOf(RuntimeEnvironment.getApplication()); ShadowPackageManager pm=Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager()); android.content.ComponentName n=new android.content.ComponentName("com.waze","com.waze.Api"); pm.addServiceIfNotPresent(n); android.content.IntentFilter f=new android.content.IntentFilter("com.wazemod.api.action.BIND"); pm.addIntentFilterForService(n,f);
    final IBinder[] cb={null}; final boolean[] deny={true}; Binder fake=new Binder(){ protected boolean onTransact(int code,Parcel in,Parcel out,int fl) throws RemoteException { in.enforceInterface("com.wazemod.api.IWazeModData"); if(deny[0]){ out.writeException(new SecurityException("x")); return true; } if(code==3){ Bundle b=new Bundle(); b.putInt("speed_limit",60); out.writeNoException(); out.writeInt(1); b.writeToParcel(out,0); return true; } if(code==4){ cb[0]=in.readStrongBinder(); out.writeNoException(); return true; } if(code==5){ cb[0]=null; out.writeNoException(); return true; } return false; } };
    sa.setComponentNameAndServiceForBindService(n,fake); start(); assertEquals(WazeLink.NEED_ACCESS,Drive.get(a).waze.state); assertNull(bub("sign")); shot("wz-warn");
    tap(bub("speed")); assertNotNull(find("Xin phép Waze Mod")); noOverlap(); shot("wz-ask"); hit("Xin phép Waze Mod"); assertEquals("com.wazemod.api.action.REQUEST_ACCESS",Shadows.shadowOf(a).getNextStartedActivity().getAction()); tap(bub("speed"));
    deny[0]=false; for(int i=0;i<13;i++){ SystemClock.sleep(1000); idle(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(1,java.util.concurrent.TimeUnit.SECONDS); } assertEquals("tự nối lại",WazeLink.LIVE,Drive.get(a).waze.state); { Drive.get(a).waze.read(new Bundle()); Drive.get(a).onWaze(); idle(); assertNull(bub("sign")); tap(bub("speed")); boolean q=false; for(android.widget.TextView x:of(android.widget.TextView.class)) q|=x.getText().toString().contains("Waze chưa báo giới hạn"); assertTrue(q); noOverlap(); shot("wz-nolimit"); tap(bub("speed")); shot("wz-dash"); }
    fix(40); { Bundle z=new Bundle(); z.putInt("speed",44); Drive.get(a).waze.read(z); Drive.get(a).onWaze(); idle(); assertNotNull("ưu tiên Waze",find("44")); SystemClock.sleep(5000); fix(41); idle(); assertNotNull("Waze cũ thì theo GPS",find("41")); } deny[0]=true;
    deny[0]=false; Drive.get(a).retryWaze(); idle(); assertEquals(WazeLink.LIVE,Drive.get(a).waze.state); assertEquals(60,lim()); assertNotNull(cb[0]);
    Parcel p=Parcel.obtain(); p.writeInterfaceToken("com.wazemod.api.IWazeModListener"); Bundle b=new Bundle(); b.putInt("speed_limit",80); p.writeInt(1); b.writeToParcel(p,0); cb[0].transact(2,p,null,1); idle(); assertEquals(80,lim());
    p=Parcel.obtain(); p.writeInterfaceToken("com.wazemod.api.IWazeModListener"); cb[0].transact(3,p,null,1); idle(); assertNull(bub("sign")); assertEquals(WazeLink.NEED_ACCESS,Drive.get(a).waze.state);
  }
  @Test @Config(sdk=34,qualifiers=P) public void noPermission() throws Exception { grant=false; start(); shot("noperm"); assertTrue(new BubblePrefs(a).asked("place")); assertNotNull(find("--")); assertNotNull(find("Chưa có quyền vị trí")); }
  @Test @Config(sdk=34,qualifiers=P) public void leave() throws Exception { start(); tap(find("Thoát ra màn hình của box")); android.content.Intent i=Shadows.shadowOf(a).getNextStartedActivity(); assertTrue(i.getCategories().contains("android.intent.category.HOME")); assertTrue(a.isFinishing()); }

  static Bundle lane(int d,int r){ Bundle b=new Bundle(); b.putInt("directions",d); b.putInt("recommended",r); return b; }
  static Bundle route(int turn,int m){ Bundle b=new Bundle(); b.putInt("speed",47); b.putInt("speed_limit",60); b.putBoolean("navigating",true); b.putInt("turn",turn); b.putInt("then_turn",10); b.putInt("turn_distance_m",m); b.putString("next_street","Nguyễn Hữu Thọ"); b.putString("eta_clock","20:49"); b.putInt("eta_minutes",18); b.putInt("remaining_m",9640); b.putParcelableArray("lanes",new Parcelable[]{lane(4,0),lane(1,0),lane(1|32,32),lane(32,32)}); return b; }
  void save(String n) throws Exception { Bitmap q=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888); root.draw(new Canvas(q)); try(java.io.FileOutputStream f=new java.io.FileOutputStream("shots/"+n+".png")){ q.compress(Bitmap.CompressFormat.PNG,100,f);} }
  @Test @Config(sdk=34,qualifiers=P) public void guide() throws Exception {
    start(); Drive d=Drive.get(a); d.air=Drive.weather("{\"current\":{\"temperature_2m\":31.2,\"relative_humidity_2m\":62,\"weather_code\":2,\"wind_speed_10m\":9.4}}"); Drive.quality(d.air,"{\"current\":{\"us_aqi\":128,\"pm2_5\":46.1}}");
    assertNull(bub("nav")); d.waze.state=WazeLink.LIVE; d.waze.read(route(3,420)); d.onWaze(); idle();
    assertNotNull(find("420 m")); assertNotNull(find("Rẽ phải")); assertNotNull(find("Nguyễn Hữu Thọ")); assertNotNull(find("20:49")); assertNotNull(find("18 phút, 9,6 km")); assertNotNull("tốc độ từ Waze",find("47")); noOverlap(); shot("w1");
    for(BubbleView b:of(BubbleView.class)) for(View v:new View[]{in(at(0),"Chọn ứng dụng"),in(at(0),"YouTube"),in(at(1),"Chọn ứng dụng"),in(at(1),"YouTube")}){ int[] x=cen(b),y=cen(v); assertTrue(b.id+" che nút",Math.abs(x[0]-y[0])>=(b.getWidth()+v.getWidth())/2-2||Math.abs(x[1]-y[1])>=(b.getHeight()+v.getHeight())/2-2); }
    tap(bub("nav")); { boolean then=false; for(android.widget.TextView x:of(android.widget.TextView.class)) then|=x.getText().toString().startsWith("Sau đó: vào vòng xoay"); assertTrue(then); }
    Bundle b=route(10,90); b.putInt("roundabout_exit",2); b.putBoolean("avg_zone",true); b.putInt("avg_remaining_m",620); b.putInt("avg_recommended_speed",46); Bundle j=new Bundle(); j.putInt("type",6); j.putInt("distance_m",350); j.putInt("jam_delay_min",4); b.putParcelableArray("alerts",new Parcelable[]{j}); d.waze.read(b); fix(54); idle();
    assertNotNull(find("Vào vòng xoay, lối ra 2")); assertNotNull(find("Nên chạy 46 km/h")); assertNotNull(find("Còn 620 m")); assertNotNull(find("Kẹt xe")); assertNotNull(find("Còn 350 m, trễ 4 phút")); noOverlap(); shot("w2");
    tap(find("Cài đặt")); hit("Bong bóng"); hit("Mục WZ"); shot("w3"); hit("Giờ đến"); assertNull(bub("eta")); hit("Chỉ đường và làn nên đi"); assertNull(bub("nav"));
    new BubblePrefs(a).set("nav",true); d.waze.read(new Bundle()); d.onWaze(); idle(); assertNull(bub("nav")); assertNull(bub("sign"));
  }
  @Test @Config(sdk=34,qualifiers=P) public void icons() throws Exception {
    start(); Bitmap q=Bitmap.createBitmap(1300,1150,Bitmap.Config.ARGB_8888); Canvas c=new Canvas(q); c.drawColor(0xFF222222); Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(-1); p.setTextSize(13);
    int e=View.MeasureSpec.makeMeasureSpec(56,View.MeasureSpec.EXACTLY);
    for(int i=2;i<=81;i++){ SignIcon s=new SignIcon(a); s.show(i,60); s.measure(e,e); s.layout(0,0,56,56); int x=(i-2)%12*108+6,y=(i-2)/12*100+6; c.save(); c.translate(x,y); s.draw(c); c.restore(); String n=SignIcon.name(a,i); assertFalse(n.isEmpty()); c.drawText(n.length()>15?n.substring(0,15):n,x,y+74,p); }
    assertEquals("Chú ý phía trước",SignIcon.name(a,999)); assertEquals("Người đi bộ sang đường",SignIcon.name(a,81));
    for(int i=0;i<=20;i++){ TurnIcon s=new TurnIcon(a); s.turn(i,i==10?2:0); s.measure(e,e); s.layout(0,0,56,56); c.save(); c.translate(i%12*108+6,750+i/12*90); s.draw(c); c.drawText(""+i,60,30,p); c.restore(); }
    TurnIcon l=new TurnIcon(a); int[][] w=new int[8][]; for(int i=0;i<8;i++) w[i]=new int[]{1<<i|1,i%2==0?1<<i:0}; l.lanes(w); l.measure(0,0); l.layout(0,0,l.getMeasuredWidth(),l.getMeasuredHeight()); c.save(); c.translate(6,950); c.scale(2,2); l.draw(c); c.restore();
    try(java.io.FileOutputStream f=new java.io.FileOutputStream("shots/icons.png")){ q.compress(Bitmap.CompressFormat.PNG,100,f);}
  }
}
