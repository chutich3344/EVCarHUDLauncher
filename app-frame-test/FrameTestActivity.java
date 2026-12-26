package com.evcar.launcher.frametest;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.widget.*;
import java.util.*;

public class FrameTestActivity extends Activity {
    private final List<Item> items = new ArrayList<>();
    private final ArrayList<Spinner> pickers = new ArrayList<>();
    private LinearLayout root, picks;
    private TextView report, ratioLabel;
    private int count = 2, ratio = 50;
    private StringBuilder log = new StringBuilder();
    private static final int FREEFORM = 5;
    private static class Item {
        final String label; final ComponentName component;
        Item(String l, ComponentName c) { label=l; component=c; }
        public String toString(){ return label; }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        count = getPreferences(0).getInt("count",2);
        ratio = getPreferences(0).getInt("ratio",50);
        loadApps();
        ScrollView sv=new ScrollView(this);
        root=new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(20),dp(16),dp(20),dp(20)); root.setBackgroundColor(0xff101820);
        sv.addView(root); setContentView(sv);
        TextView title=text("EVLauncher • Frame Test 0.6.21",24); root.addView(title);
        root.addView(text("Carlinkit S2P | Không cần Shizuku, ADB hoặc Developer Mode. Chỉ thử khi xe đỗ.",15));
        root.addView(text(device(),14));
        LinearLayout modes=row();
        button(modes,"2 khung",()->changeCount(2)); button(modes,"3 khung",()->changeCount(3)); root.addView(modes);
        picks=new LinearLayout(this); picks.setOrientation(1); root.addView(picks); fillPickers();
        ratioLabel=text("",16); root.addView(ratioLabel);
        SeekBar seek=new SeekBar(this); seek.setMax(40); seek.setProgress(ratio-30); root.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean from){ ratio=30+p; showRatio(); }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){save();}
        }); showRatio();
        LinearLayout one=row(); button(one,"Thử khung 1",()->launch(false)); button(one,"Thử tất cả khung",()->launch(true)); root.addView(one);
        root.addView(text("Android có thể mở toàn màn hình hoặc từ chối. Kiểm tra bằng mắt: ứng dụng nằm đúng khung, có cảm ứng và không che khung khác. Đây là cửa sổ hệ thống, không phải nhúng thật.",14));
        LinearLayout observed=row(); button(observed,"Đúng khung",()->note("Quan sát: đúng khung")); button(observed,"Toàn màn hình",()->note("Quan sát: toàn màn hình")); button(observed,"Lỗi / không mở",()->note("Quan sát: lỗi hoặc không mở")); root.addView(observed);
        LinearLayout more=row(); button(more,"Sao chép báo cáo",()->copy()); button(more,"Xóa log",()->{log.setLength(0);persist();}); root.addView(more);
        report=text("",13); root.addView(report);
        log.append(getPreferences(0).getString("log","")); render();
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size){ TextView t=new TextView(this); t.setText(value); t.setTextColor(Color.WHITE); t.setTextSize(size); t.setPadding(0,dp(8),0,dp(8)); return t;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this); r.setOrientation(0); r.setGravity(Gravity.CENTER_VERTICAL); return r;}
    private void button(LinearLayout r,String label,Runnable run){Button b=new Button(this); b.setText(label); b.setAllCaps(false); r.addView(b,new LinearLayout.LayoutParams(0,dp(56),1)); b.setOnClickListener(v->run.run());}
    private void loadApps(){
        Intent q=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        items.add(new Item("— Chọn ứng dụng —",null));
        List<Item> visible=new ArrayList<>();
        for(ResolveInfo ri:getPackageManager().queryIntentActivities(q,0)){
            if(ri.activityInfo.packageName.equals(getPackageName()))continue;
            visible.add(new Item(ri.loadLabel(getPackageManager()).toString(),new ComponentName(ri.activityInfo.packageName,ri.activityInfo.name)));
        }
        Collections.sort(visible,(a,b)->a.label.compareToIgnoreCase(b.label)); items.addAll(visible);
    }
    private void fillPickers(){
        picks.removeAllViews(); pickers.clear();
        for(int i=0;i<count;i++){
            LinearLayout r=row(); r.addView(text("Khung "+(i+1)+"   ",16)); Spinner s=new Spinner(this);
            ArrayAdapter<Item> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,items); a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); s.setAdapter(a);
            String saved=getPreferences(0).getString("app"+i,"");
            for(int j=1;j<items.size();j++)if(items.get(j).component.flattenToString().equals(saved)){s.setSelection(j);break;}
            r.addView(s,new LinearLayout.LayoutParams(0,dp(48),1)); picks.addView(r); pickers.add(s);
        }
    }
    private void changeCount(int n){save();count=n;fillPickers();showRatio();save();}
    private void showRatio(){ratioLabel.setText(count==2?"Tỷ lệ: "+ratio+" / "+(100-ratio)+"%":"Khung 1: "+ratio+"% | Khung 2 và 3 chia phần còn lại");}
    private void save(){android.content.SharedPreferences.Editor e=getPreferences(0).edit().putInt("count",count).putInt("ratio",ratio);for(int j=0;j<pickers.size();j++){Item i=(Item)pickers.get(j).getSelectedItem();e.putString("app"+j,i.component==null?"":i.component.flattenToString());} e.apply();}
    private Rect screen(){DisplayMetrics m=new DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(m);Rect r=new Rect();getWindow().getDecorView().getWindowVisibleDisplayFrame(r);if(r.width()<m.widthPixels/2||r.height()<m.heightPixels/2)return new Rect(0,0,m.widthPixels,m.heightPixels);return r;}
    private Rect bounds(int i){Rect s=screen();int cut=s.left+s.width()*ratio/100; if(i==0)return new Rect(s.left,s.top,cut,s.bottom);if(count==2)return new Rect(cut,s.top,s.right,s.bottom);int mid=s.centerY();return new Rect(cut,i==1?s.top:mid,s.right,i==1?mid:s.bottom);}
    private String setting(String key){try{return String.valueOf(Settings.Global.getString(getContentResolver(),key));}catch(RuntimeException e){return "không đọc được";}}
    private String device(){PackageManager p=getPackageManager();return "Model: "+Build.MANUFACTURER+" "+Build.MODEL+" | "+Build.DEVICE+"\nAndroid "+Build.VERSION.RELEASE+" / API "+Build.VERSION.SDK_INT+"\nBuild: "+Build.DISPLAY+"\nFreeform feature: "+p.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)+" | Secondary displays: "+p.hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS)+"\nfreeform setting: "+setting("enable_freeform_support")+" | dev options: "+setting("development_settings_enabled");}
    private void launch(boolean all){
        save(); int n=all?count:1; Set<ComponentName> used=new HashSet<>();
        for(int j=0;j<n;j++){Item i=(Item)pickers.get(j).getSelectedItem();if(i.component==null||!used.add(i.component)){note("Chọn đủ ứng dụng khác nhau trước khi thử.");return;}}
        final long now=System.currentTimeMillis();
        for(int j=0;j<n;j++){
            Item i=(Item)pickers.get(j).getSelectedItem(); Rect r=bounds(j);
            try{
                Bundle o=ActivityOptions.makeBasic().setLaunchBounds(r).toBundle();
                // Best-effort vendor/AOSP windowing hint; this is not a privileged operation.
                o.putInt("android.activity.windowingMode",FREEFORM);
                Intent in=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(i.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                startActivity(in,o); note("Yêu cầu mở "+i.label+" @ "+r.toShortString()+"; Android nhận lệnh (chưa xác nhận vị trí)");
            }catch(RuntimeException ex){note("Không mở được "+i.label+": "+ex.getClass().getSimpleName()+" "+ex.getMessage());}
        }
        note("Đợt thử "+new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date(now)));
    }
    private void note(String s){log.append(s).append('\n');persist();}
    private void persist(){if(log.length()>12000)log.delete(0,log.length()-12000);getPreferences(0).edit().putString("log",log.toString()).apply();render();}
    private void render(){report.setText(log.length()==0?"Chưa có kết quả.":log.toString());}
    private void copy(){String data=device()+"\n"+log;((ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Frame Test",data));Toast.makeText(this,"Đã sao chép báo cáo",Toast.LENGTH_SHORT).show();}
}