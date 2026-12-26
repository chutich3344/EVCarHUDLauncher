#!/bin/bash
# App phụ đọc GOFA. Cùng khoá ký với EVLauncher.
set -e
cd "$(dirname "$0")"; J=${ANDROID_JAR:?đặt ANDROID_JAR}; K=${KEYSTORE:?đặt KEYSTORE}; M=gf/src/main; B=build-gf
rm -rf $B; mkdir -p $B/{gen,classes}
aapt2 compile --dir $M/res -o $B/res.zip
sed "s/<manifest /<manifest package=\"com.evcar.launcher.gf\" /" $M/AndroidManifest.xml > $B/AndroidManifest.xml
aapt2 link -I "$J" --manifest $B/AndroidManifest.xml --java $B/gen --min-sdk-version 28 --target-sdk-version 34 --version-code 1 --version-name 0.1 -o $B/base.apk $B/res.zip
javac -nowarn --release 8 -encoding UTF-8 -cp "$J" -d $B/classes $(find $B/gen $M/java -name '*.java') 2>&1 | grep -vE 'warning|Picked up|^Note' || true
test -f $B/classes/com/evcar/launcher/gf/Eyes.class
dalvik-exchange --dex --min-sdk-version=28 --output=$B/classes.dex $B/classes
if strings $B/classes.dex | grep -q 'java/lang/invoke/'; then echo "LỖI: còn lambda"; exit 1; fi
(cd $B && zip -q -j base.apk classes.dex)
zipalign -f -p 4 $B/base.apk $B/aligned.apk
apksigner sign --ks "$K" --ks-pass env:KSPASS --out $B/EVLauncher-GF.apk $B/aligned.apk
apksigner verify $B/EVLauncher-GF.apk
