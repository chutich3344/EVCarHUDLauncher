package com.evcar.launcher.frametest.v24;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class OverlayActivity extends Activity {
  TextView status; Spinner chooser; final ArrayList<ResolveInfo> apps=new ArrayList<>();
  int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
  @Override public void onCreate(Bundle b){
    super.onCreate(b);
    ScrollView scroll=new ScrollView(this); LinearLayout root=new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(12),dp(20),dp(12));scroll.addView(root);setContentView(scroll);
    TextView title=new TextView(this);title.setText("EVLauncher 0.6.24-test • Overlay Engine");title.setTextSize(23);root.addView(title);
    status=new TextView(this);status.setTextSize(18);root.addView(status);
    button(root,"1. Cấp quyền hiện trên ứng dụng khác",()->{try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){status.setText(e.toString());}});
    Intent q=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    apps.addAll(getPackageManager().queryIntentActivities(q,0));
    apps.removeIf(a->a.activityInfo.packageName.equals(getPackageName()));
    apps.sort((a,c)->a.loadLabel(getPackageManager()).toString().compareToIgnoreCase(c.loadLabel(getPackageManager()).toString()));
    ArrayList<String> labels=new ArrayList<>();int selected=0;
    for(int i=0;i<apps.size();i++){ResolveInfo a=apps.get(i);labels.add(a.loadLabel(getPackageManager())+" • "+a.activityInfo.packageName);if(a.activityInfo.packageName.equals("vn.vietmap.live"))selected=i;}
    chooser=new Spinner(this);chooser.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels));if(!labels.isEmpty())chooser.setSelection(selected);root.addView(chooser);
    button(root,"2. Hiện khung ADAS giả lập",()->startPanel(false));
    button(root,"3. Hiện khung + mở app đã chọn",()->startPanel(true));
    button(root,"Tắt khung / dừng test",()->{stopService(new Intent(this,PanelService.class));refresh();});
    TextView help=new TextView(this);help.setText("Kéo thanh tiêu đề để di chuyển. Nút +/- đổi kích thước; BẤM THỬ đếm số lần chạm. Chạm bên ngoài để kiểm tra bản đồ. X đóng khung. Chỉ test khi xe đứng yên. App dưới vẫn toàn màn hình, không phải nhúng thật.");help.setTextSize(17);root.addView(help);
  }
  void button(LinearLayout root,String s,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setOnClickListener(v->r.run());root.addView(b,new LinearLayout.LayoutParams(-1,dp(55)));}
  void refresh(){status.setText("Overlay permission: "+(Settings.canDrawOverlays(this)?"OK":"CHƯA CẤP")+" | Display #"+getWindowManager().getDefaultDisplay().getDisplayId()+"\n"+PanelService.last);}
  @Override protected void onResume(){super.onResume();refresh();}
  void startPanel(boolean launch){
    if(!Settings.canDrawOverlays(this)){status.setText("Cần cấp quyền Overlay trước.");return;}
    try{
      Intent i=new Intent(this,PanelService.class).putExtra("display",getWindowManager().getDefaultDisplay().getDisplayId());
      if(launch&&chooser.getSelectedItemPosition()>=0){ResolveInfo a=apps.get(chooser.getSelectedItemPosition());i.putExtra("pkg",a.activityInfo.packageName).putExtra("class",a.activityInfo.name);}
      startForegroundService(i);status.setText("Đã yêu cầu tạo khung. Xem khung bên trái.");
    }catch(Exception ex){status.setText(ex.toString());}
  }
  public static class PanelService extends Service{
    static String last="Chưa chạy panel";
    WindowManager wm;WindowManager.LayoutParams p; View panel; Context ctx; int dw,dh;int count; int sizeMode=0; 
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
      if(i==null){stopSelf();return START_NOT_STICKY;}
      if("stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
      try{
        NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("test","Overlay test",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,PanelService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"test").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("EVLauncher Overlay test").setContentText("Khung giả lập đang chạy • chạm Dừng để thoát").addAction(new Notification.Action.Builder(null,"Dừng",stop).build()).setOngoing(true).build();
        startForeground(24,n);
        if(!Settings.canDrawOverlays(this))throw new SecurityException("Overlay permission missing");
        remove();
        DisplayManager dm=getSystemService(DisplayManager.class);
        Display display=dm.getDisplay(i.getIntExtra("display",0));
        if(display==null)display=dm.getDisplay(Display.DEFAULT_DISPLAY);
        ctx=createDisplayContext(display);
        if(Build.VERSION.SDK_INT>=30)ctx=ctx.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
        wm=ctx.getSystemService(WindowManager.class);
        Rect bounds;if(Build.VERSION.SDK_INT>=30)bounds=wm.getMaximumWindowMetrics().getBounds();else{Point s=new Point();display.getRealSize(s);bounds=new Rect(0,0,s.x,s.y);}dw=bounds.width();dh=bounds.height();
        build();
        last="OVERLAY ADD OK | Display #"+display.getDisplayId()+" | "+dw+"x"+dh;
        String pkg=i.getStringExtra("pkg"), cls=i.getStringExtra("class");
        if(pkg!=null&&cls!=null){final int displayId=display.getDisplayId();new Handler(Looper.getMainLooper()).postDelayed(()->{if(panel==null)return;try{
          Intent launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(new ComponentName(pkg,cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
          ActivityOptions opts=ActivityOptions.makeBasic();opts.setLaunchDisplayId(displayId);startActivity(launch,opts.toBundle());last+=" | OPEN "+pkg;
        }catch(Exception e){last+=" | OPEN FAILED "+e.getClass().getSimpleName();Toast.makeText(this,"Mở app thủ công: "+e.getMessage(),Toast.LENGTH_LONG).show();}},250);}
      }catch(Exception e){last="OVERLAY FAILED "+e;Toast.makeText(this,last,Toast.LENGTH_LONG).show();stopSelf();}
      return START_NOT_STICKY;
    }
    int d(float x){return Math.max(1,(int)(x*ctx.getResources().getDisplayMetrics().density+.5f));}
    TextView label(String text,int sp){TextView t=new TextView(ctx);t.setText(text);t.setTextColor(Color.WHITE);t.setTextSize(sp);t.setGravity(Gravity.CENTER);return t;}
    void build(){
      LinearLayout box=new LinearLayout(ctx);box.setOrientation(LinearLayout.VERTICAL);box.setBackgroundColor(0xff142b39);
      LinearLayout row=new LinearLayout(ctx);row.setGravity(Gravity.CENTER_VERTICAL);row.setBackgroundColor(0xff25495b);
      TextView header=label("LANE TEST • Kéo",14);row.addView(header,new LinearLayout.LayoutParams(0,d(44),1));
      TextView smaller=label("−",22), bigger=label("+",22), close=label("×",24);
      row.addView(smaller,new LinearLayout.LayoutParams(d(36),d(44)));row.addView(bigger,new LinearLayout.LayoutParams(d(36),d(44)));row.addView(close,new LinearLayout.LayoutParams(d(42),d(44)));
      box.addView(row);
      TextView info=label("ADAS GIẢ LẬP | 0 km/h",14);box.addView(info,new LinearLayout.LayoutParams(-1,d(32)));
      View road=new View(ctx){final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();c.drawColor(0xff17242f);Path path=new Path();path.moveTo(w*.12f,h);path.lineTo(w*.43f,h*.08f);path.lineTo(w*.57f,h*.08f);path.lineTo(w*.88f,h);path.close();paint.setColor(0xff3d4d59);c.drawPath(path,paint);paint.setColor(0xff75d8b3);paint.setStrokeWidth(d(3));c.drawLine(w*.5f,h*.12f,w*.5f,h*.9f,paint);paint.setColor(0xffd1e3ef);c.drawRoundRect(w*.42f,h*.72f,w*.58f,h*.93f,d(6),d(6),paint);}};
      box.addView(road,new LinearLayout.LayoutParams(-1,0,1));
      TextView tap=label("BẤM THỬ • 0",17);tap.setBackgroundColor(0xff315e70);box.addView(tap,new LinearLayout.LayoutParams(-1,d(47)));
      tap.setOnClickListener(v->{tap.setText("BẤM THỬ • "+(++count));last="OWN TOUCH OK "+count+" | "+p.width+"x"+p.height;});
      panel=box;p=new WindowManager.LayoutParams(Math.min(dw,Math.max(d(210),dw/3)),Math.min(dh,Math.max(d(170),dh*2/3)),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.OPAQUE);
      p.gravity=Gravity.TOP|Gravity.LEFT;p.x=d(8);p.y=d(24);
      header.setOnTouchListener(new View.OnTouchListener(){float x,y;int ox,oy;public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();ox=p.x;oy=p.y;return true;case MotionEvent.ACTION_MOVE:p.x=ox+(int)(e.getRawX()-x);p.y=oy+(int)(e.getRawY()-y);apply();return true;case MotionEvent.ACTION_UP:last="DRAG OK | "+p.x+","+p.y;return true;default:return true;}}});
      smaller.setOnClickListener(v->resize(-1));bigger.setOnClickListener(v->resize(1));close.setOnClickListener(v->stopSelf());
      wm.addView(panel,p);
    }
    void resize(int delta){p.width=Math.max(Math.min(dw,d(190)),Math.min(dw*3/4,p.width+delta*dw/12));p.height=Math.max(Math.min(dh,d(150)),Math.min(dh*9/10,p.height+delta*dh/12));apply();last="RESIZE OK | "+p.width+"x"+p.height;}
    void apply(){p.x=Math.max(0,Math.min(dw-p.width,p.x));p.y=Math.max(0,Math.min(dh-p.height,p.y));try{wm.updateViewLayout(panel,p);}catch(Exception e){last="UPDATE FAILED "+e;}}
    void remove(){if(panel!=null&&wm!=null){try{wm.removeViewImmediate(panel);}catch(Exception ignored){}panel=null;}}
    @Override public void onDestroy(){remove();stopForeground(STOP_FOREGROUND_REMOVE);last+=" | STOPPED";super.onDestroy();}
  }
}