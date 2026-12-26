package com.evcar.launcher.frametest.v22;
import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
public final class ProbeActivity extends Activity{
 @Override public void onCreate(Bundle b){super.onCreate(b);TextView t=new TextView(this);t.setGravity(Gravity.CENTER);t.setTextColor(0xffffffff);t.setBackgroundColor(0xff274b75);t.setTextSize(24);int id=getWindowManager().getDefaultDisplay().getDisplayId();t.setText("ACTIVITY NỘI BỘ\nDisplay #"+id+"\n"+(id==0?"Đang ở màn hình chính":"Đang ở màn hình phụ"));setContentView(t);}
}