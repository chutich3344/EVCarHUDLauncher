#!/usr/bin/env bash
# On a disposable CI emulator only. There is no test provider in the launcher APK.
set -eu
BT="$ANDROID_HOME/build-tools/34.0.0"
API="$ANDROID_HOME/platforms/android-34/android.jar"
pkg=com.evcar.launcher.dashboard38
activity=$pkg/com.evcar.launcher.DashboardActivity
adb install -t EVLauncher-3.8-box.apk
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
function tap() { adb shell input tap "$1" "$2"; sleep 2; }
function launch() { adb shell am start -W -n "$activity"; sleep 9; }
function resolve() {
 adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "$1" | tr -d '\r' | tail -1 | sed 's@^\([^/]*\)/\.@\1/\1.@'
}
primary=com.google.android.deskclock
left=$(resolve "$primary")
if [[ "$left" != */* ]];then primary=com.android.deskclock; left=$(resolve "$primary");fi
if [[ "$left" != */* ]];then primary=test.evcar.navfixture; left=$(resolve "$primary");fi
other=com.android.settings
right=$(resolve "$other")
echo "left=$left right=$right"
echo "<map><string name=\"ui\">{\"mainAppId\":\"$left\",\"dualLeftApp\":\"$left\",\"dualRightApp\":\"$right\"}</string></map>" | adb shell "run-as $pkg sh -c 'mkdir -p shared_prefs; cat > shared_prefs/dashboard.xml'"
launch
screen home
tap 42 370
screen settings
tap 493 100
sleep 5
screen wake
adb shell dumpsys activity activities > wake.txt
adb logcat -d -s BoxWake:I > wake.log
cat wake.log
tap 350 341
sleep 4
screen widgets
adb shell dumpsys activity activities > widgets.txt
# Return to full-screen launcher by dragging the Android split handle.
adb shell input swipe 480 270 959 270 450
sleep 3
screen expanded
adb shell dumpsys activity activities > expanded.txt
if ! grep 'topResumedActivity' expanded.txt | grep -F "$pkg/" || grep 'topResumedActivity' expanded.txt | grep -F "$primary/"; then
  adb shell am force-stop "$primary"
  sleep 2
  launch
fi
tap 42 162
tap 201 281
screen pair
tap 462 24
sleep 5
screen dual
adb shell dumpsys activity activities > dual.txt
adb logcat -d -s AndroidRuntime:E BoxPair:I BoxWake:I Dashboard:W | tail -45
adb logcat -d -s ActivityManager:I ActivityTaskManager:I | grep -F "$pkg" | tail -18 || true
adb shell pidof "$pkg"
grep -q 'fixture access' wake.log
grep -q 'fixture foreground' wake.log
grep -Eq 'return after 3[0-9]{3}ms' wake.log
grep 'topResumedActivity' wake.txt | grep -F "$pkg/"
grep 'topResumedActivity' widgets.txt | grep -F "$pkg/"
grep 'topResumedActivity' widgets.txt | grep -F "$primary/"
grep 'topResumedActivity' dual.txt | grep -F "$primary/"
grep 'topResumedActivity' dual.txt | grep -F "$other/"
