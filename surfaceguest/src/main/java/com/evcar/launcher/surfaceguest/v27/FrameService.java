package com.evcar.launcher.surfaceguest.v27;
import android.app.*;import android.content.*;import android.graphics.*;import android.hardware.display.DisplayManager;import android.os.*;import android.view.*;import android.widget.*;
public class FrameService extends Service {
 SurfaceControlViewHost host;TextView dimensions;int touches;String owner="com.evcar.launcher.test.v27";
 final Messenger endpoint=new Messenger(new Handler(Looper.getMainLooper(),m->{try{String[] pkgs=getPackageManager().getPackagesForUid(m.sendingUid);boolean ok=false;if(pkgs!=null)for(String p:pkgs)if(owner.equals(p))ok=true;if(!ok)return true;
 Bundle b=m.getData();int w=b.getInt("w"),h=b.getInt("h");if(m.what==1){close();Display d=getSystemService(DisplayManager.class).getDisplay(b.getInt("display"));if(d==null)throw new IllegalStateException("Display missing");IBinder token=b.getBinder("token");if(token==null)throw new IllegalArgumentException("Host token missing");if(w<1||h<1||w>8192||h>8192)throw new IllegalArgumentException("Invalid bounds");
 Context c=createDisplayContext(d);host=new SurfaceControlViewHost(c,d,token);LinearLayout l=new LinearLayout(c);l.setOrientation(1);l.setBackgroundColor(0xff18443a);l.setPadding(6,6,6,6);
 TextView title=new TextView(c);title.setText("LANE Surface Guest • GIẢ LẬP");title.setTextSize(19);title.setTextColor(-1);l.addView(title);dimensions=new TextView(c);dimensions.setTextSize(15);dimensions.setTextColor(-1);l.addView(dimensions);update(w,h);
 View road=new View(c){Paint p=new Paint(3);protected void onDraw(Canvas a){float x=getWidth(),y=getHeight();a.drawColor(0xff23333e);Path path=new Path();path.moveTo(x*.12f,y);path.lineTo(x*.43f,y*.08f);path.lineTo(x*.57f,y*.08f);path.lineTo(x*.88f,y);path.close();p.setColor(0xff576b75);a.drawPath(path,p);p.setColor(0xff62dfb1);p.setStrokeWidth(5);a.drawLine(x*.5f,y*.12f,x*.5f,y*.9f,p);p.setColor(-1);a.drawRoundRect(x*.43f,y*.72f,x*.57f,y*.92f,8,8,p);}};l.addView(road,new LinearLayout.LayoutParams(-1,0,1));
 final Messenger callbacks=m.replyTo; final int eventGeneration=m.arg1; Button tap=new Button(c);tap.setText("CHẠM GUEST • "+touches);tap.setOnClickListener(v->{tap.setText("CHẠM GUEST • "+(++touches));try{Message event=Message.obtain(null,12);event.arg1=eventGeneration;callbacks.send(event);}catch(Exception ignored){}});l.addView(tap,new LinearLayout.LayoutParams(-1,-2));
 host.setView(l,w,h);SurfaceControlViewHost.SurfacePackage sp=host.getSurfacePackage();Message r=Message.obtain(null,10);r.arg1=m.arg1;Bundle rb=new Bundle();rb.putParcelable("surface",sp);r.setData(rb);try{m.replyTo.send(r);}finally{sp.release();}
 }else if(m.what==2&&host!=null){if(w>0&&h>0&&w<=8192&&h<=8192){host.relayout(w,h);update(w,h);}}else if(m.what==3){close();}
 }catch(Throwable e){try{Message r=Message.obtain(null,11);r.arg1=m.arg1;Bundle b=new Bundle();b.putString("status","GUEST ERROR "+e);r.setData(b);if(m.replyTo!=null)m.replyTo.send(r);}catch(Exception ignored){}close();}return true;}));
 void update(int w,int h){dimensions.setText("SURFACE VIEW • PID "+android.os.Process.myPid()+"\nKích thước thật "+w+" × "+h+" px");}
 void close(){if(host!=null){host.release();host=null;}dimensions=null;}
 @Override public IBinder onBind(Intent i){return endpoint.getBinder();}
 @Override public boolean onUnbind(Intent i){close();return false;}
 @Override public void onDestroy(){close();super.onDestroy();}
}