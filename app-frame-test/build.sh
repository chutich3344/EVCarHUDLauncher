#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${SDK:?Set ANDROID_SDK_ROOT or ANDROID_HOME}"
BT="$SDK/build-tools/34.0.0"
J="$SDK/platforms/android-34/android.jar"
mkdir -p out/classes out/dex
"$BT/aapt2" link -I "$J" --manifest AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 34 --version-code 31 --version-name 0.6.21-test -o out/base.apk
javac --release 8 -encoding UTF-8 -cp "$J" -d out/classes FrameTestActivity.java
"$BT/d8" --min-api 28 --lib "$J" --output out/dex $(find out/classes -name '*.class')
(cd out/dex && zip -q ../base.apk classes.dex)
"$BT/zipalign" -f 4 out/base.apk out/aligned.apk
KEY=out/test-debug.jks
if [ ! -f "$KEY" ]; then keytool -genkeypair -noprompt -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=EVLauncher Frame Test,O=Android,C=VN"; fi
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --out out/EVLauncher-0.6.21-test.apk out/aligned.apk
"$BT/apksigner" verify --verbose out/EVLauncher-0.6.21-test.apk
sha256sum out/EVLauncher-0.6.21-test.apk
