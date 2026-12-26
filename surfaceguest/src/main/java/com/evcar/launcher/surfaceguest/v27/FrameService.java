package com.evcar.launcher.surfaceguest.v27;
import android.app.*;import android.content.*;import android.graphics.*;import android.hardware.display.DisplayManager;import android.os.*;import android.view.*;import android.widget.*;
public class FrameService extends Service {
 SurfaceControlViewHost host;FlatLaneView panel;int touches;int source;int signal=-1;String currentClient; int currentGeneration; String owner="com.evcar.launcher.test.v39";
 final Messenger endpoint=new Messenger(new Handler(Looper.getMainLooper(),m->{try{String[] pkgs=getPackageManager().getPackagesForUid(m.sendingUid);boolean ok=false;if(pkgs!=null)for(String p:pkgs)if(owner.equals(p))ok=true;if(!ok)return true;
 Bundle b=m.getData();int w=b.getInt("w"),h=b.getInt("h");String client=b.getString("client");if(client==null)return true;if(m.what==1){close();currentClient=client;currentGeneration=m.arg1;Display d=getSystemService(DisplayManager.class).getDisplay(b.getInt("display"));if(d==null)throw new IllegalStateException("Display missing");IBinder token=b.getBinder("token");if(token==null)throw new IllegalArgumentException("Host token missing");if(w<1||h<1||w>8192||h>8192)throw new IllegalArgumentException("Invalid bounds");
 Context c=createDisplayContext(d);host=new SurfaceControlViewHost(c,d,token);final Messenger callbacks=m.replyTo; final int eventGeneration=m.arg1;
 panel=new FlatLaneView(c,source,signal,touches,(newSource,newSignal)->{
   source=newSource;signal=newSignal;touches++;
   try{Message event=Message.obtain(null,12);event.arg1=eventGeneration;callbacks.send(event);}catch(Exception ignored){}
   return touches;
 });
 host.setView(panel,w,h);SurfaceControlViewHost.SurfacePackage sp=host.getSurfacePackage();Message r=Message.obtain(null,10);r.arg1=m.arg1;Bundle rb=new Bundle();rb.putParcelable("surface",sp);r.setData(rb);try{m.replyTo.send(r);}finally{sp.release();}
 }else if(m.what==2&&host!=null&&client.equals(currentClient)&&m.arg1==currentGeneration){if(w>0&&h>0&&w<=8192&&h<=8192){host.relayout(w,h);}}else if(m.what==3&&client.equals(currentClient)&&m.arg1==currentGeneration){close();}
 }catch(Throwable e){try{Message r=Message.obtain(null,11);r.arg1=m.arg1;Bundle b=new Bundle();b.putString("status","GUEST ERROR "+e);r.setData(b);if(m.replyTo!=null)m.replyTo.send(r);}catch(Exception ignored){}close();}return true;}));
 void close(){if(host!=null){host.release();host=null;}panel=null;currentClient=null;}
 @Override public IBinder onBind(Intent i){return endpoint.getBinder();}
 @Override public boolean onUnbind(Intent i){close();return false;}
 @Override public void onDestroy(){close();super.onDestroy();}
}