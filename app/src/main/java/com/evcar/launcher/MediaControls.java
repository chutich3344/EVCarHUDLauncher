package com.evcar.launcher;

import android.content.Context;
import android.media.AudioManager;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/** Local web player or Android's standard media dispatch; never claims a remote app obeyed. */
final class MediaControls extends LinearLayout {
    interface Local { boolean send(String key); }
    private final AudioManager audio;
    private final Local local;
    private final Theme theme;
    private TextView volume;
    MediaControls(Context c,Theme t,Local local){
        super(c);theme=t;this.local=local;
        audio=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
        setOrientation(VERTICAL);setBackgroundColor(t.pane);
        LinearLayout vol=new LinearLayout(c);vol.setGravity(Gravity.CENTER_VERTICAL);
        key(vol,"−","Giảm âm lượng",()->adjust(AudioManager.ADJUST_LOWER));
        volume=new TextView(c);volume.setTextColor(t.ink);volume.setTextSize(13);volume.setGravity(Gravity.CENTER);
        vol.addView(volume,new LayoutParams(0,dp(40),2));
        key(vol,"+","Tăng âm lượng",()->adjust(AudioManager.ADJUST_RAISE));
        addView(vol,new LayoutParams(-1,dp(42)));
        LinearLayout play=new LinearLayout(c);
        key(play,"|‹","Bài trước",()->send(MediaKeys.PREV,KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        key(play,"▶","Phát",()->send(MediaKeys.PLAY,KeyEvent.KEYCODE_MEDIA_PLAY));
        key(play,"Ⅱ","Tạm dừng",()->send(MediaKeys.PAUSE,KeyEvent.KEYCODE_MEDIA_PAUSE));
        key(play,"›|","Bài tiếp",()->send(MediaKeys.NEXT,KeyEvent.KEYCODE_MEDIA_NEXT));
        addView(play,new LayoutParams(-1,dp(42)));
        refresh();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void key(LinearLayout row,String label,String desc,Runnable action){
        TextView v=new TextView(getContext());v.setText(label);v.setTextSize(22);v.setTextColor(theme.ink);
        v.setGravity(Gravity.CENTER);v.setContentDescription(desc);v.setTooltipText(desc);
        v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33888888),null,null));
        v.setOnClickListener(w->action.run());row.addView(v,new LayoutParams(0,-1,1));
    }
    void refresh(){
        if(volume==null||audio==null)return;
        try{
            int n=audio.getStreamVolume(AudioManager.STREAM_MUSIC),max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            volume.setText(audio.isVolumeFixed()?"VOL • Cố định":"VOL "+n+"/"+max);
        }catch(RuntimeException e){volume.setText("VOL —");}
    }
    private void adjust(int direction){
        if(audio==null)return;
        try{audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,direction,AudioManager.FLAG_SHOW_UI);refresh();}
        catch(RuntimeException e){Toast.makeText(getContext(),"Box không cho chỉnh âm lượng này",Toast.LENGTH_SHORT).show();}
    }
    private void send(String action,int code){
        if(local!=null&&local.send(action))return;
        if(audio==null)return;
        try{
            long now=SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,code,0));
        }catch(RuntimeException e){Toast.makeText(getContext(),"Không gửi được lệnh nhạc",Toast.LENGTH_SHORT).show();}
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)refresh();}
}
