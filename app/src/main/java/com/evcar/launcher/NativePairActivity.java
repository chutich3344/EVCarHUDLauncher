package com.evcar.launcher;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Native multi-window pair, not a TaskView or a guest Activity embedded into a View. */
public final class NativePairActivity extends Activity {
    private static final String TARGET="target",PHONE="phone";
    private static final String PREF="native_pair";
    private Store store;
    private Theme theme;
    private LinearLayout root,rail,content;
    private FrameLayout laneBox;
    private TextView status;
    private MediaControls player;
    private SurfaceGuestPane guest;
    private LaneView phoneLane;
    private boolean phone, visible, pickerShown, pickerOnFocus, focusLaunchQueued;
    private Intent pending,lastTarget;
    private String lastLabel="";
    static Intent launchIntent(String id){
        ComponentName c=id==null?null:ComponentName.unflattenFromString(id);
        return c==null?null:new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(c);
    }
    static void open(Activity a,Intent target,boolean phone){
        Intent i=new Intent(a,NativePairActivity.class).putExtra(PHONE,phone)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(target!=null)i.putExtra(TARGET,target);
        a.startActivity(i);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store=new Store(this);theme=Theme.ALL[store.theme];
        phone=state==null?getIntent().getBooleanExtra(PHONE,false):state.getBoolean(PHONE);
        if(state==null)pending=getIntent().getParcelableExtra(TARGET);
        else {lastTarget=state.getParcelable("last");lastLabel=state.getString("label","");}
        pickerOnFocus=state==null&&pending==null;
        root=new LinearLayout(this);root.setOrientation(LinearLayout.HORIZONTAL);root.setBackgroundColor(theme.bg);
        rail=new LinearLayout(this);rail.setOrientation(LinearLayout.VERTICAL);rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(3),dp(3),dp(3),dp(3));
        TextClock clock=new TextClock(this);clock.setFormat24Hour("HH:mm");clock.setFormat12Hour("HH:mm");
        clock.setTextColor(theme.ink);clock.setTextSize(14);clock.setGravity(Gravity.CENTER);
        rail.addView(clock,new LinearLayout.LayoutParams(-1,dp(34)));
        railKey(R.drawable.ic_change,"Đổi app native",this::pick);
        railKey(R.drawable.ic_arrange,"Thử Task mới / mở lại",()->{if(lastTarget!=null)launch(lastTarget,true);else pick();});
        railKey(R.drawable.ic_lane,"Đổi LANE: Guest / điện thoại",()->{phone=!phone;buildLane();});
        railKey(R.drawable.ic_exit,"Về Launcher",this::home);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(rail);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        status=new TextView(this);status.setTextColor(theme.accent);status.setTextSize(12);status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        content.addView(status,new LinearLayout.LayoutParams(-1,dp(33)));
        laneBox=new FrameLayout(this);content.addView(laneBox,new LinearLayout.LayoutParams(-1,0,1));
        player=new MediaControls(this,theme,null);content.addView(player,new LinearLayout.LayoutParams(-1,-2));
        if(!store.railRight)root.addView(scroll,new LinearLayout.LayoutParams(dp(55),-1));
        root.addView(content,new LinearLayout.LayoutParams(0,-1,1));
        if(store.railRight)root.addView(scroll,new LinearLayout.LayoutParams(dp(55),-1));
        setContentView(root);buildLane();update();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void railKey(int icon,String label,Runnable r){
        ImageButton b=new ImageButton(this);b.setImageResource(icon);b.setColorFilter(theme.ink);
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);b.setPadding(dp(10),dp(8),dp(10),dp(8));
        b.setContentDescription(label);b.setTooltipText(label);b.setBackgroundColor(theme.bg);
        b.setOnClickListener(v->r.run());rail.addView(b,new LinearLayout.LayoutParams(-1,dp(52)));
    }
    private void buildLane(){
        if(guest!=null){guest.close();guest=null;}
        if(phoneLane!=null){phoneLane.setOn(false);phoneLane=null;}
        laneBox.removeAllViews();
        if(phone){
            phoneLane=new LaneView(this,()->{});laneBox.addView(phoneLane,new FrameLayout.LayoutParams(-1,-1));
        }else{
            guest=new SurfaceGuestPane(this,()->{});laneBox.addView(guest,new FrameLayout.LayoutParams(-1,-1));
        }
        laneVisible();update();
    }
    private void laneVisible(){
        if(guest!=null)guest.setEnabledInPane(visible&&!pickerShown);
        if(phoneLane!=null)phoneLane.setOn(visible&&!pickerShown);
    }
    @Override protected void onStart(){super.onStart();visible=true;laneVisible();}
    @Override protected void onStop(){visible=false;laneVisible();super.onStop();}
    @Override protected void onDestroy(){
        if(guest!=null)guest.close();if(phoneLane!=null)phoneLane.setOn(false);
        super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle s){
        super.onSaveInstanceState(s);s.putBoolean(PHONE,phone);s.putParcelable("last",lastTarget);s.putString("label",lastLabel);
    }
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i);setIntent(i);pending=i.getParcelableExtra(TARGET);
        if(i.getBooleanExtra(PHONE,phone)!=phone){phone=!phone;buildLane();}
        pickerOnFocus=pending==null;
        if(hasWindowFocus())schedule();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);if(focus){if(player!=null)player.refresh();schedule();}
    }
    private void schedule(){
        if(root==null||focusLaunchQueued)return;
        focusLaunchQueued=true;
        root.post(()->{
            focusLaunchQueued=false;
            if(isFinishing()||!hasWindowFocus())return;
            if(pending!=null){Intent t=pending;pending=null;launch(t,false);}
            else if(pickerOnFocus){pickerOnFocus=false;pick();}
        });
    }
    @Override public void onMultiWindowModeChanged(boolean mode,Configuration c){
        super.onMultiWindowModeChanged(mode,c);update();
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);update();}
    private void update(){
        if(status==null)return;
        status.setText((isInMultiWindowMode()?"NATIVE PAIR • YES":"NATIVE PAIR • chưa chia")
            +(lastLabel.isEmpty()?"":" · "+lastLabel));
    }
    private void home(){
        visible=false;laneVisible();
        try{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));}
        catch(RuntimeException ignored){}
        finish();
    }
    private void pick(){
        if(pickerShown||isFinishing())return;
        pickerShown=true;laneVisible();
        new Thread(()->{
            List<Apps.Item> all=Apps.all(this);List<Apps.Item> items=new ArrayList<>();
            for(Apps.Item a:all){ComponentName n=ComponentName.unflattenFromString(a.id);if(n!=null&&!Apps.surface(a.id)
                &&!n.getPackageName().startsWith("com.evcar.launcher.surfaceguest.")
                &&!n.getPackageName().startsWith("com.evcar.launcher.nativepair.")
                &&!n.getPackageName().startsWith("com.evcar.launcher.test."))items.add(a);}
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()){pickerShown=false;return;}
                String[] names=new String[items.size()];
                for(int j=0;j<items.size();j++)names[j]=items.get(j).label;
                AlertDialog d=new AlertDialog.Builder(this).setTitle("Mở app cạnh LANE")
                    .setItems(names,(dialog,j)->launch(launchIntent(items.get(j).id),false))
                    .setNegativeButton("Đóng",null).create();
                d.setOnDismissListener(x->{pickerShown=false;laneVisible();});d.show();
            });
        }).start();
    }
    private void launch(Intent target,boolean multiple){
        if(target==null)return;
        Intent i=new Intent(target);i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT|
            (multiple?Intent.FLAG_ACTIVITY_MULTIPLE_TASK:0));
        lastTarget=new Intent(target);
        String pkg=i.getComponent()!=null?i.getComponent().getPackageName():i.getPackage();
        lastLabel=pkg==null?"":pkg;
        try{if(pkg!=null)lastLabel=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}
        catch(Exception ignored){}
        update();
        try { startActivity(i); }
        catch(ActivityNotFoundException e) {
            if(i.getDataString()!=null&&i.getDataString().startsWith("https://waze.com/ul?")){
                try { i.setData(android.net.Uri.parse(i.getDataString().replace("https://waze.com/ul?","waze://?")));startActivity(i);return; }
                catch(RuntimeException ignored){}
            }
            Toast.makeText(this,"Không mở được app native",Toast.LENGTH_SHORT).show();
        }catch(RuntimeException e){Toast.makeText(this,"Box từ chối mở cửa sổ cạnh",Toast.LENGTH_SHORT).show();}
        // No forced relaunch: system may choose fullscreen depending on firmware.
        root.postDelayed(()->{if(!isDestroyed())update();},1500);
    }
}
