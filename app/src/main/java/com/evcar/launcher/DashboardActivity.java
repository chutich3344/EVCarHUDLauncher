package com.evcar.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.os.*;
import android.provider.Settings;
import android.net.Uri;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** Local, network-isolated dashboard. External web content lives in separate, unprivileged views. */
public final class DashboardActivity extends Activity implements Drive.Watcher {
    private FrameLayout frame;
    private WebView ui;
    private Drive drive;
    private BubblePrefs prefs;
    private BoxPlayer player;
    private SharedPreferences cache;
    private boolean ready, visible;
    private String source, cpu="—", ram="—";
    private long lastInfo;
    private final SplitCoordinator split=new SplitCoordinator(this);
    private QuickWake wake;
    boolean started(){return visible&&!isFinishing()&&!isDestroyed();}
    boolean splitting(){return split.busy();}
    void splitUi(String mode,String id){js("window.splitMode && splitMode("+JSONObject.quote(mode)+","+JSONObject.quote(id)+")");}
    private final Map<String,ComponentName> apps=new HashMap<>();
    private final Map<String,WebView> pages=new LinkedHashMap<>();
    private final Handler main=new Handler(Looper.getMainLooper());
    private static final String LOCAL="file:///android_asset/dashboard.html";
    private final Runnable tick=new Runnable(){public void run(){
        if(!visible)return;
        refresh(); main.postDelayed(this,800);
    }};
    void toast(String text){ Toast.makeText(this,text,Toast.LENGTH_SHORT).show(); }
    void js(String code){ if(ready && !isDestroyed())ui.evaluateJavascript(code,null); }
    private void immersive(){
        getWindow().getDecorView().setSystemUiVisibility(5894);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus); if(focus)immersive();}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();
        frame=new FrameLayout(this); setContentView(frame);
        cache=getSharedPreferences("dashboard",MODE_PRIVATE);
        prefs=new BubblePrefs(this);
        drive=Drive.get(this);wake=new QuickWake(this,drive);
        player=new BoxPlayer(this);
        ui=new WebView(this);
        frame.addView(ui,new FrameLayout.LayoutParams(-1,-1));
        ui.setBackgroundColor(0xff101214);
        WebSettings s=ui.getSettings();
        s.setJavaScriptEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setBlockNetworkLoads(true);
        s.setTextZoom(100);
        ui.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            @Override public void onPageFinished(WebView v,String url){
                if(!LOCAL.equals(url))return;
                ready=true; listApps(); refresh();
                js("window.reflow && reflow()");
            }
        });
        ui.addJavascriptInterface(new Bridge(),"Box");
        ui.loadUrl(LOCAL);
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);wake.cancel();split.reset();js("window.goHome && goHome()");}
    @Override protected void onStart(){
        super.onStart();visible=true;BubbleService.hide(this);
        choose(cache.getString("source","auto"));
        drive.watch(this);drive.listen();
        split.returned();
        if(ready)listApps();
        tick.run();
    }
    @Override protected void onResume(){super.onResume();immersive();ui.onResume();for(WebView w:pages.values())if(w.isShown())w.onResume();wake.resumed();js("window.reflow && reflow()");}
    @Override protected void onStop(){
        visible=false;main.removeCallbacks(tick);drive.unwatch(this);ui.onPause();
        for(WebView w:pages.values()) w.onPause();
        player.background();super.onStop();
    }
    @Override protected void onDestroy(){
        wake.cancel();split.reset();main.removeCallbacksAndMessages(null);player.close();frame.removeAllViews();
        for(WebView w:pages.values())w.destroy();
        pages.clear();ui.removeJavascriptInterface("Box");ui.destroy();super.onDestroy();
    }
    @Override public void onBackPressed(){
        for(WebView w:pages.values())if(w.isShown() && w.hasFocus() && w.canGoBack()){w.goBack();return;}
        if(split.busy()){split.reset();return;}
        if(!ready){super.onBackPressed();return;}
        ui.evaluateJavascript("window.goBack && goBack()",v->{if(!"true".equals(v))moveTaskToBack(true);});
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(ready && (k==87||k==88||k==85||k==126||k==127)){
            if(e.getAction()==0 && e.getRepeatCount()==0)player.button(k);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==QuickWake.ACCESS)wake.result();
        if(request==82 && result==RESULT_OK && data!=null)player.files(data);
    }
    private void listApps(){
        new Thread(()->{
            JSONArray list=new JSONArray();Map<String,ComponentName> names=new HashMap<>();
            try{
                PackageManager pm=getPackageManager();
                Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo r:pm.queryIntentActivities(i,0)){
                    ActivityInfo a=r.activityInfo;
                    if(a==null||!a.exported||getPackageName().equals(a.packageName))continue;
                    ComponentName n=new ComponentName(a.packageName,a.name);
                    String id=n.flattenToString();
                    String label=a.packageName;
                    try { label=String.valueOf(r.loadLabel(pm)); } catch(RuntimeException ignored){}
                    names.put(id,n); list.put(new JSONObject().put("id",id).put("name",label));
                }
            }catch(Exception ignored){}
            main.post(()->{if(isDestroyed())return;apps.clear();apps.putAll(names);js("window.catalog && catalog("+list+")");});
        },"launcher-apps").start();
    }
    private void choose(String mode){
        source=mode;
        boolean auto="auto".equals(mode);
        boolean wz="waze".equals(mode)||auto&&WazeLink.provider(this)!=null;
        boolean gf="gofa".equals(mode)||auto&&!wz&&GofaLink.has(this,GofaLink.HELPER);
        prefs.use(BubblePrefs.WAZE,wz);prefs.use(BubblePrefs.GF,gf);
        if(wz)prefs.set(BubblePrefs.WAZE,true);
        if(gf)prefs.set(BubblePrefs.GF,true);
        drive.sources();
    }
    private void start(Intent i){
        try{if(i==null)toast("Không tìm thấy ứng dụng tương thích");else startActivity(i);}
        catch(RuntimeException e){toast("Box không hỗ trợ thao tác này");}
    }
    private Intent app(String id){
        ComponentName c=apps.get(id);
        return c==null?null:Intent.makeMainActivity(c);
    }
    private void launch(String id,String other){
        wake.cancel();
        Intent first=app(id);
        if(first==null){toast("Chọn lại ứng dụng trên box");listApps();return;}
        if(!other.isEmpty()){split.begin(first,app(other),false);return;}
        split.reset(); BubbleService.show(this,id);start(first.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    @Override public void onMultiWindowModeChanged(boolean value,Configuration c){
        super.onMultiWindowModeChanged(value,c);split.changed();
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);split.changed();
    }
    private void command(String k,String a,String b){
        if(isDestroyed())return;
        switch(k){
            case "launch":launch(a,b);break;
            case "classic":start(new Intent(this,MainActivity.class));break;
            case "source":cache.edit().putString("source",a).apply();choose(a);break;
            case "waze":
                if(!prefs.using(BubblePrefs.WAZE)){cache.edit().putString("source","waze").apply();choose("waze");}
                wake.request();break;
            case "widgets":wake.cancel();split.begin(app(a),null,true);break;
            case "retry":split.retry();break;
            case "panelBack":split.reset();break;
            case "replace":wake.cancel();split.reset();split.begin(app(a),null,true);break;
            case "gps":
                if(Drive.allowed(this))start(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                else if(cache.getBoolean("asked",false)&&!shouldShowRequestPermissionRationale(android.Manifest.permission.ACCESS_FINE_LOCATION))
                    start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
                else {cache.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},21);}
                break;
            case "overlay":prefs.set(BubblePrefs.OVER,true);start(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));break;
            case "bubbles":prefs.set(BubblePrefs.OVER,!prefs.on(BubblePrefs.OVER));break;
            case "auto":prefs.set(BubblePrefs.AUTO,!prefs.on(BubblePrefs.AUTO));break;
            case "android":start(new Intent(Settings.ACTION_SETTINGS));break;
            case "home":start(new Intent(Settings.ACTION_HOME_SETTINGS));break;
            case "media":player.control(a,b);break;
            case "refresh":WebView w=pages.get(a);if(w!=null)w.reload();break;
            case "goBack":WebView back=pages.get(a);if(back!=null&&back.canGoBack())back.goBack();break;
        }
        refresh();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);drive.listen();refresh();}
    public final class Bridge{
        @JavascriptInterface public String restore(){return cache.getString("ui","{}");}
        @JavascriptInterface public void save(String data){if(data.length()<12000)cache.edit().putString("ui",data).apply();}
        @JavascriptInterface public void send(String k,String a,String b){main.post(()->command(k,a,b));}
        @JavascriptInterface public void panes(String data){main.post(()->place(data));}
    }
    private String site(String id){
        switch(id){
            case "webgm":return "https://www.google.com/maps?hl=vi";
            case "webyt":return "https://m.youtube.com/";
            case "webevc":return "https://www.google.com/maps/search/tr%E1%BA%A1m+s%E1%BA%A1c+xe+%C4%91i%E1%BB%87n/?hl=vi";
            case "web3d":return "https://earth.google.com/web/";
            default:return null;
        }
    }
    private void loading(String id, String label){
        js("window.pageLabel && pageLabel("+JSONObject.quote(id)+","+JSONObject.quote(label)+")");
    }
    private WebView page(String id){
        WebView w=new WebView(this);WebSettings s=w.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setGeolocationEnabled(true);
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback cb){
                String h=Uri.parse(origin).getHost();
                if(!Drive.allowed(DashboardActivity.this)||!"www.google.com".equals(h)||!visible){
                    cb.invoke(origin,false,false);return;
                }
                new AlertDialog.Builder(DashboardActivity.this).setMessage("Cho phép Google Maps Web dùng vị trí lần này?")
                    .setPositiveButton("Cho phép",(d,n)->cb.invoke(origin,true,false))
                    .setNegativeButton("Để sau",(d,n)->cb.invoke(origin,false,false))
                    .setOnCancelListener(d->cb.invoke(origin,false,false)).show();
            }
        });
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                return !"https".equalsIgnoreCase(r.getUrl().getScheme());
            }
            boolean failed;
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){
                failed=false;loading(id,"Đang tải…");
                v.postDelayed(()->{if(!failed && pages.get(id)==v && v.getProgress()<100)loading(id,"Tải chậm · thử ↻");},15000);
            }
            @Override public void onPageCommitVisible(WebView v,String url){
                if(!failed)loading(id,"");
                android.util.Log.i("BoxPage",id+" visible");
            }
            @Override public void onPageFinished(WebView v,String url){
                if(!failed)loading(id,"");
                android.util.Log.i("BoxPage",id+" loaded "+v.getProgress());
                if("webyt".equals(id)&&"m.youtube.com".equals(Uri.parse(url).getHost()))player.attach(v);
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                if(r.isForMainFrame()){ failed=true;loading(id,"Lỗi mạng · thử ↻");android.util.Log.w("BoxPage",id+" net "+e.getErrorCode());}
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse response){
                if(r.isForMainFrame()){failed=true;loading(id,"HTTP "+response.getStatusCode()+" · ↻");android.util.Log.w("BoxPage",id+" HTTP "+response.getStatusCode());}
            }
        });
        w.setBackgroundColor(0xff171c22);frame.addView(w,new FrameLayout.LayoutParams(1,1));w.post(()->{if(pages.get(id)==w)w.loadUrl(site(id));});return w;
    }
    private void place(String data){
        if(isDestroyed())return;
        try{
            JSONArray boxes=new JSONArray(data);Set<String> active=new HashSet<>();
            for(int i=0;i<Math.min(2,boxes.length());i++){
                JSONObject o=boxes.getJSONObject(i);String id=o.getString("id");
                if(site(id)==null||!active.add(id))continue;
                WebView w=pages.get(id);
                if(w==null){w=page(id);pages.put(id,w);}
                int width=ui.getWidth(),height=ui.getHeight();
                int x=Math.max(0,(int)Math.round(width*o.getDouble("x"))),y=Math.max(0,(int)Math.round(height*o.getDouble("y")));
                int dx=Math.min(width-x,(int)Math.round(width*o.getDouble("w"))),dy=Math.min(height-y,(int)Math.round(height*o.getDouble("h")));
                FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(1,dx),Math.max(1,dy));
                p.leftMargin=x;p.topMargin=y;w.setLayoutParams(p);
                if(w.getVisibility()!=View.VISIBLE){w.setVisibility(View.VISIBLE);w.onResume();}
            }
            for(String key:new ArrayList<>(pages.keySet())){
                if(active.contains(key))continue;
                WebView w=pages.get(key);
                if(w.getVisibility()==View.VISIBLE){w.setVisibility(View.INVISIBLE);w.onPause();}
                if(pages.size()>2){pages.remove(key);frame.removeView(w);w.destroy();}
            }
        }catch(Exception e){android.util.Log.w("Dashboard","panes",e);}
    }
    WebView youtube(){return pages.get("webyt");}
    @Override public void onDrive(){if(visible && ready)main.post(this::refresh);}
    private void memory(){
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(info);
        ram=String.format(Locale.US,"%.1f/%.1f GB",(info.totalMem-info.availMem)/1073741824d,info.totalMem/1073741824d);
        new Thread(()->{
            String reading="—";
            for(int i=0;i<16;i++){
                String p="/sys/class/thermal/thermal_zone"+i+"/";
                try(BufferedReader type=new BufferedReader(new FileReader(p+"type"));BufferedReader val=new BufferedReader(new FileReader(p+"temp"))){
                    if(!type.readLine().toLowerCase(Locale.US).matches(".*(cpu|soc|ap-therm).*"))continue;
                    float t=Float.parseFloat(val.readLine());if(t>500)t/=1000;
                    if(t>0&&t<150){reading=String.format(Locale.US,"%.1f",t);break;}
                }catch(Exception ignored){}
            }
            final String value=reading;main.post(()->cpu=value);
        },"thermal").start();
    }
    private long lastRefresh;
    private void refresh(){
        if(!visible||!ready)return;
        long now=SystemClock.elapsedRealtime();if(now-lastRefresh<150)return;lastRefresh=now;
        if(lastInfo==0||now-lastInfo>10000){lastInfo=now;memory();}
        try{
            JSONObject o=new JSONObject().put("cpu",cpu).put("ram",ram).put("os",Build.VERSION.RELEASE)
                .put("gps",Drive.allowed(this)).put("coords",drive.at()==null?"":drive.at())
                .put("overlay",BubbleService.allowed(this)).put("bubbles",prefs.on(BubblePrefs.OVER)).put("auto",prefs.on(BubblePrefs.AUTO));
            WazeLink w=drive.waze;
            boolean live=w.state==WazeLink.LIVE && w.current();
            boolean gf=drive.gofa.state==GofaLink.LIVE&&prefs.using(BubblePrefs.GF);
            o.put("waze",w.state).put("gf",drive.gofa.state).put("src",live?"Waze":gf?"GOFA":"GPS")
                .put("speed",drive.speed()).put("limit",live||gf?drive.limit():0).put("over",live&&w.over);
            if(live){
                WazeLink.Route r=w.route;
                if(r!=null){
                    String[] turns=getResources().getStringArray(R.array.turns);
                    JSONArray lanes=new JSONArray();
                    for(int[] lane:r.lanes)lanes.put(new JSONArray().put(lane[0]).put(lane[1]));
                    o.put("turn",r.turn>0&&r.turn<turns.length?turns[r.turn]:"").put("meters",r.meters).put("street",r.street).put("eta",r.clock).put("lanes",lanes);
                }
                if(w.zone!=null)o.put("zone",w.zone.left).put("advise",w.zone.advise);
                WazeLink.Sign sign=null;
                for(WazeLink.Sign s:w.signs)if(sign==null||s.meters>=0&&(sign.meters<0||s.meters<sign.meters))sign=s;
                if(sign!=null)o.put("title",sign.type==8&&sign.value>0?getString(R.string.sign_max,sign.value):SignIcon.name(this,sign.type)).put("sign",sign.type).put("distance",sign.meters);
            }else if(gf&&!drive.gofa.lines.isEmpty())o.put("title",drive.gofa.lines.get(0));
            Drive.Air a=drive.air;
            if(a!=null){
                JSONArray days=new JSONArray();JSONObject d=a.daily;
                if(d!=null)for(int i=0;i<d.getJSONArray("time").length();i++){
                    days.put(new JSONObject().put("day",d.getJSONArray("time").getString(i)).put("low",Math.round(d.getJSONArray("temperature_2m_min").optDouble(i))).put("high",Math.round(d.getJSONArray("temperature_2m_max").optDouble(i)))
                    .put("rain",d.getJSONArray("precipitation_probability_max").optInt(i,-1)).put("desc",getString(Drive.sky(d.getJSONArray("weather_code").optInt(i,-1)))));
                }
                o.put("weather",new JSONObject().put("temp",a.temp).put("desc",getString(Drive.sky(a.code))).put("hum",a.humidity).put("wind",a.wind).put("aqi",a.aqi).put("days",days));
            }
            o.put("media",player.snapshot());js("window.updateBox && updateBox("+o+")");
        }catch(Exception e){android.util.Log.w("Dashboard","refresh",e);}
    }
}
