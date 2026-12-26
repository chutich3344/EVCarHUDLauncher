#!/bin/bash
# Build không cần Android Studio: aapt2, dalvik-exchange, zipalign, apksigner và một android.jar (API 34).
set -e
cd "$(dirname "$0")"; J=${ANDROID_JAR:?đặt ANDROID_JAR}; K=${KEYSTORE:?đặt KEYSTORE}; M=app/src/main
L=$(ls app/libs/*.jar | tr "\n" ":")
rm -rf build; mkdir -p build/{gen,classes}
aapt2 compile --dir $M/res -o build/res.zip
sed "s/<manifest /<manifest package=\"com.evcar.launcher\" /" $M/AndroidManifest.xml > build/AndroidManifest.xml
aapt2 link -I "$J" --manifest build/AndroidManifest.xml --java build/gen --min-sdk-version 28 --target-sdk-version 34 \
  --version-code ${VC:-47} --version-name ${VN:-0.6.37} --auto-add-overlay -o build/base.apk build/res.zip
javac -nowarn --release 8 -encoding UTF-8 -cp "$J:$L" -d build/classes $(find build/gen $M/java -name '*.java') 2>&1 | grep -vE 'warning|Picked up|^Note' || true
test -f build/classes/com/evcar/launcher/MainActivity.class
dalvik-exchange --dex --min-sdk-version=28 --output=build/classes.dex build/classes app/libs/*.jar
# Lambda còn sót sẽ thành invoke-custom: Android không có LambdaMetafactory nên app văng ngay khi mở
if strings build/classes.dex | grep -q 'java/lang/invoke/'; then echo "LỖI: classes.dex còn lambda, chạy tools/Delambda.java cho thư viện đó"; exit 1; fi
(cd build && zip -q -j base.apk classes.dex)
zipalign -f -p 4 build/base.apk build/aligned.apk
apksigner sign --ks "$K" --ks-pass env:KSPASS --out build/EVLauncher.apk build/aligned.apk
apksigner verify --verbose build/EVLauncher.apk | grep -v Picked
