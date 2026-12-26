package com.evcar.windowprobe;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;
import java.util.*;

public final class ProbeActivity extends Activity {
    private static final String ACTION = "com.android.intent.ext.main.split.two.screen";
    private static final String OEM = "com.android.launcher3";
    private static final String PREF = "probe";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<String> packages = new ArrayList<>(), names = new ArrayList<>();
    private Spinner left, right;
    private TextView report, window;
    private WebView web;
    private String diagnostics = "", lastWindow = "", events = "";
    private static final int BG = 0xff10171c, CARD = 0xff1c2a31, INK = 0xffe8f0f2, ACCENT = 0xff46c49f;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private android.content.SharedPreferences prefs() { return getSharedPreferences(PREF, MODE_PRIVATE); }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        events = prefs().getString("events", "");
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(12),dp(8),dp(12),dp(12)); col.setBackgroundColor(BG);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.addView(col);
        setContentView(scroll);
        TextView title = label("EV WINDOW PROBE • V34", 22); title.setTextColor(ACCENT); col.addView(title);
        window = label("", 15); col.addView(window);
        web = new WebView(this);
        web.setBackgroundColor(CARD); web.getSettings().setJavaScriptEnabled(true);
        web.loadDataWithBaseURL(null, "<!doctype html><html><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><body style=\"margin:0;background:#1c2a31;color:white;font:16px sans-serif;display:flex;align-items:center;justify-content:center;height:100vh\"><button style=\"font-size:17px;padding:12px;border-radius:8px;background:#46c49f;color:#071711;border:0\" onclick=\"this.textContent='WEB chạm: '+(++n)\">WEB chạm: 0</button><script>let n=0</script></body></html>", "text/html", "UTF-8", null);
        col.addView(web, new LinearLayout.LayoutParams(-1,dp(68)));
        col.addView(label("Chọn cặp ứng dụng zin",17));
        listApps();
        left = selector(col,"Ô trái"); right = selector(col,"Ô phải");
        restore(left, "left", getPackageName());
        restore(right, "right", packages.contains("com.google.android.apps.maps") ? "com.google.android.apps.maps" : packages.size()>1 ? packages.get(1) : getPackageName());
        LinearLayout warm = row(col);
        action(warm,"1. Mở trái",()->warm(left)); action(warm,"2. Mở phải",()->warm(right));
        col.addView(label("Sau mỗi lần mở, quay lại EV Window Probe. Không force-stop app. Thử khi xe đứng yên / trên DHU.",13));
        LinearLayout send = row(col);
        action(send,"3. Gọi split zin",this::applyPair); action(send,"Đọc lại",()->{scan();recordWindow("manual");render();});
        LinearLayout tools = row(col);
        action(tools,"Sao chép báo cáo",()->{
            ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("EV Window Probe V34",diagnostics+"\n--- EVENTS ---\n"+events));
            Toast.makeText(this,"Đã sao chép báo cáo",Toast.LENGTH_SHORT).show();
        });
        action(tools,"Xóa log",()->{events="";prefs().edit().remove("events").apply();render();});
        report = label("",12); report.setTextIsSelectable(true); report.setTypeface(android.graphics.Typeface.MONOSPACE); col.addView(report);
        scan(); recordWindow("created"); render();
    }
    private TextView label(String s,int size) { TextView t = new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(INK);t.setPadding(dp(4),dp(6),dp(4),dp(6));return t; }
    private LinearLayout row(LinearLayout parent) { LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);parent.addView(r);return r; }
    private void action(LinearLayout row,String name,Runnable run) {
        Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextSize(14);b.setOnClickListener(v->run.run());row.addView(b,new LinearLayout.LayoutParams(0,dp(50),1));
    }
    private void listApps() {
        packages.add(getPackageName()); names.add("EV Probe (WEB demo)");
        List<ResolveInfo> apps=new ArrayList<>(getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0));
        apps.sort(Comparator.comparing(a->a.loadLabel(getPackageManager()).toString(),String.CASE_INSENSITIVE_ORDER));
        for (ResolveInfo a:apps) {
            String p=a.activityInfo.packageName;
            if (packages.contains(p)||p.startsWith("com.evcar.launcher.test.")||p.startsWith("com.evcar.launcher.surfaceguest."))continue;
            packages.add(p);names.add(a.loadLabel(getPackageManager()).toString()+" • "+p);
        }
    }
    private Spinner selector(LinearLayout col,String title) {
        col.addView(label(title,14)); Spinner s=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);col.addView(s,new LinearLayout.LayoutParams(-1,dp(43)));
        s.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> v,View item,int i,long id){if(left!=null&&right!=null)savePair();}
            @Override public void onNothingSelected(AdapterView<?> v){}
        });
        return s;
    }
    private void restore(Spinner s,String key,String fallback) {int i=packages.indexOf(prefs().getString(key,fallback));s.setSelection(Math.max(0,i));}
    private String selected(Spinner s){return packages.get(Math.max(0,s.getSelectedItemPosition()));}
    private void savePair(){prefs().edit().putString("left",selected(left)).putString("right",selected(right)).apply();}
    private void warm(Spinner s){
        savePair();String pkg=selected(s);
        if(pkg.equals(getPackageName())){event("WEB probe task đã mở");return;}
        Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
        if(i==null){event("Không tìm thấy launcher activity: "+pkg);return;}
        try{startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));event("Yêu cầu mở "+pkg+"; chưa xác nhận task");}
        catch(RuntimeException e){event("Lỗi mở: "+e.getClass().getSimpleName());}
    }
    private String homePackage() {
        ResolveInfo h=getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
        return h==null||h.activityInfo==null?"(unknown)":h.activityInfo.packageName;
    }
    private boolean queued;
    private void applyPair(){
        if(queued)return;savePair();String l=selected(left),r=selected(right);
        if(l.equals(r)){event("Chọn hai package khác nhau.");return;}
        if(!OEM.equals(homePackage())){event("HOME không phải Launcher3; không đổi HOME, không thử broadcast.");return;}
        new android.app.AlertDialog.Builder(this).setTitle("Thử chia màn zin")
           .setMessage("Đã mở cả hai app rồi quay lại chưa? Test sẽ về HOME zin rồi gửi yêu cầu. Không sửa tỷ lệ, hệ thống hay quyền.")
           .setNegativeButton("Hủy",null).setPositiveButton("Gửi thử",(d,w)->{
            queued=true;
            try{
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                event("Yêu cầu về HOME; chờ 2,2 giây.");
            }catch(RuntimeException e){queued=false;event("HOME lỗi: "+e.getClass().getSimpleName());return;}
            handler.postDelayed(()->{
                queued=false;
                if(isDestroyed()){return;}
                Intent i=new Intent(ACTION).setPackage(OEM);
                i.putExtra("setting_key_split_screen_l",l); i.putExtra("setting_key_split_screen_r",r);
                try{sendBroadcast(i);event("BROADCAST SENT "+l+" | "+r+" (KHÔNG xác nhận chia thành công)");}
                catch(RuntimeException e){event("BROADCAST lỗi: "+e.getClass().getSimpleName());}
            },2200);
        }).show();
    }
    private String permission(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED?"GRANTED":"DENIED";}
    private String global(String k){
        try{return String.valueOf(Settings.Global.getString(getContentResolver(),k));}catch(RuntimeException e){return "unavailable";}
    }
    private static boolean relevant(String n) {
        String x=n.toLowerCase(Locale.ROOT);
        return x.contains("split")||x.contains("window")||x.contains("task")||x.contains("embed")||x.contains("freeform")||x.contains("display");
    }
    private void scan(){
        PackageManager pm=getPackageManager();StringBuilder b=new StringBuilder();
        b.append("DEVICE ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\nOS ").append(Build.VERSION.RELEASE).append(" SDK ").append(Build.VERSION.SDK_INT).append("\nBUILD ").append(Build.DISPLAY).append("\nHOME ").append(homePackage()).append("\n");
        for(String f:new String[]{"android.software.freeform_window_management","android.software.picture_in_picture","android.software.activities_on_secondary_displays"})
          b.append(f).append(": ").append(pm.hasSystemFeature(f)).append("\n");
        b.append("enable_freeform_support=").append(global("enable_freeform_support")).append("\nforce_resizable_activities=").append(global("force_resizable_activities")).append("\n");
        for(String p:new String[]{"MANAGE_ACTIVITY_TASKS","INJECT_EVENTS","ADD_TRUSTED_DISPLAY","WRITE_SECURE_SETTINGS","INTERNAL_SYSTEM_WINDOW","CAPTURE_VIDEO_OUTPUT"})
          b.append(p).append(": ").append(permission("android.permission."+p)).append("\n");
        List<ResolveInfo> rs=pm.queryBroadcastReceivers(new Intent(ACTION).setPackage(OEM),0);
        b.append("Manifest receivers for vendor action: ").append(rs.size()).append(" (dynamic receivers may not be listed)\n");
        for(ResolveInfo a:rs)b.append("  ").append(a.activityInfo.name).append(" exported=").append(a.activityInfo.exported).append(" permission=").append(a.activityInfo.permission).append("\n");
        for(String p:new String[]{OEM,"com.android.systemui"}){
            try{
                PackageInfo pi=pm.getPackageInfo(p,PackageManager.GET_ACTIVITIES|PackageManager.GET_RECEIVERS|PackageManager.GET_SERVICES);
                b.append(p).append(" version=").append(pi.versionName).append("\n");
                if(pi.activities!=null)for(ActivityInfo a:pi.activities)if(a.exported&&relevant(a.name))b.append(" A ").append(a.name).append(" perm=").append(a.permission).append("\n");
                if(pi.receivers!=null)for(ActivityInfo a:pi.receivers)if(a.exported&&relevant(a.name))b.append(" R ").append(a.name).append(" perm=").append(a.permission).append("\n");
                if(pi.services!=null)for(ServiceInfo a:pi.services)if(a.exported&&relevant(a.name))b.append(" S ").append(a.name).append(" perm=").append(a.permission).append("\n");
            }catch(PackageManager.NameNotFoundException e){b.append(p).append(" not visible\n");}
        }
        diagnostics=b.toString();render();
    }
    private void event(String msg){
        events=events+new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date())+" "+msg+"\n";
        if(events.length()>14000)events=events.substring(events.length()-14000);
        prefs().edit().putString("events",events).apply();render();
    }
    private void render(){if(report!=null)report.setText(diagnostics+"\n--- EVENTS ---\n"+events);}
    private void recordWindow(String why){
        if(window==null)return;
        Rect w=getWindowManager().getCurrentWindowMetrics().getBounds(), max=getWindowManager().getMaximumWindowMetrics().getBounds();
        String now="MULTI-WINDOW: "+isInMultiWindowMode()+" • "+w.toShortString()+" / "+max.toShortString();
        window.setText(now);if(!now.equals(lastWindow)){lastWindow=now;event(why+" "+now);}
    }
    @Override protected void onResume(){super.onResume();if(window!=null)recordWindow("resume");}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&window!=null)recordWindow("focus");}
    @Override public void onMultiWindowModeChanged(boolean mode,Configuration c){super.onMultiWindowModeChanged(mode,c);handler.post(()->recordWindow("multiwindow"));}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);handler.post(()->recordWindow("config"));}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(web!=null){web.destroy();web=null;}super.onDestroy();}
}