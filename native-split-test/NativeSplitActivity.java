package com.evcar.launcher.frametest.v23;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class NativeSplitActivity extends Activity {
 private static final String ACTION="com.android.intent.ext.main.split.two.screen";
 private static final String LEFT="setting_key_split_screen_l",RIGHT="setting_key_split_screen_r";
 private final List<Item> apps=new ArrayList<>();
 private final Handler handler=new Handler(Looper.getMainLooper());
 private Spinner left,right;
 private TextView report;
 private final StringBuilder log=new StringBuilder();
 private boolean pending;
 private static class Item {final String label,pkg;final ComponentName component;Item(String l,String p,ComponentName c){label=l;pkg=p;component=c;}public String toString(){return label;}}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);log.append(getPreferences(0).getString("report",""));loadApps();
  ScrollView scroll=new ScrollView(this);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(8),dp(18),dp(16));root.setBackgroundColor(0xff142334);scroll.addView(root);setContentView(scroll);
  root.addView(text("EVLauncher 0.6.23-test · Native Split",22));
  root.addView(text("Carlinkit S2P | Không root, ADB, Shizuku hay thay đổi cài đặt hệ thống. Dùng tỷ lệ chia sẵn của box.",14));
  root.addView(text("HOME hiện tại: "+homeName()+"\nAndroid "+Build.VERSION.RELEASE+" / "+Build.DISPLAY,14));
  left=picker(root,"App bên trái","left");right=picker(root,"App bên phải","right");
  LinearLayout prime=row();button(prime,"1. Mở app trái",()->open(left));button(prime,"2. Mở app phải",()->open(right));root.addView(prime);
  root.addView(text("Sau mỗi lần mở app, quay lại ứng dụng Native Split Test. Giữ cả hai app chạy trong Recent Apps.",13));
  LinearLayout action=row();button(action,"3. Gọi chia màn hình của hãng",()->split());button(action,"Hủy lệnh đang chờ",()->{handler.removeCallbacksAndMessages(null);pending=false;note("Đã hủy lệnh chưa gửi");});root.addView(action);
  root.addView(text("Lệnh thử sẽ về HOME rồi gửi yêu cầu sau 2 giây. Android nhận broadcast không chứng minh kết quả. Nếu không chia đôi, quay lại đây ghi nhận lỗi.",13));
  LinearLayout observations=row();button(observations,"Thành công",()->note("QUAN SÁT: hai app chia màn hình"));button(observations,"Không chia được",()->note("QUAN SÁT: không chia màn hình"));root.addView(observations);
  LinearLayout tools=row();button(tools,"Sao chép báo cáo",()->copy());button(tools,"Xóa log",()->{log.setLength(0);persist();});root.addView(tools);
  report=text("",13);root.addView(report);render();
 }
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView text(String s,int size){TextView v=new TextView(this);v.setTextColor(0xffecf6ff);v.setTextSize(size);v.setPadding(0,dp(5),0,dp(5));v.setText(s);return v;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private void button(LinearLayout r,String s,Runnable f){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);r.addView(b,new LinearLayout.LayoutParams(0,dp(49),1));b.setOnClickListener(v->f.run());}
 private void loadApps(){apps.add(new Item("— Chọn ứng dụng —","",null));Map<String,Item> unique=new HashMap<>();for(ResolveInfo r:getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){String p=r.activityInfo.packageName;if(!p.equals(getPackageName()))unique.putIfAbsent(p,new Item(r.loadLabel(getPackageManager()).toString(),p,new ComponentName(p,r.activityInfo.name)));}List<Item> list=new ArrayList<>(unique.values());Collections.sort(list,(a,b)->a.label.compareToIgnoreCase(b.label));apps.addAll(list);}
 private Spinner picker(LinearLayout root,String label,String key){LinearLayout line=row();line.addView(text(label+"  ",15));Spinner s=new Spinner(this);ArrayAdapter<Item> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,apps);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);String saved=getPreferences(0).getString(key,"");for(int j=1;j<apps.size();j++)if(apps.get(j).pkg.equals(saved)){s.setSelection(j);break;}line.addView(s,new LinearLayout.LayoutParams(0,dp(44),1));root.addView(line);return s;}
 private Item selected(Spinner s){return (Item)s.getSelectedItem();}
 private void save(){getPreferences(0).edit().putString("left",selected(left).pkg).putString("right",selected(right).pkg).apply();}
 private Intent homeIntent(){return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);}
 private ResolveInfo home(){return getPackageManager().resolveActivity(homeIntent(),PackageManager.MATCH_DEFAULT_ONLY);}
 private String homeName(){ResolveInfo r=home();return r==null||r.activityInfo==null?"không xác định":r.activityInfo.packageName+"/"+r.activityInfo.name;}
 private void open(Spinner s){save();Item i=selected(s);if(i.component==null){note("Chọn ứng dụng trước");return;}try{startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(i.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));note("Yêu cầu mở "+i.pkg);}catch(RuntimeException e){note("OPEN FAIL: "+e);}}
 private void split(){if(pending)return;save();Item a=selected(left),b=selected(right);if(a.pkg.isEmpty()||b.pkg.isEmpty()||a.pkg.equals(b.pkg)){note("Chọn hai ứng dụng khác nhau");return;}
  ResolveInfo h=home();if(h==null||h.activityInfo==null||"android".equals(h.activityInfo.packageName)||getPackageName().equals(h.activityInfo.packageName)){note("Không có HOME xác định; không gửi lệnh");return;}
  final String pkg=h.activityInfo.packageName;note("HOME "+homeName()+"; chuẩn bị split "+a.pkg+" | "+b.pkg);
  try{pending=true;startActivity(homeIntent());handler.postDelayed(()->{try{Intent i=new Intent(ACTION).setPackage(pkg).putExtra(LEFT,a.pkg).putExtra(RIGHT,b.pkg);sendBroadcast(i);note("BROADCAST SENT "+pkg+" (không xác nhận đã chia)");}catch(SecurityException e){note("BROADCAST DENIED: "+e.getMessage());}catch(RuntimeException e){note("BROADCAST FAIL: "+e);}finally{pending=false;}},2000);}catch(RuntimeException e){pending=false;note("HOME FAIL: "+e);}
 }
 @Override protected void onPause(){if(left!=null&&right!=null)save();super.onPause();}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
 private void note(String s){log.append(android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())).append(' ').append(s).append('\n');persist();}
 private void persist(){if(log.length()>16000)log.delete(0,log.length()-16000);getPreferences(0).edit().putString("report",log.toString()).apply();render();}
 private void render(){if(report!=null)report.setText(log.length()==0?"Chưa có kết quả.":log.toString());}
 private void copy(){((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Native split test",homeName()+"\n"+log));Toast.makeText(this,"Đã sao chép",Toast.LENGTH_SHORT).show();}
}