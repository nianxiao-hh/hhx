#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
pkg=io.github.nianxiaohh.hhx
image='system-images;android-35;google_apis;x86_64'
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then sudo setfacl -m "u:$(id -un):rw" /dev/kvm; fi
sdkmanager 'platform-tools' 'emulator' "$image" > "$RUNNER_TEMP/sdk-install.log"
export ANDROID_USER_HOME="$RUNNER_TEMP/hhx-android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -f -n HHXTest -k "$image" -d pixel_6 -p "$ANDROID_AVD_HOME/HHXTest.avd"
test -s "$ANDROID_AVD_HOME/HHXTest.avd/config.ini"
if [[ ! -s "$ANDROID_AVD_HOME/HHXTest.ini" ]]; then
    printf 'avd.ini.encoding=UTF-8\npath=%s/HHXTest.avd\ntarget=android-35\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/HHXTest.ini"
fi
emulator -list-avds | tee "$RUNNER_TEMP/devices"
grep -q '^HHXTest
adb start-server
emulator -avd HHXTest -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader_indirect -no-metrics -memory 2048 > "$RUNNER_TEMP/emu.log" 2>&1 &
emu_pid=$!
trap 'adb emu kill >/dev/null 2>&1 || true' EXIT
sleep 6
kill -0 "$emu_pid" || { tail -30 "$RUNNER_TEMP/emu.log"; exit 1; }
timeout 160 adb wait-for-device || { tail -30 "$RUNNER_TEMP/emu.log"; exit 1; }
for i in {1..80}; do
  if [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then break; fi
  sleep 2
done
adb shell input keyevent 82
adb install -r out/HHX_Android_v1.0.0.apk
adb shell am start -W -n "$pkg/.MainActivity" | tee "$RUNNER_TEMP/start.txt"
grep -q 'Status: ok' "$RUNNER_TEMP/start.txt"
for i in {1..16}; do
  sleep 3
  adb shell uiautomator dump /sdcard/hhx-check.xml >/dev/null 2>&1 || continue
  adb exec-out cat /sdcard/hhx-check.xml > "$RUNNER_TEMP/screen.xml"
  if grep -Eq '快乐很简单|用户登录|登录|添加到主屏幕' "$RUNNER_TEMP/screen.xml"; then
    adb shell pidof "$pkg"
    echo 'HHX launched. Online login form visible in Android 15 WebView.'
    exit 0
  fi
done
adb shell pidof "$pkg" || adb logcat -d -b crash -t 30
adb shell dumpsys webviewupdate | head -10
echo 'Could not validate login screen'
exit 1 "$RUNNER_TEMP/devices"
adb start-server
emulator -avd HHXTest -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader_indirect -no-metrics -memory 2048 > "$RUNNER_TEMP/emu.log" 2>&1 &
trap 'adb emu kill >/dev/null 2>&1 || true' EXIT
timeout 190 adb wait-for-device || { tail -30 "$RUNNER_TEMP/emu.log"; exit 1; }
for i in {1..80}; do
  if [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then break; fi
  sleep 2
done
adb shell input keyevent 82
adb install -r out/HHX_Android_v1.0.0.apk
adb shell am start -W -n "$pkg/.MainActivity" | tee "$RUNNER_TEMP/start.txt"
grep -q 'Status: ok' "$RUNNER_TEMP/start.txt"
for i in {1..16}; do
  sleep 3
  adb shell uiautomator dump /sdcard/hhx-check.xml >/dev/null 2>&1 || continue
  adb exec-out cat /sdcard/hhx-check.xml > "$RUNNER_TEMP/screen.xml"
  if grep -Eq '快乐很简单|用户登录|登录|添加到主屏幕' "$RUNNER_TEMP/screen.xml"; then
    adb shell pidof "$pkg"
    echo 'HHX launched. Online login form visible in Android 15 WebView.'
    exit 0
  fi
done
adb shell pidof "$pkg" || adb logcat -d -b crash -t 30
adb shell dumpsys webviewupdate | head -10
echo 'Could not validate login screen'
exit 1
