package com.evcar.launcher;
import android.content.*;
import android.database.Cursor;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.KeyEvent;
import android.webkit.WebView;
import java.util.*;
import java.io.*;
import org.json.*;

final class BoxPlayer {
    private final DashboardActivity host;
    private final MediaSession session;
    private final AudioManager audio;
    private final ArrayList<Uri> tracks=new ArrayList<>();
    private final ArrayList<String> titles=new ArrayList<>();
    private MediaPlayer mp;
    private String keys="",mode="system",webTitle="";
    private int index,webState,pos,len;
    private boolean prepared;
    private final AudioManager.OnAudioFocusChangeListener focus=change->{if(change<0&&mp!=null&&prepared)mp.pause();};
    BoxPlayer(DashboardActivity a){
        host=a;
        audio=(AudioManager)a.getSystemService(Context.AUDIO_SERVICE);
        session=new MediaSession(a,"EVLauncher Dashboard");
        session.setCallback(new MediaSession.Callback(){
            public void onPlay(){control("play","");}
            public void onPause(){control("pause","");}
            public void onSkipToNext(){button(87);}
            public void onSkipToPrevious(){button(88);}
            public void onSeekTo(long t){control("seek",String.valueOf(t));}
        });
        try(BufferedReader in=new BufferedReader(new InputStreamReader(a.getAssets().open("webkeys.js"),"UTF-8"))){
            StringBuilder out=new StringBuilder();String line;
            while((line=in.readLine())!=null)out.append(line).append('\n');
            keys=out.toString();
        }catch(Exception ignored){}
    }
    void button(int k){
        if(k==87||k==88)host.js("window.wheel && wheel('"+(k==87?"next":"prev")+"')");
        else control(k==126?"play":k==127?"pause":"toggle","");
    }
    void attach(WebView w){w.evaluateJavascript(keys,null);}
    private void probe(){
        WebView w=host.youtube();
        if(w==null){webState=0;return;}
        w.evaluateJavascript("(function(){let v=document.querySelector('video');return v&&window.__evl?[__evl.state(),document.title.slice(0,120),v.currentTime*1000,v.duration*1000]:[0]})()",s->{
            try{
                JSONArray j=new JSONArray(s);webState=j.optInt(0);webTitle=j.optString(1);
                if(webState==2 && !mode.equals("web")){pauseLocal();mode="web";}
                if(mode.equals("web")){pos=j.optInt(2);len=j.optInt(3);if(webState==0)mode="system";}
            }catch(Exception ignored){}
        });
    }
    JSONObject snapshot() throws JSONException{
        probe();
        if(mode.equals("web")&&host.youtube()==null)mode="system";
        boolean usb=mode.equals("usb"),web=mode.equals("web");
        boolean playing=usb?prepared&&mp!=null&&mp.isPlaying():web?webState==2:audio.isMusicActive();
        if(usb){pos=prepared?mp.getCurrentPosition():0;len=prepared?mp.getDuration():0;}
        if(!usb&&!web){pos=0;len=0;}
        boolean own=web||usb;
        if(own)session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO)
            .setState(playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,pos,playing?1:0).build());
        if(session.isActive()!=own)session.setActive(own);
        return new JSONObject().put("mode",mode).put("title",usb&&!titles.isEmpty()?titles.get(index):web?webTitle:playing?"Âm thanh hệ thống":"Chưa có nhạc đang phát")
            .put("tracks",new JSONArray(titles)).put("index",index).put("playing",playing).put("pos",pos).put("len",len)
            .put("vol",audio.getStreamVolume(3)+"/"+audio.getStreamMaxVolume(3));
    }
    void files(Intent data){
        ClipData many=data.getClipData(); ArrayList<Uri> selected=new ArrayList<>();
        if(many!=null){for(int i=0;i<Math.min(many.getItemCount(),100);i++)if(many.getItemAt(i).getUri()!=null)selected.add(many.getItemAt(i).getUri());}
        else if(data.getData()!=null)selected.add(data.getData());
        if(selected.isEmpty())return;
        stop();tracks.clear();titles.clear();tracks.addAll(selected);
        for(Uri u:tracks){
            String name=u.getLastPathSegment();
            try(Cursor c=host.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst())name=c.getString(0);
            }catch(Exception ignored){}
            titles.add(name==null?"Audio":name);
        }
        playFile(0);
    }
    private void pauseLocal(){if(mp!=null&&prepared)mp.pause();audio.abandonAudioFocus(focus);}
    private void stop(){prepared=false;if(mp!=null){mp.release();mp=null;}audio.abandonAudioFocus(focus);}
    private void playFile(int n){
        if(tracks.isEmpty())return;
        stop();WebView w=host.youtube();if(w!=null)w.evaluateJavascript("window.__evl && __evl.key('pause')",null);
        index=Math.floorMod(n,tracks.size());mode="usb";
        mp=new MediaPlayer();
        try{
            mp.setDataSource(host,tracks.get(index));
            mp.setOnPreparedListener(p->{if(p==mp){prepared=true;if("usb".equals(mode))resumeLocal();}});
            mp.setOnCompletionListener(p->{if(p==mp&&"usb".equals(mode))playFile(index+1);});
            mp.setOnErrorListener((p,what,extra)->{if(p==mp){stop();mode="system";host.toast("Không đọc được tệp nhạc");}return true;});
            mp.prepareAsync();
        }catch(Exception e){stop();mode="system";host.toast("Không mở được tệp đã chọn");}
    }
    private void resumeLocal(){
        if(audio.requestAudioFocus(focus,3,AudioManager.AUDIOFOCUS_GAIN)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED)mp.start();
    }
    void background(){pauseLocal();session.setActive(false);}
    void close(){stop();session.release();}
    void control(String action,String value){
        try{
            if(action.equals("pick")){
                host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),82);return;
            }
            if(action.equals("track")){playFile(Integer.parseInt(value));return;}
            if(action.equals("vol")){audio.adjustStreamVolume(3,value.startsWith("-")?-1:1,AudioManager.FLAG_SHOW_UI);return;}
            if(action.equals("system")){pauseLocal();mode="system";session.setActive(false);return;}
            int code=action.equals("next")?87:action.equals("prev")?88:action.equals("play")?126:action.equals("pause")?127:85;
            if(mode.equals("usb")){
                if(code==87||code==88)playFile(index+(code==87?1:-1));
                else if(prepared&&action.equals("seek"))mp.seekTo(Integer.parseInt(value));
                else if(prepared){if(code==127||code==85&&mp.isPlaying())mp.pause();else resumeLocal();}
                return;
            }
            WebView w=host.youtube();
            if(w!=null&&(mode.equals("web")||w.isShown()&&webState>0)){
                if(action.equals("seek"))w.evaluateJavascript("var v=document.querySelector('video');if(v)v.currentTime="+Integer.parseInt(value)/1000d,null);
                else w.evaluateJavascript("window.__evl && __evl.key("+JSONObject.quote(action)+")",null);
                return;
            }
            if(action.equals("seek"))return;
            session.setActive(false);
            long t=SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(t,t,KeyEvent.ACTION_DOWN,code,0));
            audio.dispatchMediaKeyEvent(new KeyEvent(t,t,KeyEvent.ACTION_UP,code,0));
        }catch(Exception e){host.toast("Box không hỗ trợ lệnh này");}
    }
}
