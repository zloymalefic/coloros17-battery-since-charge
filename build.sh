#!/usr/bin/env bash
# Needs a JDK, ANDROID_HOME with a platform and build tools, and an NDK.
set -euo pipefail
cd "$(dirname "$0")"
version=$(tr -d '[:space:]' < VERSION)
IFS=. read -r a b c <<< "$version"
code=$((a * 10000 + b * 100 + c))
sdk=${ANDROID_HOME:?}
ndk=${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:?}}
jar=$(ls -d "$sdk"/platforms/android-[0-9]*/android.jar | grep -vi beta | sort -V | tail -1)
tools=$(ls -d "$sdk"/build-tools/[0-9]* | sort -V | tail -1)
clang="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android35-clang++"
echo "platform $jar, build tools $tools, ndk $ndk"

rm -rf build && mkdir -p build/{test,classes,gen/io/github/sincecharge,dex,zip/zygisk}

javac -encoding UTF-8 -d build/test src/io/github/sincecharge/{Period,Chart,Stats}.java test/*.java
java -cp build/test io.github.sincecharge.PeriodTest
java -cp build/test io.github.sincecharge.ChartTest
java -cp build/test io.github.sincecharge.StatsTest

echo "package io.github.sincecharge; final class Version { static final String NAME = \"$version\"; private Version() {} }" \
  > build/gen/io/github/sincecharge/Version.java
javac -encoding UTF-8 -Xlint:all,-options,-deprecation -source 17 -target 17 -classpath "$jar" -d build/classes \
  src/io/github/sincecharge/*.java build/gen/io/github/sincecharge/*.java
find build/classes -name '*.class' -print0 | xargs -0 "$tools/d8" --release --min-api 35 --lib "$jar" --output build/dex

{ echo '#pragma once'; echo 'alignas(8) static const unsigned char kDex[] = {'
  xxd -i < build/dex/classes.dex; echo '};'; } > build/dex_data.h
"$clang" -std=c++20 -O2 -Wall -Wextra -fPIC -shared -fvisibility=hidden -fno-exceptions -fno-rtti -fno-threadsafe-statics \
  -nostdlib++ -Wl,-z,max-page-size=16384 -Wl,--no-undefined -Ibuild -Inative native/main.cpp \
  -llog -s -o build/zip/zygisk/arm64-v8a.so

sed "s/@VERSION@/$version/; s/@CODE@/$code/" module/module.prop.in > build/zip/module.prop
cp module/*.sh build/zip/
zip=coloros17-battery-since-charge-v$version.zip
(cd build/zip && zip -qr9 "../$zip" .)

# Files for a release. KernelSU reads update.json to offer an update.
mkdir build/release
cp "build/$zip" build/release/
awk -v v="$version" '/^## /{on = ($2 == v); next} on' CHANGELOG.md | sed '/./,$!d' > build/release/changelog.md
[ -s build/release/changelog.md ] || { echo "No notes for $version in CHANGELOG.md"; exit 1; }
url=https://github.com/zloymalefic/coloros17-battery-since-charge/releases/download/v$version
cat > build/release/update.json <<JSON
{
  "version": "v$version",
  "versionCode": $code,
  "zipUrl": "$url/$zip",
  "changelog": "$url/changelog.md"
}
JSON
sha256sum build/release/*
