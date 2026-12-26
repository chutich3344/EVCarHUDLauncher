package com.evcar.launcher;
import static org.junit.Assert.*;
import android.content.Context; import android.graphics.*; import android.os.*; import android.view.View; import android.widget.TextView;
import com.kevin.evcarhud.*; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
// Mã thật của LANE (điện thoại) nối với mã thật của EVLauncher (box) qua mạng máy này.
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w1060dp-h782dp-land-198dpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LaneTest {
  UiTest u=new UiTest(); BoxLink phone; float dist=18; int level=0; String say="Ô tô"; boolean feed=true; Bitmap cam;
  @Before public void up() throws Exception { u.clean(); int port; try(java.net.ServerSocket s=new java.net.ServerSocket(0)){port=s.getLocalPort();} LaneLink.port=port;
    phone=new BoxLink(RuntimeEnvironment.getApplication().getSharedPreferences("phone",0),port,to->new ArrayList<>(),b->kotlin.Unit.INSTANCE); phone.start(); cam=BitmapFactory.decodeFile("/home/claude/kt/hud.png"); assertNotNull(cam); }
  @After public void down(){ phone.stop(); Drive.get(RuntimeEnvironment.getApplication()).lane.stop(); }
  interface Ok{ boolean is(); }
  void until(String what,Ok ok) throws Exception { for(int i=0;i<250;i++){ if(feed) phone.push(new BoxLink.State(dist,say,level,true,0,SystemClock.elapsedRealtime()),cam,null); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(40)); Thread.sleep(20); if(ok.is()) return; } u.shot("lane-fail"); fail("chờ mãi không thấy: "+what); }
  void code(String c){ for(char k:c.toCharArray()) u.tap(u.find(""+k)); }
  boolean sees(String s){ return u.find(s)!=null; }
  @Test public void all() throws Exception {
    u.start(); u.pickOpen(u.find("Chọn ứng dụng")); u.shot("lane-pick"); u.choose("LANE"); assertNull(Shadows.shadowOf(u.a).getNextStartedActivity()); u.shot("lane-new");
    String wrong=phone.getCode().startsWith("0")?"111111":"000000";
    assertTrue("vào ô LANE là nhập được ngay",sees("Nhập mã ghép LANE")&&sees("5")); u.noOverlap(); code("12"); u.tap(u.find("Xoá một số")); assertTrue(u.of(LanePad.class).size()==1); u.tap(u.find("Xoá một số")); u.shot("lane-code"); code(wrong); until("sai mã",()->sees("LANE không nhận mã này. Xem lại mã 6 số trong LANE, mục Cài đặt, Gửi sang box.")); u.shot("lane-wrong"); assertFalse(phone.getConnected()); assertTrue(sees("Xoá một số"));
    code(phone.getCode()); final LaneView v=u.of(LaneView.class).get(0); final LaneView.Shot shot=(LaneView.Shot)v.getChildAt(0);
    until("hình",()->shot.has()); assertTrue(phone.getWatching()); u.shot("lane-live"); assertNull("mở ô thì bong bóng ẩn",u.bub("lane")); assertFalse("yên ổn thì hình để trống",sees("Ô tô"));
    level=1; say="Giữ khoảng cách"; dist=12; until("chú ý",()->sees("Giữ khoảng cách")); u.shot("lane-care");
    level=2; say="Phanh! Xe phía trước"; until("nguy hiểm",()->sees("Phanh! Xe phía trước")); u.shot("lane-danger");
    // LANE dừng: bỏ hình và số cũ
    feed=false; phone.setIdleNote(()->"Camera trên LANE đang tắt"); until("dừng",()->sees("Camera trên LANE đang tắt")); assertFalse(shot.has()); u.shot("lane-paused");
    feed=true; until("hình lại",()->shot.has());
    // đóng ô: bong bóng hiện, điện thoại thôi gửi ảnh
    u.tap(u.find("Đóng ô đang chọn")); until("bong bóng",()->u.bub("lane")!=null&&sees("12 m")); Thread.sleep(100); u.noOverlap(); u.shot("lane-bubble"); until("thôi xin ảnh",()->!phone.getWatching());
    // mất kết nối: bong bóng biến mất, có lại thì tự nối
    phone.stop(); until("mất",()->u.bub("lane")==null); phone.start(); until("nối lại",()->u.bub("lane")!=null);
    // khởi động lại vẫn nhớ ô và mã
    u.pickOpen(u.find("Chọn ứng dụng")); u.choose("LANE"); u.c.pause().stop().destroy(); u.start(); until("nhớ",()->!u.of(LaneView.class).isEmpty()&&((LaneView.Shot)u.of(LaneView.class).get(0).getChildAt(0)).has());
    u.tap(u.find("Cách xếp ô")); u.tap(u.find("Một ô")); until("rộng",()->true); u.shot("lane-wide");
    // ô khác mở YouTube đè lên
    u.tap(u.find("Quản lý bong bóng")!=null?u.find("Quản lý bong bóng"):u.find("Cài đặt")); 
    u.tap(u.closeBtn()); u.tap(u.find("Đóng ô đang chọn")); assertTrue(u.of(LaneView.class).isEmpty()); assertTrue(sees("YouTube"));
  }
  // Chưa thấy điện thoại vẫn nhập được mã; đổi mã rồi đổi ý; ô thấp, ô hẹp vẫn đủ phím
  @Test public void early() throws Exception {
    phone.stop(); feed=false; u.start(); u.pickOpen(u.find("Chọn ứng dụng")); u.choose("LANE"); code(phone.getCode()); u.idle(); assertFalse(sees("Xoá một số")); assertEquals(phone.getCode(),LaneLink.code(u.a)); assertTrue(sees("Đổi mã ghép LANE")); u.shot("lane-search");
    u.tap(u.find("Đổi mã ghép LANE")); assertTrue(sees("Xoá một số")); u.shot("lane-change"); u.tap(u.find("Giữ mã cũ")); assertFalse(sees("Xoá một số")); assertEquals(phone.getCode(),LaneLink.code(u.a));
    phone.start(); feed=true; until("tự nối khi LANE mở",()->((LaneView.Shot)u.of(LaneView.class).get(0).getChildAt(0)).has());
    phone.stop(); feed=false; until("mất",()->!Drive.get(u.a).lane.live()); u.idle(); u.tap(u.find("Đổi mã ghép LANE"));
    for(String m:new String[]{"Trái 1, phải 2","Ba ô đều"}){ u.tap(u.find("Cách xếp ô")); u.tap(u.find(m)); u.idle(); for(int p=0;p<3;p++){ u.tap(u.find("Đảo vị trí")==null?u.find("Cách xếp ô"):u.find("Đảo vị trí")); if(u.find("Đảo vị trí")!=null) u.a.onBackPressed(); u.idle(); LaneView v=u.of(LaneView.class).get(0); for(View k:u.of(TextView.class)) if(k.isClickable()&&k.getParent().getParent().getParent() instanceof LanePad){ int[] a=new int[2],b=new int[2]; k.getLocationInWindow(a); v.getLocationInWindow(b); assertTrue(m+" phím lọt ô "+((TextView)k).getText()+" "+(a[1]-b[1])+"+"+k.getHeight()+"/"+v.getHeight(),a[1]>=b[1]&&a[1]+k.getHeight()<=b[1]+v.getHeight()&&a[0]>=b[0]&&a[0]+k.getWidth()<=b[0]+v.getWidth()); } u.shot("lane-pad-"+m.length()+p); } }
  }
  static String at(java.util.List<java.net.InetAddress> l){ return l.size()+" "+l.get(0).getHostAddress()+" "+l.get(l.size()-1).getHostAddress(); }
  static byte[] ip(int a,int b,int c,int d){ return new byte[]{(byte)a,(byte)b,(byte)c,(byte)d}; }
  @Test public void around(){
    assertEquals("1 192.168.1.255 192.168.1.255",at(LaneLink.around(ip(192,168,1,20),24,false)));
    assertEquals("254 192.168.1.255 192.168.1.254",at(LaneLink.around(ip(192,168,1,20),24,true)));
    assertEquals("254 10.0.255.255 10.0.7.254",at(LaneLink.around(ip(10,0,7,9),16,true)));
    assertEquals("14 172.20.10.15 172.20.10.14",at(LaneLink.around(ip(172,20,10,2),28,true)));
    for(java.net.InetAddress a:LaneLink.around(ip(192,168,1,20),24,true)) assertNotEquals("192.168.1.20",a.getHostAddress());
    assertTrue(LaneLink.around(new byte[16],64,true).isEmpty()); assertTrue(LaneLink.around(ip(1,2,3,4),32,true).isEmpty()); }
  // Wi-Fi xe không phải mạng mặc định: box phải hỏi và nối trên đúng mạng đó.
  @Test public void ownNetwork() throws Exception { net(false); }
  // Điện thoại không trả lời lời hỏi nào: gõ từng địa chỉ vẫn phải nối được.
  @Test public void knocks() throws Exception { net(true); }
  // Không có LANE: nói rõ thấy máy khác hay không, và địa chỉ của box
  @Test public void says() throws Exception { phone.stop(); LaneLink l=wifi(new boolean[1]); feed=false; l.setCode("123456"); l.start(); Context c=RuntimeEnvironment.getApplication(); c.getSharedPreferences("evlauncher",0);
    until("dò xong",()->l.seen>=0); String t=LaneView.help(c,l); System.out.println(l.seen+" | "+t); assertTrue(t,t.contains("máy khác")&&t.contains("127.0.0.9")); l.stop(); }
  LaneLink wifi(final boolean[] live) throws Exception {
    android.net.ConnectivityManager cm=(android.net.ConnectivityManager)RuntimeEnvironment.getApplication().getSystemService(Context.CONNECTIVITY_SERVICE);
    ShadowConnectivityManager sh=Shadows.shadowOf(cm); sh.clearAllNetworks(); android.net.Network n=ShadowNetwork.newInstance(77);
    android.net.NetworkCapabilities nc=ShadowNetworkCapabilities.newInstance(); Shadows.shadowOf(nc).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI);
    android.net.LinkProperties lp=new android.net.LinkProperties(); lp.setInterfaceName("wlan0");
    android.net.LinkAddress la=org.robolectric.util.ReflectionHelpers.callConstructor(android.net.LinkAddress.class,org.robolectric.util.ReflectionHelpers.ClassParameter.from(java.net.InetAddress.class,java.net.InetAddress.getByAddress(ip(127,0,0,9))),org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class,24));
    org.robolectric.util.ReflectionHelpers.callInstanceMethod(lp,"addLinkAddress",org.robolectric.util.ReflectionHelpers.ClassParameter.from(android.net.LinkAddress.class,la));
    sh.addNetwork(n,null); sh.setNetworkCapabilities(n,nc); sh.setLinkProperties(n,lp);
    LaneLink.LOOP=true; final LaneLink[] l=new LaneLink[1]; at=n; l[0]=new LaneLink(RuntimeEnvironment.getApplication(),new LaneLink.Host(){ public void onLane(){ live[0]=l[0].live(); } }); return l[0]; }
  android.net.Network at;
  void net(boolean deaf) throws Exception { if(deaf){ java.lang.reflect.Field f=BoxLink.class.getDeclaredField("finder"); f.setAccessible(true); Thread.sleep(200); ((java.net.DatagramSocket)f.get(phone)).close(); Thread.sleep(100); }
    final boolean[] live={false}; LaneLink l=wifi(live); l.setCode(phone.getCode()); l.start(); until("nối",()->live[0]); l.stop(); LaneLink.LOOP=false;
    assertTrue("phải gắn vào mạng Wi-Fi",Shadows.shadowOf(at).boundSocketCount()>0); }
}
