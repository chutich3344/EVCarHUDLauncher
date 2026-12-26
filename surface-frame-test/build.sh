#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"; : "${SDK:?Set SDK}"
BT="$SDK/build-tools/34.0.0"; J="$SDK/platforms/android-34/android.jar"
mkdir -p out
keytool -genkeypair -noprompt -keystore out/test-debug.jks -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=EVLauncher Surface Test,O=Android,C=VN"
for module in host guest; do
 if [ "$module" = host ]; then NAME=EVLauncher-0.6.26-test; else NAME=LANE-Surface-Guest-0.6.26-test; fi
 mkdir -p "out/$module/classes" "out/$module/dex"
 "$BT/aapt2" link -I "$J" --manifest "$module/AndroidManifest.xml" --min-sdk-version 30 --target-sdk-version 34 --version-code 36 --version-name 0.6.26-test -o "out/$module/base.apk"
 javac --release 8 -encoding UTF-8 -cp "$J" -d "out/$module/classes" "$module"/*.java
 "$BT/d8" --min-api 30 --lib "$J" --output "out/$module/dex" $(find "out/$module/classes" -name '*.class')
 (cd "out/$module/dex" && zip -q ../base.apk classes.dex)
 "$BT/zipalign" -f 4 "out/$module/base.apk" "out/$module/aligned.apk"
 "$BT/apksigner" sign --ks out/test-debug.jks --ks-pass pass:android --key-pass pass:android --out "out/$NAME.apk" "out/$module/aligned.apk"
 "$BT/apksigner" verify --verbose --print-certs "out/$NAME.apk"
 sha256sum "out/$NAME.apk"
done