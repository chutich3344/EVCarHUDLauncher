package com.evcar.launcher;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.util.Log;
import android.view.Gravity;
import android.widget.TextView;

/** The two sides belong to Android. Never put two preview cards in the remaining side. */
public final class SplitCoordinator {
    private final DashboardActivity owner;
    private final Handler main = new Handler(Looper.getMainLooper());
    private static SplitCoordinator waiting;
    private Side side;
    private int serial;
    private Intent first,second;
    private boolean widgets, confirmed, launched;
    private int width,height;
    private long until;
    private String leftId="";
    private boolean engaged;
    private static int sequence;
    SplitCoordinator(DashboardActivity activity){ owner=activity; }
    boolean busy(){return engaged;}
    private void log(String t){ Log.i("BoxPair",serial+" "+t); }
    private boolean resized(){
        int x=owner.getWindow().getDecorView().getWidth(),y=owner.getWindow().getDecorView().getHeight();
        return x>0 && y>0 && (x<width*.88f || y<height*.78f);
    }
    void begin(Intent a, Intent b, boolean hybrid){
        if(engaged)return;
        if(Build.VERSION.SDK_INT<32 && !owner.isInMultiWindowMode()){
            owner.toast("Mở EVLauncher trong chia đôi của box trước");return;
        }
        if(a==null || (!hybrid && b==null)){owner.toast("Chọn lại ứng dụng đã cài trên box");return;}
        if(!hybrid && a.getComponent().getPackageName().equals(b.getComponent().getPackageName())){
            owner.toast("Vui lòng chọn hai ứng dụng khác nhau");return;
        }
        reset();
        engaged=true;widgets=hybrid;first=a;second=hybrid?a:b;serial=++sequence;
        width=owner.getWindow().getDecorView().getWidth();height=owner.getWindow().getDecorView().getHeight();
        leftId=first.getComponent().flattenToString();
        owner.splitUi(widgets?"widgets":"opening",leftId);
        log("begin widgets="+hybrid+" initial="+width+"x"+height+" split="+owner.isInMultiWindowMode());
        boolean existing=owner.isInMultiWindowMode();
        Intent right;
        if(hybrid||existing){
            right=new Intent(second);
        }else{
            waiting=this;
            right=new Intent(owner,Side.class).addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK).putExtra("serial",serial);
        }
        right.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
        try{
            owner.startActivity(right);
            until=SystemClock.uptimeMillis()+5400;
            main.postDelayed(poll,existing?600:120);
        }catch(RuntimeException e){fail("Không thể mở màn hình bên cạnh");}
    }
    private final Runnable poll=new Runnable(){
        public void run(){
            if(!engaged || confirmed)return;
            if(SystemClock.uptimeMillis()>=until){fail("Android chưa chia được màn hình. Dùng Chia đôi của box để thử lại.");return;}
            boolean split=owner.isInMultiWindowMode() || resized();
            boolean rightReady=waiting!=SplitCoordinator.this || (side!=null && side.isResumedNow && side.getWindow().getDecorView().getWidth()>0);
            if(!owner.started() || !split || !rightReady){main.postDelayed(this,100);return;}
            confirmed=true;
            log("confirmed split="+owner.isInMultiWindowMode()+" resized="+resized());
            if(widgets){owner.splitUi("widgets",leftId);return;}
            if(side!=null){
                try{
                    side.startActivity(new Intent(second).setFlags(0));
                    log("right dispatched");
                    side.finish();
                    side=null;waiting=null;
                }catch(RuntimeException ex){fail("Ứng dụng bên phải không mở được");return;}
            }
            main.postDelayed(SplitCoordinator.this::replaceLeft,420);
        }
    };
    private void replaceLeft(){
        if(!engaged || widgets || launched)return;
        if(!owner.started() || !(owner.isInMultiWindowMode()||resized())){
            fail("Box đã thoát chế độ chia đôi");return;
        }
        launched=true;
        try{
            BubbleService.show(owner,second.getComponent().flattenToString());
            owner.startActivity(new Intent(first).setFlags(0));
            log("left dispatched");
            main.postDelayed(()->{if(engaged&&owner.started())owner.splitUi("retry",leftId);},1800);
        }catch(RuntimeException e){owner.splitUi("retry",leftId);owner.toast("Ứng dụng bên trái không mở được");}
    }
    void retry(){
        if(!engaged||widgets||!confirmed)return;
        launched=false;replaceLeft();
    }
    void changed(){
        if(!engaged||!confirmed)return;
        main.postDelayed(()->{
            if(engaged&&owner.started()&&!owner.isInMultiWindowMode()&&!resized())reset();
        },450);
    }
    void returned(){
        if(!engaged||!confirmed)return;
        if(!owner.isInMultiWindowMode()&&!resized()){reset();return;}
        owner.splitUi(widgets?"widgets":"retry",leftId);
    }
    private void fail(String message){
        log(message);reset();owner.toast(message);
    }
    void reset(){
        main.removeCallbacksAndMessages(null);
        if(waiting==this)waiting=null;
        if(side!=null){side.finish();side=null;}
        if(engaged)owner.splitUi("","");engaged=confirmed=launched=widgets=false;first=second=null;
    }
    // Internal, non-exported activity with a separate affinity. Never accepts an app from an external intent.
    public static final class Side extends Activity {
        boolean isResumedNow;
        @Override protected void onCreate(Bundle state){
            super.onCreate(state);
            if(waiting==null||waiting.serial!=getIntent().getIntExtra("serial",-1)){finish();return;}
            TextView v=new TextView(this);v.setText("Đang mở ứng dụng bên phải…");v.setGravity(Gravity.CENTER);
            v.setBackgroundColor(0xff111918);v.setTextColor(0xff59d8a2);v.setTextSize(18);setContentView(v);
            waiting.side=this;
        }
        @Override protected void onResume(){super.onResume();isResumedNow=true;}
        @Override protected void onPause(){isResumedNow=false;super.onPause();}
        @Override protected void onDestroy(){if(waiting!=null&&waiting.side==this)waiting.side=null;super.onDestroy();}
    }
}
