#!/usr/bin/env bash
set -euo pipefail
export LC_ALL=C.UTF-8
platform="$ANDROID_HOME/platforms/android-35/android.jar"
tools="$ANDROID_HOME/build-tools/35.0.0"
if [[ ! -x "$tools/d8" || ! -f "$platform" ]]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" 'platforms;android-35' 'build-tools;35.0.0'
fi
mkdir -p build/{classes,dex} out
"$tools/aapt2" compile --dir res -o build/resources.zip
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml -A assets \
  --min-sdk-version 26 --target-sdk-version 35 -o build/resources.apk build/resources.zip
javac -g:none -encoding UTF-8 -source 8 -target 8 -bootclasspath "$platform" -d build/classes src/*.java
jar cf build/classes.jar -C build/classes .
"$tools/d8" --release --min-api 26 --lib "$platform" --output build/dex build/classes.jar
zip -q -j -X build/resources.apk build/dex/classes.dex
"$tools/zipalign" -f -p 4 build/resources.apk build/aligned.apk
