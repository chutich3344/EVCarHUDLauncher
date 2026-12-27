package com.evcar.launcher;

import android.content.*;
import android.os.*;
import android.util.Log;

/** One access dialog, one launch, one return. Drive stays subscribed throughout. */
final class QuickWake implements Drive.Watcher {
    private final DashboardActivity host;
    private final Drive drive;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean waiting,automatic=true,held,opening;
    private long deadline,began;
    static final int ACCESS=683;
    QuickWake(DashboardActivity h,Drive d){host=h;drive=d;}
    void request(){
        if(held||waiting)return;
        automatic=false;
        if(WazeLink.provider(host)==null){host.toast("Không thấy Waze Mod có API trên box");return;}
        if(drive.waze.state==WazeLink.LIVE){open();return;}
        try{
            Intent i=WazeLink.access(host);
            if(i==null){host.toast("Không tìm thấy Waze Mod");return;}
            host.startActivityForResult(i,ACCESS);
        }catch(RuntimeException e){host.toast("Waze Mod chưa hỗ trợ cấp quyền");}
    }
    void result(){
        waiting=true;deadline=SystemClock.uptimeMillis()+6000;
        drive.retryWaze();
        handler.removeCallbacks(check);handler.postDelayed(check,200);
    }
    void resumed(){
        if(opening && SystemClock.uptimeMillis()-began>300){cancel();return;}
        if(waiting||automatic){handler.removeCallbacks(check);handler.postDelayed(check,450);}
    }
    private final Runnable check=new Runnable(){
        public void run(){
            if(opening||!host.started()||host.isFinishing()||host.splitting())return;
            if(!host.hasWindowFocus()){
                if(waiting&&SystemClock.uptimeMillis()<deadline)handler.postDelayed(this,200);
                return;
            }
            if(waiting){
                if(drive.waze.state==WazeLink.LIVE){waiting=false;open();return;}
                if(SystemClock.uptimeMillis()>=deadline){
                    waiting=false;host.toast("Waze chưa xác nhận quyền chia sẻ. Kiểm tra trong Waze Mod.");return;
                }
                handler.postDelayed(this,250);
            }else if(automatic){
                automatic=false;
                if(WazeWake.needed(host)&&drive.waze.state==WazeLink.LIVE&&BubbleService.allowed(host))open();
            }
        }
    };
    private void open(){
        String pkg=WazeLink.provider(host);
        Intent i=pkg==null?null:host.getPackageManager().getLaunchIntentForPackage(pkg);
        if(i==null){host.toast("Không tìm thấy màn hình chính Waze Mod");return;}
        automatic=false;waiting=false;held=opening=true;
        drive.watch(this);
        // Same task where possible to allow returning from the foreground task without special permissions.
        i.setFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if(BubbleService.allowed(host))i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{
            began=SystemClock.uptimeMillis();
            host.startActivity(i);
            Log.i("BoxWake","open");
            handler.postAtTime(this::back,began+3000);
        }catch(RuntimeException e){cancel();host.toast("Không mở được Waze Mod");}
    }
    private void back(){
        if(!opening)return;
        opening=false;
        long elapsed=SystemClock.uptimeMillis()-began;
        if(elapsed>6000 || host.isDestroyed()||host.isFinishing()){cancel();return;}
        Log.i("BoxWake","return after "+elapsed+"ms");
        try{
            host.startActivity(new Intent(host,DashboardActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra("wake_return",true));
        }catch(RuntimeException e){Log.w("BoxWake","return denied",e);}
        handler.postDelayed(this::cancel,2200);
    }
    @Override public void onDrive(){}
    void cancel(){
        waiting=opening=automatic=false;handler.removeCallbacksAndMessages(null);
        if(held){held=false;drive.unwatch(this);}
    }
}
