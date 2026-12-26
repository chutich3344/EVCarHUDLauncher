package com.evcar.launcher.framehost.v25;
import android.app.*;import android.content.*;import android.content.res.Configuration;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;
import androidx.window.embedding.*;
public class HostActivity extends Activity {
 TextView details, report; LinearLayout root; int clicks; float ratio=.5f;
 final Handler handler=new Handler(Looper.getMainLooper());
 final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,750);}};
 int dp(int n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
 boolean guestInstalled(){try{getPackageManager().getActivityInfo(guest(),0);return true;}catch(Exception e){return false;}}
 ComponentName guest(){return new ComponentName("com.evcar.launcher.frameguest.v25","com.evcar.launcher.frameguest.v25.GuestActivity");}
 @Override protected void onCreate(Bundle state){super.onCreate(state);
 ScrollView s=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(10),dp(8),dp(10),dp(8));root.setBackgroundColor(0xff132735);s.addView(root);setContentView(s);
 title("EVLauncher V25 • FRAME HOST",22);details=title("",14);report=title("Chọn test nội bộ trước.",15);
 button("1. Nội bộ cùng package",()->launch(false,.5f));
 button("2. LANE Guest 50:50",()->launch(true,.5f));
 button("LANE Guest 30:70",()->launch(true,.3f));
 button("LANE Guest 70:30",()->launch(true,.7f));
 button("Chạm HOST • 0",()->{});Button touch=(Button)root.getChildAt(root.getChildCount()-1);touch.setOnClickListener(v->touch.setText("Chạm HOST • "+(++clicks)));
 title("Nếu Guest chiếm hết màn hình hoặc embedded=false: chưa nhúng thành công. Đóng Guest trước khi thử tỷ lệ khác. Không dùng Overlay hoặc chia màn hình zin.",14);
 handler.post(tick);
 }
 TextView title(String t,int sp){TextView v=new TextView(this);v.setText(t);v.setTextSize(sp);v.setTextColor(-1);v.setPadding(0,dp(5),0,dp(5));root.addView(v);return v;}
 void button(String t,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(t);b.setOnClickListener(v->r.run());root.addView(b,new LinearLayout.LayoutParams(-1,-2));}
 void refresh(){try{details.setText("Support: "+SplitController.getInstance(this).getSplitSupportStatus()+"\nEmbedded HOST: "+ActivityEmbeddingController.getInstance(this).isActivityEmbedded(this)+"\nTask #"+getTaskId()+" | "+getResources().getConfiguration().screenWidthDp+" × "+getResources().getConfiguration().screenHeightDp+" dp\nGuest: "+(guestInstalled()?"đã cài":"chưa cài"));}catch(Throwable t){details.setText("API lỗi: "+t);}}
 void launch(boolean external,float r){try{ratio=r;ComponentName target=external?guest():new ComponentName(this,InternalActivity.class);
 if(external&&!guestInstalled()){report.setText("Cần cài LANE Guest APK trước.");return;}
 SplitAttributes attrs=new SplitAttributes.Builder().setSplitType(SplitAttributes.SplitType.ratio(r)).setLayoutDirection(SplitAttributes.LayoutDirection.LEFT_TO_RIGHT).build();
 Set<SplitPairFilter> filters=new HashSet<>();filters.add(new SplitPairFilter(getComponentName(),target,null));
 SplitPairRule rule=new SplitPairRule.Builder(filters).setMinWidthDp(360).setMinHeightDp(180).setMinSmallestWidthDp(0).setMaxAspectRatioInPortrait(EmbeddingAspectRatio.ALWAYS_ALLOW).setDefaultSplitAttributes(attrs).setClearTop(true).build();
 RuleController.getInstance(this).setRules(Collections.singleton(rule));
 report.setText("Đã đăng ký rule "+(external?"CROSS APP":"SAME APP")+" "+Math.round(r*100)+":"+Math.round((1-r)*100)+"; chờ xác nhận embedded.");
 Intent i=new Intent().setComponent(target).putExtra("hostTask",getTaskId());startActivity(i);
 }catch(Throwable t){report.setText("Lỗi: "+t);}}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);refresh();}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
}