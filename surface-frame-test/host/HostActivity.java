package com.evcar.launcher.surfacehost.v26;
import android.app.*;import android.content.*;import android.os.*;import android.view.*;import android.widget.*;
public class HostActivity extends Activity {
 static final String GUEST="com.evcar.launcher.surfaceguest.v26";
 LinearLayout body,left;SurfaceView frame;TextView info;Messenger remote;boolean bound,created,requested;int width,height,clicks;float ratio=.5f;
 final Messenger reply=new Messenger(new Handler(Looper.getMainLooper(),m->{if(m.what==10){try{Bundle b=m.getData();b.setClassLoader(SurfaceControlViewHost.SurfacePackage.class.getClassLoader());SurfaceControlViewHost.SurfacePackage p=b.getParcelable("surface");if(p==null){info.setText("Không nhận SurfacePackage");requested=false;}else if(!created){p.release();requested=false;}else{frame.setChildSurfacePackage(p);info.setText("SURFACE ATTACHED • "+width+"×"+height+" px\nGuest APK riêng • thử chạm khung");}}catch(Exception e){info.setText("ATTACH ERROR "+e);}}else if(m.what==11){info.setText(m.getData().getString("status"));}return true;}));
 final ServiceConnection conn=new ServiceConnection(){public void onServiceConnected(ComponentName n,IBinder b){remote=new Messenger(b);info.setText("Guest service CONNECTED");sendSize();}public void onServiceDisconnected(ComponentName n){remote=null;requested=false;info.setText("Guest mất kết nối");}};
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 @Override public void onCreate(Bundle b){super.onCreate(b);
 body=new LinearLayout(this);body.setOrientation(0);body.setBackgroundColor(0xff132735);setContentView(body);
 left=new LinearLayout(this);left.setOrientation(1);left.setPadding(dp(8),dp(8),dp(8),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(left);body.addView(scroll,new LinearLayout.LayoutParams(0,-1,1-ratio));
 TextView title=new TextView(this);title.setText("EVLauncher V26\nSURFACE FRAME");title.setTextSize(22);title.setTextColor(-1);left.addView(title);
 info=new TextView(this);info.setText("Cài LANE Surface Guest trước");info.setTextSize(15);info.setTextColor(-1);left.addView(info);
 button("Kết nối Guest",()->connect());button("Frame 30%",()->resize(.3f));button("Frame 50%",()->resize(.5f));button("Frame 70%",()->resize(.7f));
 Button touch=button("Chạm HOST • 0",()->{});touch.setOnClickListener(v->touch.setText("Chạm HOST • "+(++clicks)));button("Ngắt Guest",()->disconnect());
 frame=new SurfaceView(this);frame.setZOrderOnTop(true);frame.setBackgroundColor(0xff0d2526);body.addView(frame,new LinearLayout.LayoutParams(0,-1,ratio));
 frame.getHolder().addCallback(new SurfaceHolder.Callback(){public void surfaceCreated(SurfaceHolder h){created=true;frame.post(()->sendSize());}public void surfaceChanged(SurfaceHolder h,int format,int w,int ht){width=w;height=ht;sendSize();}public void surfaceDestroyed(SurfaceHolder h){created=false;releaseRemote();}});
 }
 Button button(String label,Runnable r){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->r.run());left.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
 void connect(){if(bound){sendSize();return;}try{Intent i=new Intent().setComponent(new ComponentName(GUEST,GUEST+".FrameService"));bound=bindService(i,conn,BIND_AUTO_CREATE);if(!bound)info.setText("Không tìm thấy service Guest.");}catch(Exception e){info.setText("BIND ERROR "+e);}}
 void resize(float r){ratio=r;body.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(0,-1,1-r));frame.setLayoutParams(new LinearLayout.LayoutParams(0,-1,r));}
 void sendSize(){if(remote==null||!created||width<=0||height<=0)return;try{IBinder token=frame.getHostToken();if(token==null){info.setText("Host token chưa sẵn sàng");return;}Message m=Message.obtain(null,requested?2:1);Bundle b=new Bundle();b.putBinder("token",token);b.putInt("display",frame.getDisplay().getDisplayId());b.putInt("w",width);b.putInt("h",height);m.setData(b);m.replyTo=reply;remote.send(m);requested=true;if(m.what==2)info.setText("RESIZE SENT • "+width+"×"+height+" px");}catch(Exception e){info.setText("SEND ERROR "+e);requested=false;}}
 void releaseRemote(){if(remote!=null&&requested){try{remote.send(Message.obtain(null,3));}catch(Exception ignored){}}requested=false;}
 void disconnect(){releaseRemote();if(bound){unbindService(conn);bound=false;}remote=null;if(frame!=null)frame.setVisibility(View.INVISIBLE);info.setText("Đã ngắt Guest");frame.post(()->frame.setVisibility(View.VISIBLE));}
 @Override protected void onDestroy(){releaseRemote();if(bound)unbindService(conn);super.onDestroy();}
}