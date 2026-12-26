package com.evcar.launcher.frametest.v22;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.app.Presentation;
import android.content.*;
import android.content.pm.*;
import android.graphics.SurfaceTexture;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class VirtualFrameActivity extends Activity implements TextureView.SurfaceTextureListener {
    private final List<Item> items=new ArrayList<>();
    private TextureView preview;
    private TextView report,status;
    private Spinner picker;
    private CheckBox publicMode;
    private Surface surface;
    private VirtualDisplay display;
    private Presentation presentation;
    private View ownedContent;
    private final StringBuilder log=new StringBuilder();
    private int touchCount;
    private boolean externalRequested;
    private static class Item { final String label; final ComponentName component;
        Item(String l,ComponentName c){label=l;component=c;} public String toString(){return label;}
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        log.append(getPreferences(0).getString("log",""));
        loadApps();
        LinearLayout root=new LinearLayout(this);root.setOrientation(0);root.setPadding(dp(12),dp(12),dp(12),dp(12));root.setBackgroundColor(0xff101b28);
        ScrollView scroll=new ScrollView(this);LinearLayout controls=new LinearLayout(this);controls.setOrientation(1);controls.setPadding(0,0,dp(12),0);scroll.addView(controls);
        root.addView(scroll,new LinearLayout.LayoutParams(0,-1,1.08f));
        LinearLayout right=new LinearLayout(this);right.setOrientation(1);
        root.addView(right,new LinearLayout.LayoutParams(0,-1,1.5f));
        controls.addView(text("EVLauncher 0.6.22-test",21));
        controls.addView(text("VirtualDisplay • chỉ thử khi xe đỗ",14));
        controls.addView(text(device(),13));
        publicMode=new CheckBox(this);publicMode.setText("Public display (chỉ nội dung riêng)");publicMode.setChecked(true);controls.addView(publicMode);
        add(controls,"1. Tạo màn hình ảo",()->createDisplay());
        add(controls,"2. Thử khung nội bộ (Presentation)",()->showOwn());
        add(controls,"3. Thử Activity nội bộ",()->launchOwn());
        picker=new Spinner(this);ArrayAdapter<Item> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,items);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);picker.setAdapter(adapter);controls.addView(picker);
        add(controls,"4. Thử app đã chọn",()->launchExternal());
        add(controls,"Giải phóng màn hình ảo",()->releaseDisplay(true));
        add(controls,"Ghi nhận: app hiển thị trong khung",()->note("QUAN SÁT: app hiển thị trong khung (người dùng xác nhận)"));
        add(controls,"Ghi nhận: đen/toàn màn hình/lỗi",()->note("QUAN SÁT: đen/toàn màn hình/lỗi"));
        add(controls,"Sao chép toàn bộ báo cáo",()->copy());
        add(controls,"Xóa log",()->{log.setLength(0);persist();});
        status=text("Khung chưa tạo",16);right.addView(status);
        preview=new TextureView(this);preview.setSurfaceTextureListener(this);preview.setOpaque(true);right.addView(preview,new LinearLayout.LayoutParams(-1,0,3));
        preview.setOnTouchListener((v,e)->{
            if(ownedContent!=null&&presentation!=null&&!externalRequested){
                MotionEvent copy=MotionEvent.obtain(e);
                float sx=ownedContent.getWidth()/(float)Math.max(1,preview.getWidth()),sy=ownedContent.getHeight()/(float)Math.max(1,preview.getHeight());
                android.graphics.Matrix matrix=new android.graphics.Matrix();matrix.setScale(sx,sy);copy.transform(matrix);
                ownedContent.dispatchTouchEvent(copy);copy.recycle();
            }
            if(e.getActionMasked()==MotionEvent.ACTION_UP){touchCount++;status.setText("Chạm host #"+touchCount+" @ "+Math.round(e.getX())+","+Math.round(e.getY())+(ownedContent!=null&&!externalRequested?" | chuyển vào View nội bộ":" | không được tiêm vào app khác"));}
            return true;
        });
        ScrollView logs=new ScrollView(this);report=text("",13);logs.addView(report);right.addView(logs,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);render();
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(0xffeaf2ff);t.setTextSize(size);t.setPadding(0,dp(3),0,dp(3));return t;}
    private void add(LinearLayout parent,String label,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(13);parent.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));b.setOnClickListener(v->r.run());}
    private String device(){PackageManager p=getPackageManager();return Build.MANUFACTURER+" "+Build.MODEL+" / "+Build.DEVICE+"\nAndroid "+Build.VERSION.RELEASE+" / API "+Build.VERSION.SDK_INT+"\nBuild "+Build.DISPLAY+"\nSecondary displays: "+p.hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS)+"\nFreeform: "+p.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)+"\nINJECT_EVENTS: "+(checkSelfPermission("android.permission.INJECT_EVENTS")==PackageManager.PERMISSION_GRANTED?"GRANTED":"không có quyền");}
    private void loadApps(){
        items.add(new Item("— Chọn ứng dụng —",null));
        List<Item> found=new ArrayList<>();
        for(ResolveInfo r:getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
            if(r.activityInfo.packageName.equals(getPackageName()))continue;
            found.add(new Item(r.loadLabel(getPackageManager()).toString(),new ComponentName(r.activityInfo.packageName,r.activityInfo.name)));
        }
        Collections.sort(found,(a,b)->a.label.compareToIgnoreCase(b.label));items.addAll(found);
    }
    private void createDisplay(){
        if(surface==null||!surface.isValid()||preview.getWidth()<2||preview.getHeight()<2){note("Surface chưa sẵn sàng");return;}
        releaseDisplay(false);
        try{
            int w=preview.getWidth(),h=preview.getHeight();
            int flags=DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
            if(publicMode.isChecked())flags|=DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC;
            SurfaceTexture texture=preview.getSurfaceTexture();if(texture!=null)texture.setDefaultBufferSize(w,h);
            display=((DisplayManager)getSystemService(DISPLAY_SERVICE)).createVirtualDisplay("EVLauncher Test Frame",w,h,getResources().getDisplayMetrics().densityDpi,surface,flags);
            if(display==null){note("CREATE FAIL: null");return;}
            status.setText("Display #"+display.getDisplay().getDisplayId()+" • "+w+"×"+h);
            note("CREATE OK: id="+display.getDisplay().getDisplayId()+" flags="+flags+" "+w+"x"+h);
        }catch(SecurityException e){note("CREATE DENIED: "+e.getMessage());}catch(RuntimeException e){note("CREATE FAIL: "+e);}
    }
    private boolean ready(){if(display!=null&&display.getDisplay()!=null&&display.getDisplay().isValid())return true;note("Cần tạo màn hình ảo trước");return false;}
    private void showOwn(){
        if(!ready())return;
        closePresentation();externalRequested=false;
        try{
            presentation=new Presentation(this,display.getDisplay());
            LinearLayout box=new LinearLayout(presentation.getContext());box.setOrientation(1);box.setGravity(Gravity.CENTER);box.setBackgroundColor(0xff194e3e);
            TextView label=new TextView(presentation.getContext());label.setText("KHUNG NỘI BỘ\nDisplay #"+display.getDisplay().getDisplayId()+"\nChạm nút để kiểm tra View");label.setTextColor(0xffffffff);label.setTextSize(18);label.setGravity(Gravity.CENTER);box.addView(label);
            Button hit=new Button(presentation.getContext());hit.setText("BẤM THỬ");final int[] counter={0};hit.setOnClickListener(v->{hit.setText("ĐÃ BẤM "+(++counter[0]));note("OWN_VIEW TOUCH OK "+counter[0]);});box.addView(hit);
            presentation.setContentView(box);presentation.show();
            // Layout decor receives host touch using a same-process dispatch only.
            ownedContent=presentation.getWindow().getDecorView();
            note("PRESENTATION SHOW requested; xác nhận hình trong khung bằng mắt");
        }catch(RuntimeException e){closePresentation();note("PRESENTATION FAIL: "+e);}
    }
    private void launchOwn(){
        if(!ready())return;
        Intent i=new Intent(this,ProbeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        startOnDisplay(i,"Activity nội bộ",false);
    }
    private void launchExternal(){
        if(!ready())return;Item item=(Item)picker.getSelectedItem();if(item==null||item.component==null){note("Chọn app trước");return;}
        Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(item.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        startOnDisplay(i,item.label,true);
    }
    private void startOnDisplay(Intent i,String label,boolean external){
        int id=display.getDisplay().getDisplayId();
        try{
            if(Build.VERSION.SDK_INT>=29){
                ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
                boolean allowed=am.isActivityStartAllowedOnDisplay(this,id,i);
                note("CHECK "+label+" display="+id+" allowed="+allowed);
                if(!allowed){note("LAUNCH DENIED: Android không cho mở activity trên display này");return;}
            }
            closePresentation();externalRequested=external;
            startActivity(i,ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle());
            note("LAUNCH REQUEST OK "+label+" display="+id+" (chưa xác nhận hình/vị trí)");
        }catch(SecurityException e){note("LAUNCH DENIED: "+e.getMessage());}catch(RuntimeException e){note("LAUNCH FAIL: "+e);}
    }
    private void closePresentation(){ownedContent=null;if(presentation!=null){try{presentation.dismiss();}catch(RuntimeException ignored){}presentation=null;}}
    private void releaseDisplay(boolean logIt){closePresentation();externalRequested=false;if(display!=null){display.release();display=null;}if(status!=null)status.setText("Khung chưa tạo");if(logIt)note("RELEASE OK");}
    @Override public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){surface=new Surface(t);}
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){if(display!=null&&w>0&&h>0){try{t.setDefaultBufferSize(w,h);display.resize(w,h,getResources().getDisplayMetrics().densityDpi);note("RESIZE "+w+"x"+h);}catch(RuntimeException e){note("RESIZE FAIL "+e);}}}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t){releaseDisplay(false);if(surface!=null){surface.release();surface=null;}return true;}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t){}
    @Override protected void onDestroy(){releaseDisplay(false);if(surface!=null){surface.release();surface=null;}super.onDestroy();}
    private void note(String s){log.append(android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())).append(" ").append(s).append('\n');persist();}
    private void persist(){if(log.length()>18000)log.delete(0,log.length()-18000);getPreferences(0).edit().putString("log",log.toString()).apply();render();}
    private void render(){if(report!=null)report.setText(log.length()==0?"Chưa có kết quả":log.toString());}
    private void copy(){((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("VD test",device()+"\n"+log));Toast.makeText(this,"Đã sao chép báo cáo",Toast.LENGTH_SHORT).show();}
}
