#!/usr/bin/env bash
# On a disposable CI emulator only. There is no test provider in the launcher APK.
set -eu
BT="$ANDROID_HOME/build-tools/34.0.0"
API="$ANDROID_HOME/platforms/android-34/android.jar"
pkg=com.lane.dualtest.glass39
activity=$pkg/com.lane.dualtest.MainActivity
adb install -t EVLauncher-Glass-3.9-test.apk
adb logcat -c
work=$(mktemp -d)
(
cd "$work"
cat > AndroidManifest.xml <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="test.evcar.navfixture">
 <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="34"/>
 <application android:label="NAV TEST" android:resizeableActivity="true" android:theme="@android:style/Theme.Material.NoActionBar">
  <activity android:name=".Nav" android:exported="true">
   <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
  </activity>
  <activity android:name=".Nav$Access" android:exported="true">
   <intent-filter><action android:name="com.wazemod.api.action.REQUEST_ACCESS"/><category android:name="android.intent.category.DEFAULT"/></intent-filter>
  </activity>
  <service android:name=".Nav$Feed" android:exported="true">
   <intent-filter><action android:name="com.wazemod.api.action.BIND"/></intent-filter>
  </service>
 </application>
</manifest>
EOF
cat > Nav.java <<'EOF'
package test.evcar.navfixture;
import android.app.*;
import android.os.*;
import android.content.*;
import android.widget.*;
public class Nav extends Activity {
 static boolean accepted;
 protected void onCreate(Bundle s){super.onCreate(s);
   TextView t=new TextView(this);t.setGravity(17);t.setTextSize(24);t.setBackgroundColor(0xff184560);t.setText("NAV TEST • NATIVE");setContentView(t);
   android.util.Log.i("BoxWake","fixture foreground");
 }
 public static class Access extends Activity {
   protected void onCreate(Bundle s){super.onCreate(s);
     android.util.Log.i("BoxWake","fixture access");accepted=true;setResult(RESULT_OK);finish();}
 }
 public static class Feed extends Service {
  public IBinder onBind(Intent i){return new Binder(){
   protected boolean onTransact(int code,Parcel p,Parcel r,int flags) throws RemoteException {
     if(code<3||code>5)return super.onTransact(code,p,r,flags);
     p.enforceInterface("com.wazemod.api.IWazeModData");
     if(!accepted)throw new SecurityException("test: no grant yet");
     r.writeNoException();
     if(code==3){r.writeInt(1);new Bundle().writeToParcel(r,0);}
     return true;
   }
  };}
 }
}
EOF
mkdir classes
javac -source 8 -target 8 -classpath "$API" -d classes Nav.java
"$BT/d8" --min-api 28 --lib "$API" classes/test/evcar/navfixture/*.class
"$BT/aapt" package -f -M AndroidManifest.xml -I "$API" -F unsigned.apk
"$BT/aapt" add unsigned.apk classes.dex
keytool -genkeypair -keyalg RSA -alias fixture -keystore local.jks -dname CN=Fixture -storepass testdevice -keypass testdevice -validity 2
"$BT/apksigner" sign --ks local.jks --ks-pass pass:testdevice --out test.apk unsigned.apk
adb install test.apk
)
function screen() {
  adb exec-out screencap -p > "android-$1.png"
  echo "=== $1 ==="
  adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity|ResumedActivity:|mFocusedApp|mCurrentFocus' | head -12 || true
}
function tap() {
  adb shell uiautomator dump /sdcard/evscreen.xml >/dev/null
  adb exec-out cat /sdcard/evscreen.xml > screen.xml
  local target
  target=$(python3 tools/target.py "$1") || return 1
  echo "Tap $1 at $target"
  adb shell input tap $target
  sleep 1
}
primary=com.google.android.deskclock
if ! adb shell pm path "$primary" | grep -q package; then primary=com.android.deskclock;fi
other=com.android.contacts
if ! adb shell pm path "$other" | grep -q package;then other=com.android.settings;fi
echo "Testing $primary and $other"
echo "<map><string name=\"home_main_app\">$primary</string><string name=\"dual_left\">$primary</string><string name=\"dual_right\">$other</string></map>" | adb shell "run-as $pkg sh -c 'mkdir -p shared_prefs; cat > shared_prefs/evlauncher_v34_prefs.xml'"
adb shell am start -W -n "$activity"
sleep 8
screen home
tap 'Cấp phép Waze Mod' || echo 'Access CTA unavailable'
sleep 6
screen wake
adb shell dumpsys activity activities >wake.txt
tap btnHomeLaunchRight || echo 'No widget command'
sleep 5
screen widgets
adb shell dumpsys activity activities > widgets.txt
if grep 'topResumedActivity' widgets.txt | grep -F "$primary/";then
  adb shell input swipe 480 270 959 270 460
  sleep 3
fi
screen expanded
# Enable only this disposable test app's overlay to test the menu.
adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
tap modes || echo 'No mode switch'
screen modes
tap 'Dual Native' || echo 'No dual item'
screen pair
tap btnLaunchDualNow || echo 'No launch command'
sleep 6
screen dual
adb shell dumpsys activity activities > dual.txt
adb logcat -d -s EVL_ROM:D EVL_SPLIT:D EVL_WAZE:D EVL_WM:D BoxWake:I AndroidRuntime:E >test.log
tail -45 test.log
grep -q 'fixture access' test.log
grep -q 'fixture foreground' test.log
grep -Eq 'Yêu cầu về EV sau 3[0-9]{3}ms' test.log
grep -q 'EV đã nhận onResume' test.log
grep 'topResumedActivity' wake.txt | grep -F "$pkg/"
grep 'topResumedActivity' widgets.txt | grep -F "$pkg/"
grep 'topResumedActivity' widgets.txt | grep -F "$primary/"
grep 'topResumedActivity' dual.txt | grep -F "$primary/"
grep 'topResumedActivity' dual.txt | grep -F "$other/"
