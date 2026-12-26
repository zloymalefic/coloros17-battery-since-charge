#!/usr/bin/env bash
# Builds an app that shows the module's panel with made-up data.
set -euo pipefail
cd "$(dirname "$0")/.."
sdk=${ANDROID_HOME:?}
jar=$(ls -d "$sdk"/platforms/android-[0-9]*/android.jar | grep -vi beta | sort -V | tail -1)
tools=$(ls -d "$sdk"/build-tools/[0-9]* | sort -V | tail -1)
out=build/preview; rm -rf $out; mkdir -p $out/{classes,dex}
"$tools/aapt2" compile --dir preview/res -o $out/res.zip
"$tools/aapt2" link -I "$jar" --manifest preview/AndroidManifest.xml -o $out/base.apk $out/res.zip
s=src/io/github/sincecharge
javac -encoding UTF-8 -Xlint:-options -source 17 -target 17 -classpath "$jar" -d $out/classes \
  $s/{Panel,GraphView,Chart,Period,Res,Stats,Text,Icon,SplitBar,DetailPage,L}.java preview/src/io/github/sincecharge/*.java
find $out/classes -name '*.class' -print0 | xargs -0 "$tools/d8" --min-api 31 --lib "$jar" --output $out/dex
(cd $out/dex && zip -q ../base.apk classes.dex)
"$tools/zipalign" -f 4 $out/base.apk $out/preview.apk
keytool -genkeypair -keystore $out/key.jks -storepass android -keypass android -alias a \
  -keyalg RSA -dname CN=preview 2>/dev/null
"$tools/apksigner" sign --ks $out/key.jks --ks-pass pass:android $out/preview.apk
