#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"; : "${SDK:?Set SDK}"
BT="$SDK/build-tools/34.0.0"; J="$SDK/platforms/android-34/android.jar"
mkdir -p out/classes out/dex
"$BT/aapt2" link -I "$J" --manifest AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 34 --version-code 32 --version-name 0.6.22-test -o out/base.apk
javac --release 8 -encoding UTF-8 -cp "$J" -d out/classes VirtualFrameActivity.java ProbeActivity.java
"$BT/d8" --min-api 28 --lib "$J" --output out/dex $(find out/classes -name '*.class')
(cd out/dex && zip -q ../base.apk classes.dex)
"$BT/zipalign" -f 4 out/base.apk out/aligned.apk
keytool -genkeypair -noprompt -keystore out/test-debug.jks -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=EVLauncher Virtual Frame Test,O=Android,C=VN"
"$BT/apksigner" sign --ks out/test-debug.jks --ks-pass pass:android --key-pass pass:android --out out/EVLauncher-0.6.22-test.apk out/aligned.apk
"$BT/apksigner" verify --verbose out/EVLauncher-0.6.22-test.apk
sha256sum out/EVLauncher-0.6.22-test.apk