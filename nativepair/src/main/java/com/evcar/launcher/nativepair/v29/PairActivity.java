package com.evcar.launcher.nativepair.v29;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class PairActivity extends Activity {
    private static final String MAPS="com.google.android.apps.maps";
    private final ArrayList<ResolveInfo> targets=new ArrayList<>();
    private Spinner picker;
    private EditText destination;
    private TextView status,history;
    private LinearLayout controls,root;
    private String lastOutcome="Chưa thử";
    private boolean everMulti;
    private int touches;
    private final StringBuilder log=new StringBuilder();
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff19232d);root.setPadding(dp(6),dp(3),dp(6),dp(3));
        status=new TextView(this);status.setTextColor(0xff38d786);status.setTextSize(13);
        root.addView(status,new LinearLayout.LayoutParams(-1,-2));
        controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);
        picker=new Spinner(this);
        PackageManager pm=getPackageManager();
        Intent all=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for(ResolveInfo r:pm.queryIntentActivities(all,0)){
            if(r.activityInfo==null||getPackageName().equals(r.activityInfo.packageName))continue;
            targets.add(r);
        }
        Collections.sort(targets,(a,b)->{
            int x=priority(a.activityInfo.packageName),y=priority(b.activityInfo.packageName);
            return x!=y?Integer.compare(x,y):a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
        });
        ArrayList<String> labels=new ArrayList<>();
        for(ResolveInfo r:targets)labels.add(r.loadLabel(pm).toString());
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels);
        picker.setAdapter(adapter);
        controls.addView(picker,new LinearLayout.LayoutParams(-1,dp(40)));
        destination=new EditText(this);destination.setSingleLine(true);
        destination.setTextSize(13);destination.setHint("Điểm đến Maps (không bắt buộc)");destination.setInputType(InputType.TYPE_CLASS_TEXT);
        controls.addView(destination,new LinearLayout.LayoutParams(-1,dp(40)));
        LinearLayout launch=new LinearLayout(this);
        button(launch,"Mở cạnh",()->open(false));
        button(launch,"Task mới",()->open(true));
        controls.addView(launch,new LinearLayout.LayoutParams(-1,dp(44)));
        history=new TextView(this);history.setTextColor(0xffaab4be);history.setTextSize(12);history.setMaxLines(3);
        controls.addView(history);
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout top=new LinearLayout(this);
        button(top,"LANE / nút test",()->controls.setVisibility(controls.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        button(top,"Sao chép log",()->{
            ClipboardManager clip=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            clip.setPrimaryClip(ClipData.newPlainText("V29 Native Pair",log.toString()));
            Toast.makeText(this,"Đã sao chép",Toast.LENGTH_SHORT).show();
        });
        root.addView(top,new LinearLayout.LayoutParams(-1,dp(42)));
        FlatLaneView lane=new FlatLaneView(this,0,-1,touches,(s,g)->++touches);
        root.addView(lane,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)update();});
        record("Android "+android.os.Build.VERSION.RELEASE+" • SDK "+android.os.Build.VERSION.SDK_INT);
        update();
    }
    private static int priority(String p){
        if(MAPS.equals(p))return 0;
        if("com.waze".equals(p))return 1;
        if("vn.vietmap.live".equals(p))return 2;
        if("com.gofa.mobile".equals(p))return 3;
        return 4;
    }
    private void button(LinearLayout parent,String text,Runnable callback){
        Button b=new Button(this);b.setAllCaps(false);b.setTextSize(12);b.setText(text);
        b.setOnClickListener(v->callback.run());
        parent.addView(b,new LinearLayout.LayoutParams(0,-1,1));
    }
    private void open(boolean multiple){
        int which=picker.getSelectedItemPosition();
        if(which<0||which>=targets.size()){record("Không thấy app");return;}
        ActivityInfo a=targets.get(which).activityInfo;
        String pkg=a.packageName;
        Intent i;
        String to=destination.getText().toString().trim();
        if(MAPS.equals(pkg)&&!to.isEmpty()){
            i=new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+Uri.encode(to))).setPackage(pkg);
        }else{
            i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(pkg,a.name));
        }
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT|
            (multiple?Intent.FLAG_ACTIVITY_MULTIPLE_TASK:0));
        everMulti=false;
        record("Yêu cầu "+pkg+" • "+(multiple?"ADJACENT + MULTIPLE_TASK":"ADJACENT"));
        ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(destination.getWindowToken(),0);
        destination.clearFocus();
        try{
            startActivity(i);
            record("Đã gửi yêu cầu, chờ xác nhận multi-window");
            root.postDelayed(()->{record("Kiểm tra sau 2s: multi="+isInMultiWindowMode());update();},2000);
        }catch(ActivityNotFoundException|SecurityException e){record("Lỗi: "+e.getClass().getSimpleName());}
    }
    private void record(String text){
        lastOutcome=text;
        if(log.length()>12000)log.delete(0,Math.min(4000,log.length()));
        log.append(android.os.SystemClock.elapsedRealtime()).append(" ").append(text).append('\n');
        update();
    }
    private void update(){
        if(status==null||root==null)return;
        boolean current=isInMultiWindowMode();
        everMulti|=current;
        status.setText("V29 NATIVE PAIR • "+(current?"MULTI-WINDOW: YES":"MULTI-WINDOW: NO")+
            " • "+root.getWidth()+"×"+root.getHeight()+" px");
        if(history!=null)history.setText(lastOutcome+"\nĐã thấy chia màn: "+(everMulti?"CÓ":"CHƯA"));
    }
    @Override public void onMultiWindowModeChanged(boolean mode,Configuration c){
        super.onMultiWindowModeChanged(mode,c);record("CALLBACK multi-window="+mode);
        if(mode&&controls!=null)controls.setVisibility(View.GONE);
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);update();
    }
    @Override protected void onResume(){super.onResume();if(root!=null)record("onResume multi="+isInMultiWindowMode());}
    @Override protected void onPause(){if(root!=null)record("onPause multi="+isInMultiWindowMode());super.onPause();}
}
